package com.twstock

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** 目前的交易狀態。[fastPolling] 為 true 時每 5 秒更新，否則每分鐘。 */
internal enum class MarketSession(val label: String, val fastPolling: Boolean) {
    CLOSED("非交易時段", false),
    OPENING("等待開盤報價", true),
    OPEN("盤中", true),
    NO_QUOTES("今日尚無報價，可能休市", false);

    companion object {
        private val START = LocalTime.of(9, 0)
        private val OPENING_END = LocalTime.of(9, 5)
        private val END = LocalTime.of(13, 35)

        /**
         * 國定假日不會有當天的報價，所以用 [quoteDate]（yyyyMMdd）判斷有沒有開市，不必維護假日表。
         * 剛開盤的幾分鐘先快速查詢，才能盡早拿到第一筆報價。
         */
        fun of(now: ZonedDateTime, quoteDate: String?): MarketSession {
            val time = now.toLocalTime()
            val weekend = now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY
            return when {
                weekend || time < START || time > END -> CLOSED
                quoteDate == now.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE) -> OPEN
                time < OPENING_END || quoteDate.isNullOrEmpty() -> OPENING
                else -> NO_QUOTES
            }
        }
    }
}
