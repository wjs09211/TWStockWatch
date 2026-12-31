package com.twstock

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.util.io.HttpRequests
import java.net.URLEncoder

/** 讀取證交所「基本市況報導」公開報價，同時涵蓋上市與上櫃。會阻塞，請勿在 EDT 呼叫。 */
object TwseClient {
    const val TAIEX = "tse_t00.tw"
    const val TPEX = "otc_o00.tw"

    /** 開發時可用 twstock.apiUrl 指到模擬伺服器，見 dev/simulate_market.py。 */
    private val API_URL: String =
        System.getProperty("twstock.apiUrl") ?: "https://mis.twse.com.tw/stock/api/getStockInfo.jsp"

    /** 一次請求查完所有 [channels]；呼叫端負責控制頻率與數量，見 [QuoteService]。 */
    fun fetch(channels: List<String>): List<Quote> {
        val exCh = URLEncoder.encode(channels.distinct().joinToString("|"), Charsets.UTF_8)
        val url = "$API_URL?json=1&delay=0&ex_ch=$exCh"
        return parse(HttpRequests.request(url).connectTimeout(10_000).readTimeout(10_000).readString())
    }

    internal fun parse(json: String): List<Quote> {
        val items = JsonParser.parseString(json).asJsonObject.getAsJsonArray("msgArray") ?: return emptyList()
        return items.map { it.asJsonObject }.mapNotNull(::toQuote)
    }

    private fun toQuote(o: JsonObject): Quote? {
        val code = o.text("c") ?: return null
        val name = o.text("n") ?: return null
        val exchange = o.text("ex") ?: return null
        val lastTrade = o.get("trade")?.takeIf { it.isJsonObject }?.asJsonObject
        return Quote(
            channel = "${exchange}_$code.tw",
            code = code,
            name = name,
            // 盤中兩次撮合之間 z 會是 "-"，改取最近一筆成交；不用 pz，那是試撮價
            price = o.number("z") ?: lastTrade?.number("z"),
            previousClose = o.number("y"),
            open = o.number("o"),
            high = o.number("h"),
            low = o.number("l"),
            limitUp = o.number("u"),
            limitDown = o.number("w"),
            volume = o.text("v")?.toLongOrNull(),
            bids = levels(o.text("b"), o.text("g")),
            asks = levels(o.text("a"), o.text("f")),
            date = o.text("d").orEmpty(),
            time = o.text("t").orEmpty(),
        )
    }

    private fun levels(prices: String?, volumes: String?): List<Level> {
        if (prices == null || volumes == null) return emptyList()
        return prices.split('_').zip(volumes.split('_')).mapNotNull { (p, v) ->
            val price = p.toDoubleOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            Level(price, v.toLongOrNull() ?: return@mapNotNull null)
        }
    }

    private fun JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() && it != "-" }

    private fun JsonObject.number(key: String): Double? = text(key)?.toDoubleOrNull()?.takeIf { it > 0 }
}
