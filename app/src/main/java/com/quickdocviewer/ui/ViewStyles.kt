package com.quickdocviewer.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.widget.TextView

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.dpF(value: Float): Float = value * resources.displayMetrics.density

fun Context.roundedBackground(
    fill: Int,
    stroke: Int? = null,
    radiusDp: Float = 12f,
    strokeDp: Float = 1f
): GradientDrawable {
    return GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dpF(radiusDp)
        stroke?.let { setStroke(dpF(strokeDp).toInt().coerceAtLeast(1), it) }
    }
}

fun TextView.setReadableText(color: Int, size: Float) {
    setTextColor(color)
    textSize = size
    includeFontPadding = false
}

fun View.applySystemBarInsets(
    applyTop: Boolean = true,
    applyBottom: Boolean = true,
    applySides: Boolean = true
) {
    val startLeft = paddingLeft
    val startTop = paddingTop
    val startRight = paddingRight
    val startBottom = paddingBottom
    setOnApplyWindowInsetsListener { view, insets ->
        val left: Int
        val top: Int
        val right: Int
        val bottom: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            left = bars.left
            top = bars.top
            right = bars.right
            bottom = bars.bottom
        } else {
            @Suppress("DEPRECATION")
            left = insets.systemWindowInsetLeft
            @Suppress("DEPRECATION")
            top = insets.systemWindowInsetTop
            @Suppress("DEPRECATION")
            right = insets.systemWindowInsetRight
            @Suppress("DEPRECATION")
            bottom = insets.systemWindowInsetBottom
        }
        view.setPadding(
            startLeft + if (applySides) left else 0,
            startTop + if (applyTop) top else 0,
            startRight + if (applySides) right else 0,
            startBottom + if (applyBottom) bottom else 0
        )
        insets
    }
    requestApplyInsets()
}

val LIGHT_INK = Color.rgb(38, 56, 74)
val LIGHT_MUTED = Color.rgb(125, 139, 152)
val LIGHT_PAPER = Color.rgb(246, 248, 250)
val LIGHT_CARD = Color.WHITE
val LIGHT_CANVAS = Color.rgb(233, 238, 241)
val LIGHT_INPUT = Color.rgb(241, 244, 246)
val LIGHT_BORDER = 0xFFE5EBEF.toInt()
val LIGHT_ACCENT = Color.rgb(51, 125, 173)
val LIGHT_PILL = 0xFFEAF4FA.toInt()

val DARK_INK = Color.rgb(224, 234, 240)
val DARK_MUTED = Color.rgb(157, 175, 187)
val DARK_PAPER = Color.rgb(24, 37, 49)
val DARK_CARD = Color.rgb(35, 52, 64)
val DARK_CANVAS = Color.rgb(28, 42, 52)
val DARK_INPUT = Color.rgb(46, 65, 79)
val DARK_BORDER = 0x33496070
val DARK_ACCENT = Color.rgb(116, 181, 221)
val DARK_PILL = 0x33337DAD
