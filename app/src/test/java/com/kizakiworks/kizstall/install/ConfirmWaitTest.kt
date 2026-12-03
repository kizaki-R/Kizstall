package com.kizakiworks.kizstall.install

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmWaitTest {

    private val answer = InstallEvent.Finished(7, 0, "com.example", null)

    @Test
    fun `an answer from the system ends the wait`() = runBlocking {
        val outcome = awaitConfirm(CompletableDeferred(answer), CompletableDeferred<Unit>(), 1_000)

        assertEquals(ConfirmOutcome.Answered(answer), outcome)
    }

    @Test
    fun `a cancel from the screen ends the wait`() = runBlocking {
        val never = CompletableDeferred<InstallEvent.Finished>()

        val outcome = awaitConfirm(never, CompletableDeferred(Unit), 1_000)

        assertEquals(ConfirmOutcome.Cancelled, outcome)
    }

    @Test
    fun `a real answer beats a cancel arriving with it`() = runBlocking {
        val outcome = awaitConfirm(CompletableDeferred(answer), CompletableDeferred(Unit), 1_000)

        assertEquals(ConfirmOutcome.Answered(answer), outcome)
    }

    @Test
    fun `silence ends at the deadline`() = runBlocking {
        val outcome = awaitConfirm(
            CompletableDeferred<InstallEvent.Finished>(), CompletableDeferred<Unit>(), 20,
        )

        assertEquals(ConfirmOutcome.TimedOut, outcome)
    }
}
