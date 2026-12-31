package com.twstock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TwseClientTest {
    @Test
    fun `parses a quote, skips empty entries and falls back to the last trade`() {
        val json = """{"rtcode":"0000","msgArray":[{"c":"","z":"-"},
            {"c":"6488","n":"環球晶","ex":"otc","z":"-","trade":{"z":"604.0000"},"y":"571.0000","v":"20584",
             "b":"603.0000_0.0000_","g":"19_25_","d":"20261231","t":"13:30:00"}]}"""
        val quote = TwseClient.parse(json).single()
        assertEquals("otc_6488.tw", quote.channel)
        assertEquals(604.0, quote.price!!, 0.0)
        assertEquals(5.78, quote.changePercent!!, 0.01)
        assertEquals(listOf(Level(603.0, 19)), quote.bids)
        assertTrue(quote.asks.isEmpty())
    }
}
