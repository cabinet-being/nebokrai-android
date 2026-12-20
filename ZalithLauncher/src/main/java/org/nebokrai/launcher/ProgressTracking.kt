package org.nebokrai.launcher

/**
 * Moving-average download speed over the last [windowMs]. Feed it the running byte total; ask for the speed with
 * the current time, so the value decays to 0 when nothing arrives any more. Pure: time is passed in.
 */
class SpeedMeter(private val windowMs: Long = 3_000, private val minGapMs: Long = 100) {
    private class Sample(val start: Long, var t: Long, var bytes: Long)

    private val samples = ArrayDeque<Sample>()

    fun reset() = samples.clear()

    fun record(nowMs: Long, totalBytes: Long) {
        val last = samples.lastOrNull()
        if (last != null && nowMs - last.start < minGapMs) {
            last.t = nowMs // keep the sample count bounded on hot paths
            last.bytes = totalBytes
        } else {
            samples.addLast(Sample(nowMs, nowMs, totalBytes))
        }
        prune(nowMs)
    }

    /** Bytes per second, 0 when fewer than two samples are inside the window. */
    fun bytesPerSecond(nowMs: Long): Long {
        prune(nowMs)
        val first = samples.firstOrNull() ?: return 0
        val last = samples.last()
        if (first === last) return 0
        val span = nowMs - first.t
        if (span <= 0) return 0
        return ((last.bytes - first.bytes).coerceAtLeast(0) * 1000 / span)
    }

    private fun prune(nowMs: Long) {
        while (samples.isNotEmpty() && nowMs - samples.first().t > windowMs) samples.removeFirst()
    }
}

/**
 * Detects "nothing changes": [touch] with a signature of the visible progress; the signature changing restarts the
 * timer. [stalledSeconds] is null until [thresholdMs] has passed without a change. Pure: time is passed in.
 */
class StallTimer(private val thresholdMs: Long = 10_000) {
    private var signature: Any? = null
    private var since = 0L

    fun reset(nowMs: Long) {
        signature = null
        since = nowMs
    }

    fun touch(nowMs: Long, sig: Any?) {
        if (sig != signature) {
            signature = sig
            since = nowMs
        }
    }

    fun stalledSeconds(nowMs: Long): Int? {
        val quiet = nowMs - since
        return if (quiet > thresholdMs) (quiet / 1000).toInt() else null
    }
}
