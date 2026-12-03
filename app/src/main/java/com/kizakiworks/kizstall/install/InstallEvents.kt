package com.kizakiworks.kizstall.install

import android.content.Intent
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Everything carries the [request] it belongs to. Several screens listen, installs replace one
 * another, and a cancelled one can still report late; without the number any of those would be
 * taken for someone else's result.
 */
sealed interface InstallEvent {
    val request: Long

    data class Progress(override val request: Long, val fraction: Float) : InstallEvent

    /**
     * The standard engine is committed and the system wants an answer. [confirm] opens its
     * dialog, and may be opened again for as long as [sessionId] is waiting.
     */
    data class AwaitingUserAction(
        override val request: Long,
        val sessionId: Int,
        val confirm: Intent?,
    ) : InstallEvent

    data class Finished(
        override val request: Long,
        val status: Int,
        val packageName: String?,
        val rawMessage: String?,
    ) : InstallEvent

    /** Expansion files are placed after the APKs land, so it reports separately. */
    data class ObbProgress(override val request: Long, val fraction: Float) : InstallEvent
    data class ObbFinished(override val request: Long, val result: ObbResult) : InstallEvent
}

/**
 * Bridge from the install service and the manifest-registered result
 * receiver to whoever is listening (the ViewModel). Both run outside the
 * Activity's lifetime, so the flow has to be process-scoped.
 */
object InstallEvents {
    /** What the receiver reports for work nobody numbered, such as an uninstall. */
    const val NO_REQUEST = 0L

    // Starts from the clock, so a result left over from a killed process cannot match.
    private val counter = AtomicLong(System.currentTimeMillis())

    fun newRequest(): Long = counter.incrementAndGet()

    private val _events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<InstallEvent> = _events.asSharedFlow()
    fun post(event: InstallEvent) {
        _events.tryEmit(event)
    }

    private val _cancels = MutableSharedFlow<Long>(extraBufferCapacity = 8)
    val cancels: SharedFlow<Long> = _cancels.asSharedFlow()

    /** Asks whoever is waiting on [request] to give it up. */
    fun requestCancel(request: Long) {
        _cancels.tryEmit(request)
    }
}
