package com.kizakiworks.kizstall.install

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** How a wait on the system's confirmation ended. */
sealed interface ConfirmOutcome {
    data class Answered(val finished: InstallEvent.Finished) : ConfirmOutcome
    data object Cancelled : ConfirmOutcome
    data object TimedOut : ConfirmOutcome
}

/**
 * Waits for the system's answer, a cancel from the screen, or the deadline, whichever comes
 * first. A real answer wins over a cancel that arrives at the same moment.
 */
suspend fun awaitConfirm(
    finished: Deferred<InstallEvent.Finished>,
    cancelled: Deferred<*>,
    timeoutMs: Long,
): ConfirmOutcome = withTimeoutOrNull(timeoutMs) {
    select<ConfirmOutcome> {
        finished.onAwait { ConfirmOutcome.Answered(it) }
        cancelled.onAwait { ConfirmOutcome.Cancelled }
    }
} ?: ConfirmOutcome.TimedOut
