package com.twstock

/** 五檔中的一檔：價格與張數。 */
data class Level(val price: Double, val volume: Long)

/** 單一股票或指數的即時報價。[channel] 例如 `tse_2330.tw`（上市）、`otc_6488.tw`（上櫃）。 */
data class Quote(
    val channel: String,
    val code: String,
    val name: String,
    val price: Double?,
    val previousClose: Double?,
    val open: Double?,
    val high: Double?,
    val low: Double?,
    val limitUp: Double?,
    val limitDown: Double?,
    val volume: Long?,
    val bids: List<Level>,
    val asks: List<Level>,
    /** 報價所屬交易日，格式 yyyyMMdd。 */
    val date: String,
    val time: String,
) {
    val change: Double? get() = if (price != null && previousClose != null) price - previousClose else null
    val changePercent: Double?
        get() = change?.let { c -> previousClose?.takeIf { it != 0.0 }?.let { c / it * 100 } }
    val market: String get() = if (channel.startsWith("otc_")) "上櫃" else "上市"
}
