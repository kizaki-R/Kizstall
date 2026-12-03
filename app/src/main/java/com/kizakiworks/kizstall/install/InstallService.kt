package com.kizakiworks.kizstall.install

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.kizakiworks.kizstall.MainActivity
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.Language
import com.kizakiworks.kizstall.core.ArchiveSource
import com.kizakiworks.kizstall.core.FailureText
import com.kizakiworks.kizstall.core.InstallHistory
import com.kizakiworks.kizstall.core.InstallRecord
import com.kizakiworks.kizstall.core.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.io.IOException

/**
 * Runs the install off the Activity's lifetime.
 *
 * A 2 GB XAPK takes long enough that the user will switch away mid-write;
 * without a foreground service the process gets killed and the session is
 * lost. The service re-opens the archive itself rather than borrowing the
 * ViewModel's handle, so nothing depends on the UI still being alive.
 */
class InstallService : Service() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    companion object {
        private const val CHANNEL_ID = "install"
        private const val NOTIFICATION_ID = 1
        private const val PROGRESS_INTERVAL_MS = 250L
        private const val CONFIRM_TIMEOUT_MS = 15 * 60_000L
        private const val HISTORY_WRITE_TIMEOUT_MS = 5_000L

        private const val EXTRA_URI = "uri"
        private const val EXTRA_ENTRIES = "entries"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_ENGINE = "engine"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_VERSION = "version"
        private const val EXTRA_FORMAT = "format"
        private const val EXTRA_OBB = "obb"
        private const val EXTRA_MORE = "more_to_follow"
        private const val EXTRA_REQUEST = "request"
        /** How long the system gets to report an abandoned session before we say so ourselves. */
        private const val ABANDON_REPORT_MS = 3_000L
        /** Far longer than the gap between two batch items, which is about a second. */
        private const val NEXT_ITEM_WAIT_MS = 10_000L

