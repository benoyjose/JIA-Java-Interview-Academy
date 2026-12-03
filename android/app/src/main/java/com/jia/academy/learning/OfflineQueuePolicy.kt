package com.jia.academy.learning

data class PendingActivity(val id: String, val createdAtEpochMs: Long, val attempts: Int, val payloadBytes: Int)

object OfflineQueuePolicy {
    fun eligible(items: List<PendingActivity>, nowEpochMs: Long, maxAgeMs: Long, maxPayloadBytes: Int): List<PendingActivity> {
        require(nowEpochMs >= 0 && maxAgeMs >= 0 && maxPayloadBytes > 0)
        return items.asSequence()
            .filter { it.id.isNotBlank() && it.createdAtEpochMs in 0..nowEpochMs &&
                nowEpochMs - it.createdAtEpochMs <= maxAgeMs && it.attempts in 0..8 &&
                it.payloadBytes in 1..maxPayloadBytes }
            .groupBy { it.id }
            .values
            .map { duplicates -> duplicates.maxBy { it.createdAtEpochMs } }
            .sortedWith(compareBy<PendingActivity> { it.createdAtEpochMs }.thenBy { it.id })
    }

    /**
     * Bounded exponential retry delay with stable per-event jitter. Stable jitter
     * prevents synchronized clients from retrying together while keeping a retry
     * schedule deterministic across process restarts.
     */
    fun retryDelayMs(
        item: PendingActivity,
        baseDelayMs: Long = 1_000,
        maxDelayMs: Long = 15 * 60 * 1_000
    ): Long {
        require(item.id.isNotBlank())
        require(item.attempts in 0..8)
        require(baseDelayMs > 0 && maxDelayMs >= baseDelayMs)

        val multiplier = 1L shl item.attempts
        val exponential = if (baseDelayMs > maxDelayMs / multiplier) maxDelayMs
            else (baseDelayMs * multiplier).coerceAtMost(maxDelayMs)
        val jitterWindow = maxOf(1L, exponential / 4)
        val stableJitter = (item.id.hashCode().toLong() and 0x7fffffffL) % jitterWindow
        return (exponential - jitterWindow / 2 + stableJitter).coerceIn(1L, maxDelayMs)
    }
}
