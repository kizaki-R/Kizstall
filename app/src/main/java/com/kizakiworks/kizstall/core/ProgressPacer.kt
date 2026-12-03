package com.kizakiworks.kizstall.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Turns the installer's bursty progress into a figure that counts up.
 *
 * Writing the files is the part that can be measured and covers 0–90 %. The commit that
 * follows reports nothing, so the figure eases towards 99 % while it runs, and reaches
 * 100 % only once the system has said the install is done.
 */
class ProgressPacer {

    /** What to show, 0..1. It never goes back and never leaps. */
    var shown = 0f
        private set

    private var written = 0f
    private var committingFor = 0f
    private var finished = false

    /** True once the files are in and only the system's part is left. */
    val committing: Boolean get() = !finished && shown >= WRITE_SHARE

    val complete: Boolean get() = finished && shown >= 1f

    /** True once everything has been handed to the system, however far [shown] has got. */
    val filesWritten: Boolean get() = written >= 1f

    fun written(fraction: Float) {
        written = max(written, fraction.coerceIn(0f, 1f))
    }

    fun finish() {
        finished = true
    }

    /** Moves [shown] on by [seconds] of animation and returns it. */
    fun advance(seconds: Float): Float {
        // A stalled frame must not turn into a visible jump.
        val step = seconds.coerceIn(0f, MAX_STEP_SECONDS)
        val target = when {
            finished -> 1f
            written >= 1f -> {
                committingFor += step
                WRITE_SHARE + (COMMIT_CEILING - WRITE_SHARE) * (1f - exp(-committingFor / COMMIT_EASE_SECONDS))
            }
            else -> written * WRITE_SHARE
        }
        val gap = target - shown
        if (gap <= 0f) return shown
        val speed = if (finished) FINISH_SPEED else (gap * CATCH_UP).coerceIn(MIN_SPEED, MAX_SPEED)
        shown = min(target, shown + speed * step)
        return shown
    }

    companion object {
        const val WRITE_SHARE = 0.9f
        const val COMMIT_CEILING = 0.99f
        private const val COMMIT_EASE_SECONDS = 6f
        private const val MAX_STEP_SECONDS = 0.032f

        // Fractions of the whole bar per second.
        private const val MIN_SPEED = 0.08f
        private const val MAX_SPEED = 0.55f
        private const val FINISH_SPEED = 1.1f
        private const val CATCH_UP = 4f
    }
}
