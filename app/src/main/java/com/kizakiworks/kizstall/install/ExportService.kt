package com.kizakiworks.kizstall.install

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.Language
import com.kizakiworks.kizstall.core.InstalledApp
import com.kizakiworks.kizstall.core.InstalledApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface ExportEvent {
    data class Progress(val fraction: Float) : ExportEvent
    data class Finished(val success: Boolean, val label: String, val message: String?) : ExportEvent
}

object ExportEvents {
    private val _events = kotlinx.coroutines.flow.MutableSharedFlow<ExportEvent>(extraBufferCapacity = 64)
    val events = _events as kotlinx.coroutines.flow.SharedFlow<ExportEvent>
    fun post(event: ExportEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Exports an installed app to a `.apks` the user picked a location for.
 * A large app takes long enough that this needs to outlive the Activity,
 * for the same reason installs do.
 */
class ExportService : Service() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Language.wrap(newBase))
    }

    companion object {
        private const val CHANNEL_ID = "export"
        private const val NOTIFICATION_ID = 2
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_TARGET = "target"

        fun start(context: Context, packageName: String, target: Uri) {
            context.startForegroundService(
                Intent(context, ExportService::class.java)
                    .putExtra(EXTRA_PACKAGE, packageName)
                    .putExtra(EXTRA_TARGET, target)
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        val target = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_TARGET, Uri::class.java) }
        if (pkg == null || target == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = InstalledApps.list(this, includeSystem = true).firstOrNull { it.packageName == pkg }
        goForeground(app?.label ?: pkg, null)

        scope.launch {
            val label = app?.label ?: pkg
            try {
                if (app == null) throw IOException("package not found: $pkg")
                contentResolver.openOutputStream(target)?.use { out ->
                    ApksExporter.export(app, out) { fraction ->
                        ExportEvents.post(ExportEvent.Progress(fraction))
                        notifyProgress(label, fraction)
                    }
                } ?: throw IOException("cannot write to $target")
                ExportEvents.post(ExportEvent.Finished(true, label, null))
            } catch (t: Throwable) {
                // A partial file is worse than none: the user would think the
                // export worked and only find out when the install fails.
                runCatching { deleteTarget(target) }
                ExportEvents.post(ExportEvent.Finished(false, label, t.message))
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun deleteTarget(target: Uri) {
        android.provider.DocumentsContract.deleteDocument(contentResolver, target)
    }

    private fun goForeground(label: String, fraction: Float?) {
        val notification = buildNotification(label, fraction)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notifyProgress(label: String, fraction: Float) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(label, fraction))
    }

    private fun buildNotification(label: String, fraction: Float?): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_export),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) }
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(getString(R.string.exporting))
            .setContentText(label)
            .setOngoing(true)
            .setSilent(true)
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
