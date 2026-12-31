package com.twstock.ui

import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.GraphicsUtil
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.twstock.Level
import com.twstock.Quote
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import javax.swing.JComponent
import javax.swing.JPanel

/** 選取股票的明細：大字報價、開高低收、最佳五檔。 */
internal class QuoteDetailPanel : JPanel(BorderLayout(0, JBUI.scale(10))) {
    private val title = JBLabel().apply { font = JBFont.label().asBold() }
    private val market = JBLabel().apply { foreground = UIUtil.getContextHelpForeground() }
    private val bigPrice = JBLabel().apply { font = JBFont.label().biggerOn(11f).asBold() }
    private val delta = JBLabel()

    private val stats = listOf("開盤", "昨收", "最高", "最低", "漲停", "跌停").associateWith { JBLabel(NONE) }
    private val book = OrderBook()

    init {
        border = JBUI.Borders.empty(10, 12)
        isOpaque = false

        val names = row(title, market)
        val prices = row(bigPrice, delta)
        val head = JPanel(BorderLayout()).apply {
            isOpaque = false
            add(names, BorderLayout.NORTH)
            add(prices, BorderLayout.CENTER)
        }
        val grid = JPanel(GridLayout(3, 2, JBUI.scale(20), JBUI.scale(4))).apply {
            isOpaque = false
            for ((name, value) in stats) {
                add(JPanel(BorderLayout()).apply {
                    isOpaque = false
                    add(JBLabel(name).apply { foreground = UIUtil.getContextHelpForeground() }, BorderLayout.WEST)
                    add(value, BorderLayout.EAST)
                })
            }
        }
        add(head, BorderLayout.NORTH)
        add(grid, BorderLayout.CENTER)
        add(book, BorderLayout.SOUTH)
    }

    /** 寬度交給捲動區決定，窄視窗時才會跟著縮，不會被切掉。 */
    override fun getPreferredSize() = Dimension(0, super.getPreferredSize().height)

    fun show(q: Quote?) {
        title.text = q?.name ?: "選一檔股票看明細"
        market.text = q?.let { "${it.code} · ${it.market}" }.orEmpty()
        bigPrice.text = if (q == null) " " else price(q.price)
        bigPrice.foreground = trendColor(q?.change)
        delta.text = q?.let { "${change(it.change)}  (${percent(it.changePercent)})" }.orEmpty()
        delta.foreground = trendColor(q?.change)

        setStat("開盤", q, q?.open)
        setStat("最高", q, q?.high)
        setStat("最低", q, q?.low)
        setStat("昨收", q, q?.previousClose)
        setStat("漲停", q, q?.limitUp)
        setStat("跌停", q, q?.limitDown)
        book.show(q)
    }

    private fun setStat(name: String, q: Quote?, value: Double?) {
        val label = stats.getValue(name)
        label.text = price(value)
        val previous = q?.previousClose
        label.foreground = trendColor(if (value != null && previous != null) value - previous else null)
    }

    private fun row(left: JComponent, right: JComponent) = JPanel(BorderLayout(JBUI.scale(8), 0)).apply {
        isOpaque = false
        add(left, BorderLayout.WEST)
        add(right, BorderLayout.CENTER)
    }
}

/** 左買右賣，長條代表掛單張數。 */
private class OrderBook : JComponent() {
    private var quote: Quote? = null

    init {
        font = JBFont.label()
    }

    fun show(q: Quote?) {
        quote = q
        repaint()
    }

    private val rowHeight get() = getFontMetrics(font).height + JBUI.scale(6)

    override fun getPreferredSize() = Dimension(JBUI.scale(240), rowHeight * 6)
    override fun getMinimumSize() = Dimension(0, preferredSize.height)

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        try {
            GraphicsUtil.setupAAPainting(g2)
            g2.font = font
            val gap = JBUI.scale(6)
            val half = (width - gap) / 2
            val bids = quote?.bids.orEmpty()
            val asks = quote?.asks.orEmpty()
            val max = (bids + asks).maxOfOrNull { it.volume }?.coerceAtLeast(1) ?: 1

            g2.color = UIUtil.getContextHelpForeground()
            text(g2, "買量", 0, half, 0, false)
            text(g2, "委買價", 0, half, 0, true)
            text(g2, "委賣價", half + gap, half, 0, false)
            text(g2, "賣量", half + gap, half, 0, true)

            for (i in 0 until 5) {
                bids.getOrNull(i)?.let { side(g2, it, 0, half, i + 1, max, BID_BAR, true) }
                asks.getOrNull(i)?.let { side(g2, it, half + gap, half, i + 1, max, ASK_BAR, false) }
            }
        } finally {
            g2.dispose()
        }
    }

    private fun side(g: Graphics2D, level: Level, x: Int, w: Int, row: Int, max: Long, bar: Color, bid: Boolean) {
        val barWidth = (w * level.volume / max).toInt()
        g.color = bar
        g.fillRect(if (bid) x + w - barWidth else x, row * rowHeight + 1, barWidth, rowHeight - 2)
        g.color = UIUtil.getLabelForeground()
        text(g, volume(level.volume), x, w, row, !bid)
        val previous = quote?.previousClose
        g.color = trendColor(previous?.let { level.price - it })
        text(g, price(level.price), x, w, row, bid)
    }

    private fun text(g: Graphics2D, s: String, x: Int, w: Int, row: Int, alignRight: Boolean) {
        val fm = g.fontMetrics
        val pad = JBUI.scale(4)
        val tx = if (alignRight) x + w - pad - fm.stringWidth(s) else x + pad
        g.drawString(s, tx, row * rowHeight + (rowHeight - fm.height) / 2 + fm.ascent)
    }

    private companion object {
        val BID_BAR: Color = JBColor(Color(0xD6, 0x30, 0x3A, 38), Color(0xF2, 0x61, 0x6A, 55))
        val ASK_BAR: Color = JBColor(Color(0x16, 0x80, 0x5A, 38), Color(0x45, 0xB7, 0x87, 55))
    }
}
