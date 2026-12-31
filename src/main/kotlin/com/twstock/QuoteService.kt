package com.twstock

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.Disposer
import com.intellij.util.concurrency.AppExecutorUtil
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * 整個 IDE 唯一會連線查報價的地方。所有台股視窗共用結果，查詢頻率由 [PollSchedule] 控制。
 * 除了網路請求以外，狀態都只在 EDT 上存取。
 */
@Service(Service.Level.APP)
class QuoteService : Disposable {
    interface View {
        fun isShowing(): Boolean
        fun quotesUpdated()
    }

    private class Lookup(val code: String, val callback: (Result<Quote?>) -> Unit) {
        val channels = listOf("tse_$code.tw", "otc_$code.tw")
    }

    private val schedule = PollSchedule()
    private val clock = marketClock()
    private val views = mutableListOf<View>()
    private val lookups = mutableListOf<Lookup>()
    private val quotes = HashMap<String, Quote>()
    private var loading = false
    private var cursor = 0

    var statusText = "載入中…"
        private set

    private val timer = AppExecutorUtil.getAppScheduledExecutorService()
        .scheduleWithFixedDelay({ onEdt(::tick) }, 1, 1, TimeUnit.SECONDS)

    override fun dispose() {
        timer.cancel(false)
    }

    fun quote(channel: String): Quote? = quotes[channel]

    fun addView(view: View, parent: Disposable) {
        views.add(view)
        Disposer.register(parent) { views.remove(view) }
    }

    /** 使用者按下重新整理。 */
    fun refresh() {
        schedule.requestNow()
        tick()
    }

    /** 視窗剛顯示或清單有新股票時呼叫。 */
    fun refreshIfHealthy() {
        schedule.requestIfHealthy()
        tick()
    }

    /** 依代號查詢，與下一次報價合併成同一個請求；查無此代號時結果為 null。 */
    fun lookup(code: String, callback: (Result<Quote?>) -> Unit) {
        lookups.add(Lookup(code, callback))
        refresh()
    }

    private fun tick() {
        // 沒有任何視窗顯示就不查
        if (loading || (lookups.isEmpty() && views.none { it.isShowing() })) return
        val now = System.nanoTime() / 1_000_000
        if (!schedule.isDue(now, session().fastPolling)) return

        schedule.started(now)
        loading = true
        val pending = lookups.take(MAX_LOOKUPS)
        lookups.subList(0, pending.size).clear()
        val channels = listOf(TwseClient.TAIEX, TwseClient.TPEX) + pending.flatMap { it.channels } + nextBatch()
        AppExecutorUtil.getAppExecutorService().execute {
            val result = runCatching {
                TwseClient.fetch(channels).also { check(it.isNotEmpty()) { "Empty quote response" } }
            }
            onEdt {
                loading = false
                finish(result, pending)
            }
        }
    }

    /** 自選股很多時分批輪流查，每次仍只送一個請求。 */
    private fun nextBatch(): List<String> {
        val all = WatchlistService.getInstance().channels
        if (all.size <= BATCH_SIZE) return all.toList()
        val start = cursor % all.size
        cursor = (start + BATCH_SIZE) % all.size
        return List(BATCH_SIZE) { all[(start + it) % all.size] }
    }

    private fun finish(result: Result<List<Quote>>, pending: List<Lookup>) {
        result.onSuccess { list ->
            schedule.succeeded()
            for (q in list) {
                // 這次沒有成交價就沿用同一天的上一筆，避免畫面閃成空白
                val last = quotes[q.channel]?.takeIf { it.date == q.date }
                quotes[q.channel] = if (q.price == null) q.copy(price = last?.price) else q
            }
            statusText = describeSession()
        }.onFailure { e ->
            val delay = schedule.failed() / 1000
            logger<QuoteService>().info("Failed to load quotes, retrying in ${delay}s", e)
            statusText = "暫時無法取得報價，${if (delay < 60) "$delay 秒" else "${delay / 60} 分鐘"}後重試"
        }
        views.toList().forEach { it.quotesUpdated() }
        for (lookup in pending) {
            lookup.callback(result.map { list -> list.firstOrNull { it.channel in lookup.channels } })
        }
    }

    private fun describeSession(): String {
        val index = quotes[TwseClient.TAIEX]
        val day = index?.date?.takeIf { it.length == 8 }?.let { "${it.substring(4, 6)}/${it.substring(6)} " }.orEmpty()
        return "${session().label} · $day${index?.time.orEmpty()} · 來源：證交所"
    }

    private fun session() = MarketSession.of(ZonedDateTime.now(clock), quotes[TwseClient.TAIEX]?.date)

    private fun onEdt(block: () -> Unit) =
        ApplicationManager.getApplication().invokeLater(block, ModalityState.any())

    companion object {
        // 實測單一請求可帶 100 檔；扣掉兩個指數與查詢代號用的名額
        private const val MAX_LOOKUPS = 4
        private const val BATCH_SIZE = 90

        fun getInstance(): QuoteService = service()

        /** 開發時可用 twstock.now（例如 2027-01-04T08:59:30）把時鐘調到指定的台灣時間。 */
        private fun marketClock(): Clock {
            val clock = Clock.system(ZoneId.of("Asia/Taipei"))
            val start = System.getProperty("twstock.now") ?: return clock
            val target = LocalDateTime.parse(start).atZone(clock.zone).toInstant()
            return Clock.offset(clock, Duration.between(clock.instant(), target))
        }
    }
}
