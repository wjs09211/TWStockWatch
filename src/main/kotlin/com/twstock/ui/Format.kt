package com.twstock.ui

import com.intellij.ui.JBColor
import com.intellij.util.ui.UIUtil
import java.awt.Color
import java.util.Locale
import kotlin.math.abs

/** 台股慣例：紅漲綠跌。 */
internal val UP: Color = JBColor(0xD6303A, 0xF2616A)
internal val DOWN: Color = JBColor(0x16805A, 0x45B787)
internal const val NONE = "—"

internal fun trendColor(change: Double?): Color = when {
    change == null || change == 0.0 -> UIUtil.getLabelForeground()
    change > 0 -> UP
    else -> DOWN
}

internal fun price(value: Double?): String = value?.let { String.format(Locale.US, "%,.2f", it) } ?: NONE

internal fun volume(value: Long?): String = value?.let { String.format(Locale.US, "%,d", it) } ?: NONE

internal fun change(value: Double?): String = value?.let {
    val arrow = if (it > 0) "▲ " else if (it < 0) "▼ " else ""
    arrow + String.format(Locale.US, "%,.2f", abs(it))
} ?: NONE

internal fun percent(value: Double?): String = value?.let { String.format(Locale.US, "%+.2f%%", it) } ?: NONE