        fun start(
            context: Context,
            uri: Uri,
            entryNames: List<String>,
            label: String,
            engine: InstallEngine,
            packageName: String?,
            versionName: String?,
            format: String?,
            obbEntries: List<String> = emptyList(),
            /** A batch has another package coming; see where this is read. */
            moreToFollow: Boolean = false,
            /** Numbers every event this install reports. */
            request: Long = InstallEvents.newRequest(),
        ) {
            val intent = Intent(context, InstallService::class.java)
                .putExtra(EXTRA_URI, uri)
                .putStringArrayListExtra(EXTRA_ENTRIES, ArrayList(entryNames))
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_ENGINE, engine.name)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_VERSION, versionName)
                .putExtra(EXTRA_FORMAT, format)
                .putStringArrayListExtra(EXTRA_OBB, ArrayList(obbEntries))
                .putExtra(EXTRA_MORE, moreToFollow)
                .putExtra(EXTRA_REQUEST, request)
            context.startForegroundService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** The job copying expansion files right now, which a newer install must not cut off. */
    @Volatile
    private var placing: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val uri = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_URI, Uri::class.java) }
        val entries = intent?.getStringArrayListExtra(EXTRA_ENTRIES)
        if (uri == null || entries == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val label = intent.getStringExtra(EXTRA_LABEL) ?: getString(R.string.app_name)
        val engine = runCatching { InstallEngine.valueOf(intent.getStringExtra(EXTRA_ENGINE)!!) }
            .getOrDefault(InstallEngine.ROOTLESS)

        goForeground(label, null)

        val meta = Meta(
            label = label,
            packageName = intent.getStringExtra(EXTRA_PACKAGE),
            versionName = intent.getStringExtra(EXTRA_VERSION),
            format = intent.getStringExtra(EXTRA_FORMAT),
            splitCount = entries.size.coerceAtLeast(1),
        )

        val moreToFollow = intent.getBooleanExtra(EXTRA_MORE, false)
        val request = intent.getLongExtra(EXTRA_REQUEST, InstallEvents.NO_REQUEST)
        // An install still waiting on something is replaced. One that is copying data files
        // is left to finish first: stopping it there leaves a truncated file behind.
        val previous = job
        val copying = previous?.takeIf { it === placing }
        if (copying == null) previous?.cancel()
        job = scope.launch {
            val self = coroutineContext[Job]
            copying?.join()
            val history = watchForHistory(meta, request)
            // Each job owns the archive it opened, so no other install can close it.
            var source: ArchiveSource? = null
            try {
                // A bare APK is read straight from its Uri; only containers are opened.
                if (entries.isNotEmpty()) source = ArchiveSource.open(this@InstallService, uri)
                val payloads = buildPayloads(uri, source, entries)
                // Progress arrives once per buffer. Rebuilding and posting a notification
                // for every 64 KB chunk (thousands of them for a 200 MB package) cost more
                // than the transfer itself, so updates are rate-limited.
                var lastProgressAt = 0L
                val onProgress: (Float) -> Unit = progress@{ fraction ->
                    val now = SystemClock.elapsedRealtime()
                    if (fraction < 1f && now - lastProgressAt < PROGRESS_INTERVAL_MS) return@progress
                    lastProgressAt = now
                    InstallEvents.post(InstallEvent.Progress(request, fraction))
                    notifyProgress(label, fraction)
                }
                val shell = engine.shell
                val succeeded = if (shell != null) {
                    // Silent install: the engine knows the outcome itself.
                    val options = Settings(this@InstallService).installOptions
                    val session = if (engine == InstallEngine.ROOT && options.asSystem) SystemShell else shell
                    val result = ShellInstaller.install(session, payloads, options, onProgress)
                    InstallEvents.post(
                        InstallEvent.Finished(
                            request, result.status, result.packageName ?: meta.packageName, result.message,
                        )
                    )
                    result.status == PackageInstaller.STATUS_SUCCESS
                } else {
                    awaitSystemAnswer(request, payloads, meta, label, onProgress)
                }

                val obbEntries = intent.getStringArrayListExtra(EXTRA_OBB).orEmpty()
                if (succeeded && obbEntries.isNotEmpty()) {
                    placing = self
                    // Whatever happens, the screen waiting for the data files hears back.
                    val result = try {
                        placeExpansionFiles(request, source, obbEntries, intent, engine, label)
                    } catch (t: CancellationException) {
                        throw t
                    } catch (t: Throwable) {
                        ObbResult.Unavailable(ObbResult.Reason.NO_ACCESS)
                    }
                    // Cleared first: the next batch item may start the moment it hears.
                    placing = null
                    InstallEvents.post(InstallEvent.ObbFinished(request, result))
                }
            } catch (t: CancellationException) {
                // A newer install replaced this one; whatever had to be told, has been.
                throw t
            } catch (t: Throwable) {
                InstallEvents.post(
                    InstallEvent.Finished(request, PackageInstaller.STATUS_FAILURE, null, t.message)
                )
            } finally {
                // stopSelf() leads to onDestroy cancelling this scope, which
                // would kill the log write mid-flight. Let it land first --
                // under NonCancellable, or a cancelled job would throw here
                // and skip the cleanup below.
                withContext(NonCancellable) {
                    withTimeoutOrNull(HISTORY_WRITE_TIMEOUT_MS) { history.join() }
                }
                history.cancel()
                runCatching { source?.close() }
                // Only the install that is still current tears the service down; a
                // replaced one must not stop the service that its successor is using.
                if (job === self) {
                    // Android refuses to let a background app start a foreground service,
                    // and a vendor's install prompt puts us in the background. So stay up
                    // until the next batch item arrives; its start cancels this wait.
                    if (moreToFollow) delay(NEXT_ITEM_WAIT_MS)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    // By start id, so a start request that has arrived (or is on its way)
                    // for the next batch item keeps the service alive instead of being
                    // destroyed along with the job it spawned.
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * The standard engine: commit, then wait on the user's answer to the system dialog. The
     * result arrives through [InstallResultReceiver]. Whatever else ends the wait (a cancel,
     * the deadline, a newer install) also gives the session up and reports it, so no screen is
     * left waiting and no dialog can later install something nobody is watching.
     */
    private suspend fun awaitSystemAnswer(
        request: Long,
        payloads: List<Payload>,
        meta: Meta,
        label: String,
        onProgress: (Float) -> Unit,
    ): Boolean = coroutineScope {
        // Subscribe before committing, so nothing can be missed.
        val finished = async {
            InstallEvents.events.first { it is InstallEvent.Finished && it.request == request }
                as InstallEvent.Finished
        }
        val cancelled = async { InstallEvents.cancels.first { it == request } }
        val waiting = launch {
            InstallEvents.events.first { it is InstallEvent.AwaitingUserAction && it.request == request }
            // Tapping the notification brings the app forward, which reopens the dialog.
            notifyProgress(label, null, getString(R.string.confirming))
        }
        yield()
        var session: Int? = null
        var settled = false
        try {
            val id = SessionInstaller.install(this@InstallService, payloads, request, onProgress)
            session = id
            when (val outcome = awaitConfirm(finished, cancelled, CONFIRM_TIMEOUT_MS)) {
                is ConfirmOutcome.Answered -> {
                    settled = true
                    outcome.finished.status == PackageInstaller.STATUS_SUCCESS
                }
                else -> {
                    SessionInstaller.abandon(this@InstallService, id)
                    // The system's own report wins, in case the user answered just in time.
                    val late = withTimeoutOrNull(ABANDON_REPORT_MS) { finished.await() }
                    if (late == null) {
                        InstallEvents.post(
                            aborted(request, meta, "Timed out waiting for confirmation".takeIf {
                                outcome == ConfirmOutcome.TimedOut
                            })
                        )
                    }
                    settled = true
                    late?.status == PackageInstaller.STATUS_SUCCESS
                }
            }
        } finally {
            val abandoned = session
            if (!settled && abandoned != null) {
                // Replaced or torn down while waiting.
                SessionInstaller.abandon(this@InstallService, abandoned)
                InstallEvents.post(aborted(request, meta, null))
            }
            finished.cancel()
            cancelled.cancel()
            waiting.cancel()
        }
    }

    private fun aborted(request: Long, meta: Meta, message: String?) = InstallEvent.Finished(
        request, PackageInstaller.STATUS_FAILURE_ABORTED, meta.packageName, message,
    )

    /**
     * Runs after the APKs are in, because the expansion files are only
     * useful once the package they belong to exists.
     */
    private suspend fun placeExpansionFiles(
        request: Long,
        source: ArchiveSource?,
        obbEntries: List<String>,
        intent: Intent,
        engine: InstallEngine,
        label: String,
    ): ObbResult {
        val zip = source?.zip ?: return ObbResult.Unavailable(ObbResult.Reason.NO_ACCESS)

        val files = ObbInstaller.collect(
            entryNames = obbEntries,
            sizeOf = { name -> zip.getEntry(name)?.size ?: 0L },
            fallbackPackage = intent.getStringExtra(EXTRA_PACKAGE),
        )
        if (files.isEmpty()) return ObbResult.Placed(0, "none")

        var lastProgressAt = 0L
        return ObbInstaller.place(
            files = files,
            engine = engine,
            open = { file ->
                zip.getInputStream(zip.getEntry(file.entryName) ?: throw IOException(file.entryName))
            },
            onProgress = progress@{ fraction ->
                val now = SystemClock.elapsedRealtime()
                if (fraction < 1f && now - lastProgressAt < PROGRESS_INTERVAL_MS) return@progress
                lastProgressAt = now
                InstallEvents.post(InstallEvent.ObbProgress(request, fraction))
                notifyProgress(label, fraction)
            },
        )
    }

    private class Meta(
        val label: String,
        val packageName: String?,
        val versionName: String?,
        val format: String?,
        val splitCount: Int,
    )

    /**
     * Log the outcome exactly once, whichever engine produced it and however
     * the install ended.
     */
    private fun CoroutineScope.watchForHistory(meta: Meta, request: Long): Job = launch {
        val result = InstallEvents.events.first { it is InstallEvent.Finished && it.request == request }
                as InstallEvent.Finished
        InstallHistory(this@InstallService).record(
            InstallRecord(
                timestamp = System.currentTimeMillis(),
                label = meta.label,
                packageName = result.packageName ?: meta.packageName,
                versionName = meta.versionName,
                format = meta.format,
                splitCount = meta.splitCount,
                success = result.status == PackageInstaller.STATUS_SUCCESS,
                message = if (result.status == PackageInstaller.STATUS_SUCCESS) null
                else FailureText.of(this@InstallService, result.status, result.rawMessage),
            )
        )
    }

    private fun buildPayloads(uri: Uri, source: ArchiveSource?, entries: List<String>): List<Payload> {
        if (source == null) {
            // The picked file is itself a bare APK.
            val size = runCatching {
                contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
            }.getOrNull() ?: -1L
            return listOf(
                Payload("base.apk", size) {
                    contentResolver.openInputStream(uri) ?: throw IOException("cannot open $uri")
                }
            )
        }
        return entries.map { name ->
            val entry = source.zip.getEntry(name) ?: throw IOException("missing entry $name")
            Payload(name.substringAfterLast('/'), entry.size) { source.zip.getInputStream(entry) }
        }
    }

    private fun goForeground(label: String, fraction: Float?) {
        val notification = buildNotification(label, fraction)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notifyProgress(label: String, fraction: Float?, title: String? = null) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(label, fraction, title))
    }

    private fun buildNotification(label: String, fraction: Float?, title: String? = null): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_install),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) }
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title ?: getString(R.string.installing))
            .setContentText(label)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .apply {
                if (fraction != null) setProgress(100, (fraction * 100).toInt(), false)
                else setProgress(0, 0, true)
            }
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
