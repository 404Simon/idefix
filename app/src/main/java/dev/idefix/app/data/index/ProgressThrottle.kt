package dev.idefix.app.data.index

internal class ProgressThrottle(
    private val intervalMs: Long = 100,
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private var lastEmitAt: Long? = null

    fun shouldEmit(): Boolean {
        val now = nowMs()
        val last = lastEmitAt
        if (last != null && now - last < intervalMs) return false
        lastEmitAt = now
        return true
    }
}
