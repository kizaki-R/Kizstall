package com.kizakiworks.kizstall.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressPacerTest {

    private val frame = 0.016f

    private fun ProgressPacer.run(seconds: Float): List<Float> =
        List((seconds / frame).toInt()) { advance(frame) }

    private fun biggestStep(values: List<Float>): Float =
        (listOf(0f) + values).zipWithNext { a, b -> b - a }.maxOrNull() ?: 0f

    @Test
    fun `a burst of progress is counted up instead of jumped to`() {
        val pacer = ProgressPacer()
        pacer.written(0.07f)
        val first = pacer.run(1f)
        pacer.written(0.7f)
        val second = pacer.run(2f)

        val all = first + second
        assertTrue(biggestStep(all) < 0.025f)
        assertTrue(all.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(0.7f * ProgressPacer.WRITE_SHARE, all.last(), 0.01f)
    }

    @Test
    fun `the figure stays below a hundred until the install is done`() {
        val pacer = ProgressPacer()
        pacer.written(1f)
        pacer.run(120f)

        assertTrue(pacer.shown > ProgressPacer.WRITE_SHARE)
        assertTrue(pacer.shown < 1f)
        assertTrue(pacer.committing)
    }

    @Test
    fun `finishing counts the rest of the way to a hundred quickly`() {
        val pacer = ProgressPacer()
        pacer.written(0.1f)
        pacer.run(0.2f)
        pacer.finish()
        val rest = pacer.run(1f)

        assertTrue(pacer.complete)
        assertEquals(1f, rest.last(), 0f)
        assertTrue(rest.zipWithNext().all { (a, b) -> b - a < 0.025f })
    }

    @Test
    fun `a long stall does not become a jump`() {
        val pacer = ProgressPacer()
        pacer.written(1f)

        assertTrue(pacer.advance(5f) < 0.05f)
    }

    @Test
    fun `late or lower reports never move the figure back`() {
        val pacer = ProgressPacer()
        pacer.written(0.6f)
        pacer.run(2f)
        val before = pacer.shown
        pacer.written(0.2f)
        pacer.run(0.5f)

        assertTrue(pacer.shown >= before)
    }
}
