package com.twstock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PollScheduleTest {
    private val schedule = PollSchedule()

    @Test
    fun `first query is immediate`() = assertTrue(schedule.isDue(0, trading = false))

    @Test
    fun `polls every 5s while trading and every 60s otherwise`() {
        schedule.started(0)
        assertFalse(schedule.isDue(4_999, trading = true))
        assertTrue(schedule.isDue(5_000, trading = true))
        assertFalse(schedule.isDue(59_999, trading = false))
        assertTrue(schedule.isDue(60_000, trading = false))
    }

    @Test
    fun `hammering refresh never beats the minimum interval`() {
        var queries = 0
        for (now in 0L until 60_000L step 100) {
            schedule.requestNow()
            if (schedule.isDue(now, trading = true)) {
                schedule.started(now)
                schedule.succeeded()
                queries++
            }
        }
        assertEquals(12, queries)
    }

    @Test
    fun `failures back off up to five minutes and success resets`() {
        val delays = List(7) {
            schedule.started(0)
            schedule.failed()
        }
        assertEquals(listOf(10_000L, 30_000L, 60_000L, 120_000L, 300_000L, 300_000L, 300_000L), delays)
        schedule.requestIfHealthy()
        assertFalse(schedule.isDue(299_999, trading = true))
        assertTrue(schedule.isDue(300_000, trading = true))

        schedule.succeeded()
        assertTrue(schedule.isDue(5_000, trading = true))
    }

    @Test
    fun `manual refresh may retry early but not before the minimum interval`() {
        schedule.started(0)
        schedule.failed()
        schedule.requestNow()
        assertFalse(schedule.isDue(4_999, trading = true))
        assertTrue(schedule.isDue(5_000, trading = true))
    }
}
