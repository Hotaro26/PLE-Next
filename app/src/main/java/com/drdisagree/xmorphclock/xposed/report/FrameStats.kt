package com.drdisagree.xmorphclock.xposed.report

import android.os.SystemClock
import android.view.View
import com.drdisagree.xmorphclock.domain.model.ClockFace
import com.drdisagree.xmorphclock.domain.model.FaceTextEffect
import kotlin.math.roundToInt

object FrameStats {

    private const val NANOS_PER_MS = 1_000_000.0
    private const val BYTES_PER_MB = 1024L * 1024L
    private const val SLOW_DRAW_MS = 16.0
    private const val SLOW_GAP_MS = 100.0
    private const val PAUSE_MS = 1_000.0
    private const val JANK_FACTOR = 1.5
    private const val DEFAULT_HZ = 60f
    private const val REFRESH_CHECK_MS = 1_000L
    private const val LOG_INTERVAL_MS = 5_000L
    private val BUCKETS_MS = doubleArrayOf(2.0, 4.0, 8.0, 16.0)

    private val histogram = IntArray(BUCKETS_MS.size + 1)
    private var draws = 0L
    private var totalNanos = 0L
    private var maxNanos = 0L
    private var frames = 0L
    private var janky = 0L
    private var dropped = 0L
    private var worstGapMs = 0.0
    private var queuedStart = 0L
    private var refreshHz = DEFAULT_HZ
    private var refreshCheckedAt = 0L
    private var loggedAt = 0L

    fun record(view: View, cost: Long, queued: Boolean) {
        val end = System.nanoTime()
        val start = end - cost
        val costMs = cost / NANOS_PER_MS
        draws++
        totalNanos += cost
        if (cost > maxNanos) maxNanos = cost
        histogram[BUCKETS_MS.indexOfFirst { costMs < it }.takeIf { it >= 0 } ?: BUCKETS_MS.size]++
        var gapMs = 0.0
        if (queuedStart != 0L) {
            gapMs = (start - queuedStart) / NANOS_PER_MS
            if (gapMs < PAUSE_MS) countFrame(view, gapMs) else gapMs = 0.0
        }
        queuedStart = if (queued) start else 0L
        if (costMs >= SLOW_DRAW_MS || gapMs >= SLOW_GAP_MS) logSlow(costMs, gapMs)
    }

    private fun countFrame(view: View, gapMs: Double) {
        val periodMs = 1_000.0 / refreshOf(view)
        frames++
        if (gapMs > worstGapMs) worstGapMs = gapMs
        if (gapMs <= periodMs * JANK_FACTOR) return
        janky++
        dropped += (gapMs / periodMs).roundToInt() - 1
    }

    private fun refreshOf(view: View): Float {
        val now = SystemClock.uptimeMillis()
        if (now - refreshCheckedAt >= REFRESH_CHECK_MS) {
            refreshCheckedAt = now
            view.display?.refreshRate?.takeIf { it > 0f }?.let { refreshHz = it }
        }
        return refreshHz
    }

    private fun logSlow(costMs: Double, gapMs: Double) {
        val now = SystemClock.uptimeMillis()
        if (now - loggedAt < LOG_INTERVAL_MS) return
        loggedAt = now
        HookReporter.log("Slow clock frame: draw %.1f ms, frame gap %.1f ms".format(costMs, gapMs))
    }

    fun snapshot(face: ClockFace?): Map<String, String> {
        val runtime = Runtime.getRuntime()
        val used = (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MB
        val effects = face?.layers.orEmpty()
            .filter { it.effect != FaceTextEffect.SOLID }
            .groupingBy { it.effect.name }
            .eachCount()
            .entries.joinToString { "${it.key} x${it.value}" }
            .ifEmpty { "none" }
        val average = if (draws == 0L) 0.0 else totalNanos / draws / NANOS_PER_MS
        val jankShare = if (frames == 0L) 0.0 else janky * 100.0 / frames
        return linkedMapOf(
            "refresh" to "%.0f Hz".format(refreshHz),
            "clockDraws" to "%d, avg %.2f ms, max %.1f ms".format(draws, average, maxNanos / NANOS_PER_MS),
            "drawTimes" to "<2 ms ${histogram[0]}, 2-4 ms ${histogram[1]}, 4-8 ms ${histogram[2]}, 8-16 ms ${histogram[3]}, 16+ ms ${histogram[4]}",
            "animationFrames" to "%d, janky %d (%.1f%%), dropped %d, worst gap %.0f ms".format(frames, janky, jankShare, dropped, worstGapMs),
            "effects" to effects,
            "layers" to (face?.layers?.size ?: 0).toString(),
            "heap" to "$used / ${runtime.maxMemory() / BYTES_PER_MB} MB"
        )
    }
}
