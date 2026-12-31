package com.twstock

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.service

/** 自選股清單，所有專案共用，重開 IDE 後保留。 */
@Service(Service.Level.APP)
@State(name = "TwStockWatchlist", storages = [Storage("twStock.xml")])
class WatchlistService : PersistentStateComponent<WatchlistService.WatchlistState> {
    class WatchlistState {
        var channels: MutableList<String> = mutableListOf(
            "tse_2330.tw", "tse_0050.tw", "tse_2317.tw", "tse_2454.tw", "otc_6488.tw",
        )
    }

    private var state = WatchlistState()

    val channels: MutableList<String> get() = state.channels

    override fun getState(): WatchlistState = state

    override fun loadState(state: WatchlistState) {
        this.state = state
    }

    companion object {
        fun getInstance(): WatchlistService = service()
    }
}
