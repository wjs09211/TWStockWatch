package com.twstock.ui

import com.intellij.icons.AllIcons
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextField
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.JBFont
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import com.twstock.Quote
import com.twstock.QuoteService
import com.twstock.TwseClient
import com.twstock.WatchlistService
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import java.awt.GridLayout
import java.awt.event.HierarchyEvent
import javax.swing.Icon
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants
import javax.swing.table.AbstractTableModel
import javax.swing.table.TableCellRenderer

/** 台股工具視窗主畫面：指數、自選股表格、個股明細。 */
class StockPanel : JPanel(BorderLayout()), QuoteService.View, Disposable {
    private val service = WatchlistService.getInstance()
    private val quotes = QuoteService.getInstance()
    private val watchlist get() = service.channels
    private var selectedChannel: String? = null

    private val taiex = IndexCard("加權指數")
    private val tpex = IndexCard("櫃買指數")
    private val input = JBTextField().apply {
        emptyText.text = "代號，如 2330"
        toolTipText = "輸入股票代號，按 Enter 加入自選股"
    }
    private val status = JBLabel("載入中…").apply {
        font = JBFont.small()
        foreground = UIUtil.getContextHelpForeground()
        border = JBUI.Borders.empty(4, 12)
    }
    private val model = QuoteTableModel()
    private val table = JBTable(model)
    private val detail = QuoteDetailPanel()

    init {
        setUpTable()

        val top = JPanel(BorderLayout()).apply {
            add(JPanel(GridLayout(1, 2, JBUI.scale(8), 0)).apply {
                border = JBUI.Borders.empty(8, 12)
                add(taiex)
                add(tpex)
            }, BorderLayout.NORTH)
            add(JPanel(BorderLayout(JBUI.scale(4), 0)).apply {
                border = JBUI.Borders.empty(0, 10, 6, 6)
                add(input, BorderLayout.CENTER)
                add(createToolbar(), BorderLayout.EAST)
            }, BorderLayout.CENTER)
        }
        val body = JPanel(BorderLayout())
        // 視窗變矮時優先保留自選股，明細只用剩下的高度，放不下就捲動，太矮則隱藏
        val detailScroll = object : JBScrollPane(detail, VERTICAL_SCROLLBAR_AS_NEEDED, HORIZONTAL_SCROLLBAR_NEVER) {
            override fun getPreferredSize(): Dimension {
                val tableHeight = table.tableHeader.preferredSize.height + table.rowHeight * MIN_ROWS
                val left = body.height - tableHeight
                val height = if (left < JBUI.scale(60)) 0 else minOf(left, super.getPreferredSize().height)
                return Dimension(0, height)
            }
        }
        detailScroll.border = JBUI.Borders.customLineTop(JBColor.border())
        body.add(JBScrollPane(table).apply { border = JBUI.Borders.customLineTop(JBColor.border()) }, BorderLayout.CENTER)
        body.add(detailScroll, BorderLayout.SOUTH)
        add(top, BorderLayout.NORTH)
        add(body, BorderLayout.CENTER)
        add(status, BorderLayout.SOUTH)

        input.addActionListener { addStock() }
        addHierarchyListener {
            if (it.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && isShowing) quotes.refreshIfHealthy()
        }
        if (watchlist.isNotEmpty()) table.setRowSelectionInterval(0, 0)
        quotesUpdated()
        quotes.addView(this, this)

        ApplicationManager.getApplication().messageBus.connect(this)
            .subscribe(WatchlistService.TOPIC, WatchlistService.Listener { onWatchlistChanged() })
    }

    override fun dispose() = Unit

    private fun setUpTable() {
        table.apply {
            setShowGrid(false)
            rowHeight = JBUI.scale(42)
            selectionModel.selectionMode = ListSelectionModel.SINGLE_SELECTION
            tableHeader.reorderingAllowed = false
            emptyText.text = "還沒有自選股，在上方輸入代號加入"
            selectionModel.addListSelectionListener {
                selectedChannel = watchlist.getOrNull(selectedRow)
                showSelected()
            }
        }
        val headerRenderer = table.tableHeader.defaultRenderer
        table.tableHeader.defaultRenderer = TableCellRenderer { t, value, selected, focus, row, column ->
            headerRenderer.getTableCellRendererComponent(t, value, selected, focus, row, column).also {
                (it as? JLabel)?.horizontalAlignment = if (column == 0) SwingConstants.LEFT else SwingConstants.RIGHT
            }
        }
        table.setDefaultRenderer(Any::class.java, TwoLineRenderer())
        intArrayOf(88, 66, 66, 60).forEachIndexed { i, w ->
            table.columnModel.getColumn(i).preferredWidth = JBUI.scale(w)
        }
    }

    private fun createToolbar() = ActionManager.getInstance().createActionToolbar(
        "TwStock",
        DefaultActionGroup(
            action("重新整理", AllIcons.Actions.Refresh, { true }) { quotes.refresh() },
            action("移除選取的股票", AllIcons.General.Remove, { table.selectedRow >= 0 }) { removeSelected() },
            action("上移", AllIcons.Actions.MoveUp, { table.selectedRow > 0 }) { move(-1) },
            action("下移", AllIcons.Actions.MoveDown, { table.selectedRow in 0 until watchlist.size - 1 }) { move(1) },
        ),
        true,
    ).apply { targetComponent = this@StockPanel }.component

    private fun action(text: String, icon: Icon, enabled: () -> Boolean, run: () -> Unit) =
        object : DumbAwareAction(text, null, icon) {
            override fun getActionUpdateThread() = ActionUpdateThread.EDT
            override fun update(e: AnActionEvent) {
                e.presentation.isEnabled = enabled()
            }

