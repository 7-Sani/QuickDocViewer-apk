package com.quickdocviewer.ui

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.TextView

data class ThemePalette(
    val dark: Boolean,
    val paper: Int,
    val card: Int,
    val canvas: Int,
    val input: Int,
    val border: Int,
    val ink: Int,
    val muted: Int,
    val accent: Int,
    val accentLight: Int,
    val pill: Int,
    val ripple: Int,
    val chipBg: Int,
    val chipBorder: Int,
    val chipText: Int,
    val fabBg: Int,
    val fabText: Int
)

val LIGHT_PALETTE = ThemePalette(
    dark = false,
    paper = 0xFFF4F7FB.toInt(),
    card = Color.WHITE,
    canvas = 0xFFE9EEF4.toInt(),
    input = Color.WHITE,
    border = 0xFFE2E8F0.toInt(),
    ink = 0xFF0F172A.toInt(),
    muted = 0xFF64748B.toInt(),
    accent = 0xFF1E4FD8.toInt(),
    accentLight = 0xFF3B82F6.toInt(),
    pill = 0xFFE8F0FE.toInt(),
    ripple = 0x1A1E4FD8,
    chipBg = 0xFFE6F6EF.toInt(),
    chipBorder = 0xFFBDE6D4.toInt(),
    chipText = 0xFF0F766E.toInt(),
    fabBg = 0xFF1E4FD8.toInt(),
    fabText = Color.WHITE
)

val DARK_PALETTE = ThemePalette(
    dark = true,
    paper = 0xFF0B1220.toInt(),
    card = 0xFF131E31.toInt(),
    canvas = 0xFF0F172A.toInt(),
    input = 0xFF162338.toInt(),
    border = 0xFF23324B.toInt(),
    ink = 0xFFE8EEF7.toInt(),
    muted = 0xFF94A3B8.toInt(),
    accent = 0xFF60A5FA.toInt(),
    accentLight = 0xFF3B82F6.toInt(),
    pill = 0x333B82F6,
    ripple = 0x2960A5FA,
    chipBg = 0xFF112A2E.toInt(),
    chipBorder = 0xFF1D4A4E.toInt(),
    chipText = 0xFF5EEAD4.toInt(),
    fabBg = 0xFF2563EB.toInt(),
    fabText = Color.WHITE
)

fun paletteFor(darkMode: Boolean): ThemePalette = if (darkMode) DARK_PALETTE else LIGHT_PALETTE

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

fun Context.rippleBackground(
    fill: Int,
    rippleColor: Int,
    stroke: Int? = null,
    radiusDp: Float = 14f,
    strokeDp: Float = 1f
): Drawable {
    val content = roundedBackground(fill, stroke, radiusDp, strokeDp)
    val mask = roundedBackground(Color.WHITE, null, radiusDp, 0f)
    return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
}

fun Context.borderlessRipple(rippleColor: Int, radiusDp: Float = 20f): Drawable {
    val mask = roundedBackground(Color.WHITE, null, radiusDp, 0f)
    return RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask)
}

fun Context.gradientHeaderBackground(
    startColor: Int = 0xFF1E4FD8.toInt(),
    endColor: Int = 0xFF3B82F6.toInt(),
    bottomRadiusDp: Float = 28f
): GradientDrawable {
    val r = dpF(bottomRadiusDp)
    return GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(startColor, endColor)
    ).apply {
        cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
    }
}

fun TextView.setReadableText(color: Int, size: Float) {
    setTextColor(color)
    textSize = size
    includeFontPadding = false
}

fun Activity.setSystemBarAppearance(lightStatusBar: Boolean, lightNavigationBar: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        window.setDecorFitsSystemWindows(false)
        window.insetsController?.let { controller ->
            val statusMask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            val navMask = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            controller.setSystemBarsAppearance(if (lightStatusBar) statusMask else 0, statusMask)
            controller.setSystemBarsAppearance(if (lightNavigationBar) navMask else 0, navMask)
        }
    } else {
        @Suppress("DEPRECATION")
        var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        @Suppress("DEPRECATION")
        if (lightStatusBar) {
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && lightNavigationBar) {
            @Suppress("DEPRECATION")
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = flags
    }
    if (Build.VERSION.SDK_INT < 35) {
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
    }
}

fun View.applySystemBarMargins(
    applyTop: Boolean = false,
    applyBottom: Boolean = true,
    applySides: Boolean = true
) {
    val initialParams = layoutParams as? ViewGroup.MarginLayoutParams ?: return
    val baseLeft = initialParams.leftMargin
    val baseTop = initialParams.topMargin
    val baseRight = initialParams.rightMargin
    val baseBottom = initialParams.bottomMargin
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
        val params = view.layoutParams as? ViewGroup.MarginLayoutParams
        if (params != null) {
            params.setMargins(
                baseLeft + if (applySides) left else 0,
                baseTop + if (applyTop) top else 0,
                baseRight + if (applySides) right else 0,
                baseBottom + if (applyBottom) bottom else 0
            )
            view.layoutParams = params
        }
        insets
    }
    requestApplyInsets()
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

val LIGHT_INK = LIGHT_PALETTE.ink
val LIGHT_MUTED = LIGHT_PALETTE.muted
val LIGHT_PAPER = LIGHT_PALETTE.paper
val LIGHT_CARD = LIGHT_PALETTE.card
val LIGHT_CANVAS = LIGHT_PALETTE.canvas
val LIGHT_INPUT = 0xFFF1F5F9.toInt()
val LIGHT_BORDER = LIGHT_PALETTE.border
val LIGHT_ACCENT = LIGHT_PALETTE.accent
val LIGHT_PILL = LIGHT_PALETTE.pill

val DARK_INK = DARK_PALETTE.ink
val DARK_MUTED = DARK_PALETTE.muted
val DARK_PAPER = DARK_PALETTE.paper
val DARK_CARD = DARK_PALETTE.card
val DARK_CANVAS = DARK_PALETTE.canvas
val DARK_INPUT = DARK_PALETTE.input
val DARK_BORDER = DARK_PALETTE.border
val DARK_ACCENT = DARK_PALETTE.accent
val DARK_PILL = DARK_PALETTE.pill
