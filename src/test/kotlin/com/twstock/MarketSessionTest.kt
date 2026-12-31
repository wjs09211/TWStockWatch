package com.twstock

import com.twstock.MarketSession.CLOSED
import com.twstock.MarketSession.NO_QUOTES
import com.twstock.MarketSession.OPEN
import com.twstock.MarketSession.OPENING
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class MarketSessionTest {
    private val today = "20270104"
    private val lastTradingDay = "20261231"

    private fun check(expected: MarketSession, time: String, quoteDate: String?, day: String = "2027-01-04") =
        assertEquals(expected, MarketSession.of(ZonedDateTime.parse("${day}T$time+08:00[Asia/Taipei]"), quoteDate))

    @Test
    fun `trading day from pre-open to close`() {
        check(CLOSED, "08:59:59", lastTradingDay)
        check(OPENING, "09:00:00", lastTradingDay)
        check(OPEN, "09:00:05", today)
        check(OPEN, "13:35:00", today)
        check(CLOSED, "13:35:01", today)
    }

    @Test
    fun `weekday holiday slows down after the opening minutes`() {
        check(OPENING, "09:04:59", lastTradingDay)
        check(NO_QUOTES, "09:05:00", lastTradingDay)
    }

    @Test
    fun `weekend is closed`() = check(CLOSED, "10:00:00", lastTradingDay, day = "2027-01-02")
}