            override fun actionPerformed(e: AnActionEvent) = run()
        }

    override fun quotesUpdated() {
        taiex.show(quotes.quote(TwseClient.TAIEX))
        tpex.show(quotes.quote(TwseClient.TPEX))
        if (watchlist.isNotEmpty()) model.fireTableRowsUpdated(0, watchlist.size - 1)
        showSelected()
        status.text = quotes.statusText
    }

    private fun addStock() {
        val code = input.text.trim().uppercase()
        if (!code.matches(Regex("[0-9A-Z]{4,6}"))) {
            status.text = "請輸入 4 到 6 碼的股票代號，例如 2330"
            return
        }
        input.isEnabled = false
        status.text = "查詢 $code…"
        quotes.lookup(code) { result ->
            input.isEnabled = true
            input.requestFocusInWindow()
            result.onSuccess { if (it == null) status.text = "找不到代號 $code" else insert(it) }
                .onFailure { status.text = "查詢 $code 失敗，請再按一次 Enter" }
        }
    }

    private fun insert(q: Quote) {
        if (q.channel !in watchlist && watchlist.size >= WatchlistService.MAX_SIZE) {
            status.text = "自選股最多 ${WatchlistService.MAX_SIZE} 檔，請先移除其他股票"
            return
        }
        input.text = ""
        status.text = if (q.channel in watchlist) "${q.name} 已在清單中" else "已加入 ${q.name}"
        service.add(q.channel)
        val row = watchlist.indexOf(q.channel)
        table.setRowSelectionInterval(row, row)
        table.scrollRectToVisible(table.getCellRect(row, 0, true))
    }

    private fun removeSelected() {
        selectedChannel?.let(service::remove)
    }

    private fun move(offset: Int) = service.move(table.selectedRow, table.selectedRow + offset)

    /** 清單可能是別的專案視窗改的：重畫表格，並盡量維持原本選取的股票。 */
    private fun onWatchlistChanged() {
        val channel = selectedChannel
        val oldRow = table.selectedRow
        model.fireTableDataChanged()
        if (watchlist.isNotEmpty()) {
            val row = watchlist.indexOf(channel).takeIf { it >= 0 } ?: oldRow.coerceIn(0, watchlist.size - 1)
            table.setRowSelectionInterval(row, row)
        }
        showSelected()
        if (isShowing && watchlist.any { quotes.quote(it) == null }) quotes.refreshIfHealthy()
    }

    private fun showSelected() = detail.show(watchlist.getOrNull(table.selectedRow)?.let(quotes::quote))

    private inner class QuoteTableModel : AbstractTableModel() {
        private val names = arrayOf("股票", "成交", "漲跌", "張數")
        override fun getRowCount() = watchlist.size
        override fun getColumnCount() = names.size
        override fun getColumnName(column: Int) = names[column]
        override fun getValueAt(row: Int, column: Int): Any {
            val q = quotes.quote(watchlist[row])
            return when (column) {
                0 -> q?.name.orEmpty()
                1 -> price(q?.price)
                2 -> percent(q?.changePercent)
                else -> volume(q?.volume)
            }
        }
    }

    /** 股票欄顯示名稱與代號、漲跌欄顯示幅度與點數，窄視窗也放得下。 */
    private inner class TwoLineRenderer : JPanel(BorderLayout()), TableCellRenderer {
        private val main = JBLabel()
        private val sub = JBLabel().apply { font = JBFont.small() }
        private val lines = JPanel(GridLayout(0, 1)).apply { isOpaque = false }

        init {
            add(lines, BorderLayout.CENTER)
        }

        override fun getTableCellRendererComponent(
            table: JTable, value: Any?, selected: Boolean, hasFocus: Boolean, row: Int, column: Int,
        ): Component {
            val channel = watchlist[row]
            val q = quotes.quote(channel)
            val trend = trendColor(q?.change)
            val code = channel.substringAfter('_').removeSuffix(".tw")

            main.text = value.toString().ifEmpty { code }
            main.foreground = if (column == 1 || column == 2) trend else table.foreground
            sub.text = when (column) {
                0 -> code
                2 -> change(q?.change)
                else -> ""
            }
            sub.foreground = if (column == 2) trend else UIUtil.getContextHelpForeground()

            val alignment = if (column == 0) SwingConstants.LEFT else SwingConstants.RIGHT
            main.horizontalAlignment = alignment
            sub.horizontalAlignment = alignment
            lines.removeAll()
            lines.add(main)
            if (sub.text.isNotEmpty()) lines.add(sub)

            border = if (column == 0) JBUI.Borders.empty(3, 12, 3, 0) else JBUI.Borders.empty(3, 0, 3, 8)
            background = if (selected) table.selectionBackground else table.background
            toolTipText = q?.let { "${it.name} ${it.code} · ${it.market}" }
            return this
        }
    }
}

/** 視窗變矮時，自選股至少保留的列數。 */
private const val MIN_ROWS = 5

private class IndexCard(name: String) : JPanel(BorderLayout()) {
    private val value = JBLabel(NONE).apply { font = JBFont.label().biggerOn(3f).asBold() }
    private val delta = JBLabel(" ").apply { font = JBFont.small() }

    init {
        add(JBLabel(name).apply {
            font = JBFont.small()
            foreground = UIUtil.getContextHelpForeground()
        }, BorderLayout.NORTH)
        add(value, BorderLayout.CENTER)
        add(delta, BorderLayout.SOUTH)
    }

    fun show(q: Quote?) {
        value.text = price(q?.price)
        value.foreground = trendColor(q?.change)
        delta.text = "${change(q?.change)}  ${percent(q?.changePercent)}"
        delta.foreground = trendColor(q?.change)
    }
}
