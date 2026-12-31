package com.twstock

/**
 * 決定下一次什麼時候可以查報價，避免 IP 被證交所封鎖。時間單位都是毫秒。
 *
 * 任何情況下兩次請求至少間隔 [MIN_INTERVAL]；連續失敗時依 [BACKOFF] 逐步拉長。
 */
internal class PollSchedule {
    private var lastStart: Long? = null
    private var failures = 0
    private var requested = false

    /** 使用者主動要求更新：盡快查，但仍遵守最短間隔。 */
    fun requestNow() {
        requested = true
    }

    /** 程式自動要求更新：失敗等待期間不插隊。 */
    fun requestIfHealthy() {
        if (failures == 0) requested = true
    }

    fun started(now: Long) {
        lastStart = now
        requested = false
    }

    fun succeeded() {
        failures = 0
    }

    /** 回傳多久後會自動重試。 */
    fun failed(): Long {
        failures++
        return retryDelay()
    }

    fun isDue(now: Long, trading: Boolean): Boolean {
        val last = lastStart ?: return true
        val interval = when {
            requested -> MIN_INTERVAL
            failures > 0 -> retryDelay()
            trading -> MIN_INTERVAL
            else -> IDLE_INTERVAL
        }
        return now - last >= interval
    }

    private fun retryDelay() = BACKOFF[(failures - 1).coerceIn(BACKOFF.indices)]

    companion object {
        const val MIN_INTERVAL = 5_000L
        const val IDLE_INTERVAL = 60_000L
        val BACKOFF = longArrayOf(10_000, 30_000, 60_000, 120_000, 300_000)
    }
}
