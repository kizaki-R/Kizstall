package com.kizakiworks.kizstall.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kizakiworks.kizstall.R
import com.kizakiworks.kizstall.core.ArchSpec
import com.kizakiworks.kizstall.core.ArchiveFormat
import com.kizakiworks.kizstall.core.ArchiveInfo
import com.kizakiworks.kizstall.core.ArchiveInspector
import com.kizakiworks.kizstall.core.ArchiveSource
import com.kizakiworks.kizstall.core.ArchiveWarning
import com.kizakiworks.kizstall.core.FailureText
import com.kizakiworks.kizstall.core.InspectException
import com.kizakiworks.kizstall.core.Language
import com.kizakiworks.kizstall.core.Preflight
import com.kizakiworks.kizstall.core.PreflightIssue
import com.kizakiworks.kizstall.core.Settings
import com.kizakiworks.kizstall.core.SplitCategory
import com.kizakiworks.kizstall.core.SplitItem
import com.kizakiworks.kizstall.install.InstallEvent
import com.kizakiworks.kizstall.install.InstallEvents
import com.kizakiworks.kizstall.core.ProgressPacer
import com.kizakiworks.kizstall.core.SilentInstall
import com.kizakiworks.kizstall.core.PackageTitle
import com.kizakiworks.kizstall.core.PackageSize
import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.kizakiworks.kizstall.install.InstallService
import com.kizakiworks.kizstall.install.ObbResult
import com.kizakiworks.kizstall.install.SessionInstaller
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.File

enum class QueueStatus { PENDING, INSTALLING, INSTALLED, FAILED, UNREADABLE, SKIPPED }

data class QueueItem(
    val uri: Uri,
    val name: String,
    val status: QueueStatus = QueueStatus.PENDING,
    val info: ArchiveInfo? = null,
    val entries: List<String> = emptyList(),
    val message: String? = null,
    val progress: Float = 0f,
    /** How far the expansion files are, while they are being copied. */
    val dataCopied: Float? = null,
    /** The system's confirmation is up for this item. */
    val awaitingConfirm: Boolean = false,
    val cancelling: Boolean = false,
)

/** A system confirmation the screen should open now. */
data class ConfirmRequest(val token: Long, val intent: Intent)

/** The package an install is working on, kept so every later screen can name it. */
data class InstallSubject(
    val name: String,
    val version: String?,
    val format: ArchiveFormat,
    val arch: ArchSpec,
    /** Size of the APKs being written. Expansion files report their own progress. */
    val bytes: Long = 0L,
    /** As picked, shown small under the name. */
    val fileName: String = "",
    /** Expansion files follow the APKs. */
    val hasData: Boolean = false,
)

sealed interface UiState {
    data object Home : UiState
    data object Parsing : UiState
    data class Ready(
        val info: ArchiveInfo,
        val selected: Set<String>,
        val issues: List<PreflightIssue> = emptyList(),
    ) : UiState

    /** Several packages picked at once; each is auto-configured and run in turn. */
    data class Queued(val items: List<QueueItem>, val running: Boolean = false) : UiState

    data class Installing(
        val progress: Float,
        val subject: InstallSubject? = null,
        /** The files are in; the system is finishing up and reports nothing. */
        val committing: Boolean = false,
        /** How far the expansion files are, while they are being copied. */
        val dataCopied: Float? = null,
    ) : UiState
    data class Confirming(val subject: InstallSubject? = null, val cancelling: Boolean = false) : UiState
    data class Done(
        val success: Boolean,
        val packageName: String?,
        val message: String,
        val detail: String?,
        val obbNote: String? = null,
        /** A Shizuku or Root install that a system screen seems to have got in the way of. */
        val interrupted: Boolean = false,
        val subject: InstallSubject? = null,
    ) : UiState
    data class Failed(val message: String) : UiState
}

/** The name Android shows for an installed package, or null if it is not installed. */
internal fun installedLabel(context: Context, packageName: String): String? = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrNull()

private const val CANCEL_REPORT_MS = 5_000L

private const val FRAME_MS = 16L
private const val FULL_BAR_HOLD_MS = 950L

class InstallViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow<UiState>(UiState.Home)
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val settings = Settings(app)
    private var source: ArchiveSource? = null

    /** The single install this screen started and is still waiting to hear about. */
    private var pending: InstallSubject? = null
    private var pendingRequest = InstallEvents.NO_REQUEST

    /** The number of the batch item installing now. */
    private var queueRequest = InstallEvents.NO_REQUEST

    /** The confirmation the system is waiting on, if one is. */
    private var confirm: InstallEvent.AwaitingUserAction? = null
    private var confirmToken = 0L

    private val _confirmRequest = MutableStateFlow<ConfirmRequest?>(null)
    /** Set while a confirmation wants opening; the activity does it once it is in front. */
    val confirmRequest: StateFlow<ConfirmRequest?> = _confirmRequest.asStateFlow()

    /** Paces the percentage on screen, for the single install or the current batch item. */
    private var pacer: ProgressPacer? = null
    private var counting: Job? = null

    /** A success held back while the percentage finishes counting to 100. */
    private var held: UiState.Done? = null

    /** A success whose expansion files are still being copied. */
    private var awaitingData: UiState.Done? = null

    /** Whether the running install should need nobody, and since when something covered us. */
    private var silent = false
    private var coveredSince: Long? = null

    init {
        viewModelScope.launch {
            InstallEvents.events.collect { e ->
                when (e) {
                    is InstallEvent.Progress -> if (ours(e)) pacer?.written(e.fraction)

                    is InstallEvent.AwaitingUserAction -> if (ours(e)) onAwaiting(e)

                    // The queue tracks its own per-item outcome; past clearing the
                    // confirmation, this branch owns only the single-package flow.
                    is InstallEvent.Finished -> {
                        if (e.request == confirm?.request) clearConfirm()
                        if (e.request == pendingRequest) onFinished(e)
                    }

                    is InstallEvent.ObbProgress -> if (ours(e)) {
                        (_state.value as? UiState.Installing)?.let {
                            _state.value = it.copy(dataCopied = e.fraction)
                        }
                        (_state.value as? UiState.Queued)?.let { queued ->
                            val index = queued.items.indexOfFirst { it.status == QueueStatus.INSTALLING }
                            if (index >= 0) updateItem(index) { it.copy(dataCopied = e.fraction) }
                        }
                    }

                    is InstallEvent.ObbFinished -> if (e.request == pendingRequest) {
                        awaitingData?.let { done ->
                            awaitingData = null
                            settle(done.copy(obbNote = obbText(e.result)))
                        }
                    }
                }
            }
        }
        // Imports left behind by a killed process would otherwise sit in
        // cache forever; they are only ever valid within one session.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { File(app.cacheDir, "imports").listFiles()?.forEach { it.delete() } }
        }
    }

    /** Whether this screen started the install an event belongs to. */
    private fun ours(e: InstallEvent): Boolean =
        e.request != InstallEvents.NO_REQUEST && (e.request == pendingRequest || e.request == queueRequest)

    private fun onAwaiting(e: InstallEvent.AwaitingUserAction) {
        // The same session reporting again is not a reason to throw its dialog up again.
        val seen = confirm?.sessionId == e.sessionId
        confirm = e
        (_state.value as? UiState.Installing)?.let { _state.value = UiState.Confirming(it.subject) }
        if (e.request == queueRequest) updateRunning { it.copy(awaitingConfirm = true) }
        if (!seen) reshowConfirm()
    }

    /** Opens the waiting confirmation, again if it has been lost behind something. */
    fun reshowConfirm() {
        val intent = confirm?.confirm ?: return
        _confirmRequest.value = ConfirmRequest(++confirmToken, intent)
    }

    fun onConfirmLaunched(token: Long) {
        if (_confirmRequest.value?.token == token) _confirmRequest.value = null
    }

    /** Gives up the install that is waiting on the user. */
    fun cancelConfirm() {
        val waiting = confirm ?: return
        (_state.value as? UiState.Confirming)?.let { _state.value = it.copy(cancelling = true) }
        updateRunning { it.copy(cancelling = true) }
        _confirmRequest.value = null
        viewModelScope.launch {
            val answer = async {
                InstallEvents.events.first { it is InstallEvent.Finished && it.request == waiting.request }
            }
            yield()
            InstallEvents.requestCancel(waiting.request)
            if (withTimeoutOrNull(CANCEL_REPORT_MS) { answer.await() } == null) {
                // Nobody is waiting on it any more, so give the session up from here.
                answer.cancel()
                SessionInstaller.abandon(getApplication(), waiting.sessionId)
                InstallEvents.post(
                    InstallEvent.Finished(waiting.request, PackageInstaller.STATUS_FAILURE_ABORTED, null, null)
                )
            }
        }
    }

    private fun clearConfirm() {
        confirm = null
        _confirmRequest.value = null
        updateRunning { it.copy(awaitingConfirm = false, cancelling = false) }
    }

    private fun updateRunning(transform: (QueueItem) -> QueueItem) {
        val queued = _state.value as? UiState.Queued ?: return
        val index = queued.items.indexOfFirst { it.status == QueueStatus.INSTALLING }
        if (index >= 0) updateItem(index, transform)
    }

    fun load(uri: Uri) {
        if (_state.value is UiState.Installing || _state.value is UiState.Confirming) return
        closeSource()
        _state.value = UiState.Parsing
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { ArchiveInspector.inspect(getApplication(), uri, settings.extraLanguages) }
                .onSuccess { r ->
                    source = r.source
                    val preselected = r.info.splits
                        .filter { it.recommended || it.required }
                        .map { it.entryName }
                        .toSet()
                    _state.value = UiState.Ready(r.info, preselected, runPreflight(r.info, preselected))
                }
                .onFailure { t -> _state.value = UiState.Failed(inspectErrorText(t)) }
        }
    }

    /**
     * Multi-select path. Each package is inspected up front so the queue can
     * show what it is about to install, and splits are taken from the
     * device-matched recommendation rather than asking per package.
     */
    fun loadQueue(uris: List<Uri>) {
        if (uris.size == 1) return load(uris.first())
        closeSource()
        _state.value = UiState.Parsing
        viewModelScope.launch(Dispatchers.IO) {
            val items = uris.map { uri ->
                runCatching { ArchiveInspector.inspect(getApplication(), uri, settings.extraLanguages) }
                    .onSuccess { it.source?.close() }
                    .fold(
                        onSuccess = { r ->
                            // A package that has native code, none of it for this CPU, would
                            // install and then refuse to run; say so and leave it out.
                            val noAbi = ArchiveWarning.NO_ABI_MATCH in r.info.warnings
                            QueueItem(
                                uri = uri,
                                name = titleOf(r.info),
                                status = if (noAbi) QueueStatus.SKIPPED else QueueStatus.PENDING,
                                message = if (noAbi) localized().getString(
                                    R.string.queue_skip_abi, Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                                ) else null,
                                info = r.info,
                                entries = if (r.info.format == ArchiveFormat.APK) emptyList()
                                else r.info.splits.filter { it.recommended || it.required }
                                    .map { it.entryName },
                            )
                        },
                        onFailure = { t ->
                            QueueItem(
                                uri = uri,
                                name = ArchiveSource.displayName(getApplication(), uri),
                                status = QueueStatus.UNREADABLE,
                                message = inspectErrorText(t),
                            )
                        },
                    )
            }
            _state.value = UiState.Queued(items)
        }
    }

    fun installQueue() {
        val queued = _state.value as? UiState.Queued ?: return
        if (queued.running) return
        val app = getApplication<Application>()
        _state.value = queued.copy(running = true)

        viewModelScope.launch {
            queued.items.forEachIndexed { index, item ->
                // Retrying re-runs whatever has not landed yet.
                if (item.info == null || !item.willInstall()) return@forEachIndexed
                updateItem(index) { it.copy(status = QueueStatus.INSTALLING, progress = 0f) }

                val itemPacer = ProgressPacer().also { pacer = it }
                val itemCount = countUp(itemPacer) { shown -> updateItem(index) { it.copy(progress = shown) } }

                // Subscribe before starting so the outcome cannot land first.
                val request = InstallEvents.newRequest()
                queueRequest = request
                val outcome = async {
                    InstallEvents.events.first { it is InstallEvent.Finished && it.request == request }
                }
                val dataFiles = if (item.info.obbEntries.isEmpty()) null
                else async {
                    InstallEvents.events.first { it is InstallEvent.ObbFinished && it.request == request }
                }
                yield()
                runCatching {
                    InstallService.start(
                        context = app,
                        uri = item.uri,
                        entryNames = item.entries,
                        label = item.name,
                        engine = settings.engine,
                        packageName = item.info.packageName,
                        versionName = item.info.versionName,
                        format = item.info.format.label,
                        obbEntries = item.info.obbEntries,
                        moreToFollow = queued.items.drop(index + 1).any { it.willInstall() },
                        request = request,
                    )
                }.onFailure { error ->
                    outcome.cancel()
                    dataFiles?.cancel()
                    itemCount.cancel()
                    updateItem(index) {
                        it.copy(status = QueueStatus.FAILED, message = error.message)
                    }
                    return@forEachIndexed
                }

                val result = outcome.await() as InstallEvent.Finished
                val ok = result.status == PackageInstaller.STATUS_SUCCESS
                // Moving on while the data files copy would leave them truncated.
                val data = if (ok) (dataFiles?.await() as InstallEvent.ObbFinished?)?.result else null
                if (!ok) dataFiles?.cancel()
                if (ok) {
                    itemPacer.finish()
                    itemCount.join()
                } else {
                    itemCount.cancel()
                }
                updateItem(index) {
                    it.copy(
                        status = if (ok) QueueStatus.INSTALLED else QueueStatus.FAILED,
                        // The raw installer text rides along: the generic "unknown error" alone
                        // gave nothing to act on when a batch item failed.
                        message = if (ok) {
                            (data as? ObbResult.Unavailable)?.let { missing -> obbText(missing) }
                        } else listOfNotNull(
                            failureText(result),
                            result.rawMessage?.takeIf { it.isNotBlank() },
                        ).joinToString("\n"),
                        dataCopied = null,
                        awaitingConfirm = false,
                        cancelling = false,
                    )
                }
            }
            queueRequest = InstallEvents.NO_REQUEST
            (_state.value as? UiState.Queued)?.let { _state.value = it.copy(running = false) }
        }
    }

    private fun QueueItem.willInstall(): Boolean =
        info != null && status != QueueStatus.UNREADABLE && status != QueueStatus.SKIPPED &&
            status != QueueStatus.INSTALLED

    private fun updateItem(index: Int, transform: (QueueItem) -> QueueItem) {
        val queued = _state.value as? UiState.Queued ?: return
        _state.value = queued.copy(
            items = queued.items.mapIndexed { i, item -> if (i == index) transform(item) else item }
        )
    }

    fun toggle(item: SplitItem) {
        val ready = _state.value as? UiState.Ready ?: return
        if (item.required) return
        val sel = ready.selected.toMutableSet()
        val added = sel.add(item.entryName)
        if (!added) sel.remove(item.entryName)
        rememberLanguageChoice(item, added)
        _state.value = ready.copy(selected = sel, issues = runPreflight(ready.info, sel))
    }

    /**
     * Treat a hand-picked language split as a standing preference, so the
     * same box does not have to be ticked on every package.
     */
    private fun rememberLanguageChoice(item: SplitItem, kept: Boolean) {
        if (item.category != SplitCategory.LANGUAGE) return
        val language = item.config?.substringBefore('_')?.takeIf { it.isNotEmpty() } ?: return
        settings.extraLanguages =
            if (kept) settings.extraLanguages + language
            else settings.extraLanguages - language
    }

    fun install() {
        val ready = _state.value as? UiState.Ready ?: return
        if (Preflight.hasBlocker(ready.issues)) return
        val app = getApplication<Application>()

        val entries =
            if (ready.info.format == ArchiveFormat.APK) emptyList()
            else ready.info.splits
                .filter { it.required || it.entryName in ready.selected }
                .map { it.entryName }

        val subject = InstallSubject(
            name = titleOf(ready.info),
            fileName = ready.info.fileName,
            hasData = ready.info.obbEntries.isNotEmpty(),
            version = ready.info.versionName,
            format = ready.info.format,
            arch = ArchSpec.of(ready.info, entries),
            bytes = PackageSize.apkBytes(ready.info.splits, ready.selected),
        )
        counting?.cancel()
        held = null
        awaitingData = null
        silent = settings.engine.isSilent
        coveredSince = null
        _state.value = UiState.Installing(0f, subject)
        pending = subject
        clearConfirm()
        val request = InstallEvents.newRequest()
        pendingRequest = request
        val progress = ProgressPacer().also { pacer = it }
        counting = countUp(progress) { shown ->
            (_state.value as? UiState.Installing)?.let {
                _state.value = it.copy(progress = shown, committing = progress.committing)
            }
        }
        // Hand the archive to the service; the UI's copy is no longer needed
        // and holding a second file descriptor open serves no purpose.
        closeSource()
        runCatching {
            InstallService.start(
                context = app,
                uri = ready.info.uri,
                entryNames = entries,
                label = subject.name,
                engine = settings.engine,
                packageName = ready.info.packageName,
                versionName = ready.info.versionName,
                format = ready.info.format.label,
                obbEntries = ready.info.obbEntries,
                request = request,
            )
        }.onFailure { t ->
            pending = null
            counting?.cancel()
            _state.value = UiState.Done(false, null, localized().getString(R.string.err_unknown), t.message, subject = subject)
        }
    }

    fun reset() {
        counting?.cancel()
        held = null
        awaitingData = null
        closeSource()
        _state.value = UiState.Home
    }

    private fun runPreflight(info: ArchiveInfo, selected: Set<String>): List<PreflightIssue> {
        return Preflight.check(
            getApplication(), info.baseManifest, PackageSize.apkBytes(info.splits, selected),
            info.certSha256, info.obbBytes,
        )
    }

    /**
     * The activity lost the front. Once the files are in, a silent install has no screen of
     * its own to show, so whatever came up is worth remembering.
     */
    fun screenCovered() {
        if (pending != null && silent && coveredSince == null && pacer?.filesWritten == true) {
            coveredSince = SystemClock.elapsedRealtime()
        }
    }

    private fun onFinished(e: InstallEvent.Finished) {
        // Every open screen hears every result. Opening a file while the app is already
        // open makes a second one, and only the screen that started the install reacts.
        val subject = pending ?: return
        pending = null
        val success = e.status == PackageInstaller.STATUS_SUCCESS
        val done = if (success) {
            UiState.Done(true, e.packageName, localized().getString(R.string.success_title), null, subject = subject)
        } else {
            UiState.Done(false, e.packageName, failureText(e), e.rawMessage?.ifEmpty { null }, subject = subject)
        }
        val covered = coveredSince?.let { SystemClock.elapsedRealtime() - it }
        val result = done.copy(interrupted = silent && SilentInstall.wasInterrupted(e.rawMessage, covered))
        if (success && subject.hasData) {
            // Not finished yet: opening the app now would find half its data.
            awaitingData = result
            if (_state.value is UiState.Confirming) {
                _state.value = UiState.Installing(pacer?.shown ?: 0f, subject, committing = true)
            }
            return
        }
        settle(result)
    }

    /** Shows a result, letting the figure count to 100 first when it succeeded. */
    private fun settle(done: UiState.Done) {
        val success = done.success
        val running = counting?.takeIf { it.isActive }
        if (!success || running == null || _state.value !is UiState.Installing) {
            running?.cancel()
            _state.value = done
            return
        }
        // Let the figure reach 100 before the result takes the screen.
        held = done
        pacer?.finish()
        viewModelScope.launch {
            running.join()
            delay(FULL_BAR_HOLD_MS)
            val result = held ?: return@launch
            held = null
            if (_state.value is UiState.Installing) _state.value = result
        }
    }

    /** The package's own name, the installed app's, or what can be made of the file name. */
    private fun titleOf(info: ArchiveInfo): String =
        info.appName
            ?: info.packageName?.let { installedLabel(getApplication(), it) }
            ?: PackageTitle.fromFile(info.fileName, info.packageName)

    /** Ticks [progress] once a frame until it reads 100 %. */
    private fun countUp(progress: ProgressPacer, show: (Float) -> Unit): Job = viewModelScope.launch {
        var last = SystemClock.elapsedRealtime()
        while (!progress.complete) {
            delay(FRAME_MS)
            val now = SystemClock.elapsedRealtime()
            show(progress.advance((now - last) / 1000f))
            last = now
        }
    }

    private fun obbText(result: ObbResult): String? {
        val app = getApplication<Application>()
        return when (result) {
            is ObbResult.Placed ->
                if (result.count == 0) null
                else localized().getString(R.string.obb_placed, result.count)
            is ObbResult.Unavailable -> when (result.reason) {
                ObbResult.Reason.NEEDS_PRIVILEGE -> localized().getString(R.string.obb_needs_privilege)
                ObbResult.Reason.NO_ACCESS -> localized().getString(R.string.obb_no_access)
            }
        }
    }

    /** The application context does not follow an in-app language choice below Android 13. */
    private fun localized(): Context = Language.wrap(getApplication())

    private fun failureText(e: InstallEvent.Finished): String =
        FailureText.of(localized(), e.status, e.rawMessage)

    private fun inspectErrorText(t: Throwable): String {
        val app = getApplication<Application>()
        return when ((t as? InspectException)?.kind) {
            InspectException.Kind.NOT_A_ZIP -> localized().getString(R.string.not_a_zip)
            InspectException.Kind.CANT_OPEN -> localized().getString(R.string.cant_open)
            InspectException.Kind.NO_APK_INSIDE -> localized().getString(R.string.no_apk_inside)
            InspectException.Kind.AAB_NOT_INSTALLABLE -> localized().getString(R.string.aab_not_installable)
            null -> localized().getString(R.string.parse_error, t.message ?: t.javaClass.simpleName)
        }
    }

    private fun closeSource() {
        val s = source
        source = null
        if (s != null) viewModelScope.launch(Dispatchers.IO) { s.close() }
    }

    override fun onCleared() {
        source?.close()
        source = null
    }
}
