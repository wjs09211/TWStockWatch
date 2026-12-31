package com.twstock

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.intellij.util.io.HttpRequests
import java.net.URLEncoder

/** 讀取證交所「基本市況報導」公開報價，同時涵蓋上市與上櫃。會阻塞，請勿在 EDT 呼叫。 */
object TwseClient {
    const val TAIEX = "tse_t00.tw"
    const val TPEX = "otc_o00.tw"

    fun fetch(channels: List<String>): List<Quote> {
        // 分批查詢，避免網址過長
        return channels.distinct().chunked(50).flatMap { batch ->
            val exCh = URLEncoder.encode(batch.joinToString("|"), Charsets.UTF_8)
            val url = "https://mis.twse.com.tw/stock/api/getStockInfo.jsp?json=1&delay=0&ex_ch=$exCh"
            parse(HttpRequests.request(url).connectTimeout(10_000).readTimeout(10_000).readString())
        }
    }

    /** 依代號查詢；不知道是上市或上櫃，所以兩邊都問。查無此代號時回傳 null。 */
    fun lookup(code: String): Quote? = fetch(listOf("tse_$code.tw", "otc_$code.tw")).firstOrNull()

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
            // 盤中兩次撮合之間 z 會是 "-"，改取最近一筆成交
            price = o.number("z") ?: lastTrade?.number("z") ?: o.number("pz"),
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
