package com.twstock

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service
import com.intellij.util.messages.Topic

/** 自選股清單，所有專案共用，重開 IDE 後保留。修改後會通知所有開著的台股視窗；請在 EDT 呼叫。 */
@Service(Service.Level.APP)
@State(name = "TwStockWatchlist", storages = [Storage("twStock.xml")])
class WatchlistService : PersistentStateComponent<WatchlistService.WatchlistState> {
    class WatchlistState {
        var channels: MutableList<String> = mutableListOf(
            "tse_2330.tw", "tse_0050.tw", "tse_2317.tw", "tse_2454.tw", "otc_6488.tw",
        )
    }

    private var state = WatchlistState()

    val channels: List<String> get() = state.channels

    fun add(channel: String) {
        if (channel in state.channels) return
        state.channels.add(channel)
        notifyChanged()
    }

    fun remove(channel: String) {
        if (state.channels.remove(channel)) notifyChanged()
    }

    fun move(from: Int, to: Int) {
        if (from == to || from !in channels.indices || to !in channels.indices) return
        state.channels.add(to, state.channels.removeAt(from))
        notifyChanged()
    }

    private fun notifyChanged() =
        ApplicationManager.getApplication().messageBus.syncPublisher(TOPIC).watchlistChanged()

    fun interface Listener {
        fun watchlistChanged()
    }

    override fun getState(): WatchlistState = state

    override fun loadState(state: WatchlistState) {
        this.state = state
    }

    companion object {
        /** 整份清單用一次請求查完；實測單次帶 108 個代號正常。 */
        const val MAX_SIZE = 100

        @Topic.AppLevel
        val TOPIC: Topic<Listener> = Topic(Listener::class.java, Topic.BroadcastDirection.NONE)

        fun getInstance(): WatchlistService = service()
    }
}
