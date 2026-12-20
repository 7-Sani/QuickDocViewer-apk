package com.sani.docviewer.reader.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class AppColors(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val secondarySurface: Color,
    val searchField: Color,
    val translucentBar: Color,
    val hairline: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val pdf: Color,
    val word: Color,
    val excel: Color,
    val csv: Color,
    val txt: Color,
    val destructive: Color,
    val star: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color
)

val LightAppColors = AppColors(
    dark = false,
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    secondarySurface = Color(0xFFE5E5EA),
    searchField = Color(0xFFE5E5EA),
    translucentBar = Color(0xD9F2F2F7),
    hairline = Color(0x18000000),
    primaryText = Color(0xFF000000),
    secondaryText = Color(0xFF6C6C70),
    accent = Color(0xFF0A84FF),
    pdf = Color(0xFFFF3B30),
    word = Color(0xFF0A84FF),
    excel = Color(0xFF30D158),
    csv = Color(0xFF64D2FF),
    txt = Color(0xFF8E8E93),
    destructive = Color(0xFFFF3B30),
    star = Color(0xFFFF9F0A),
    shimmerBase = Color(0xFFE5E5EA),
    shimmerHighlight = Color(0xFFF7F7FA)
)

val DarkAppColors = AppColors(
    dark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    secondarySurface = Color(0xFF2C2C2E),
    searchField = Color(0xFF1C1C1E),
    translucentBar = Color(0xCC0D0D0F),
    hairline = Color(0x22FFFFFF),
    primaryText = Color(0xFFFFFFFF),
    secondaryText = Color(0xFF98989F),
    accent = Color(0xFF0A84FF),
    pdf = Color(0xFFFF3B30),
    word = Color(0xFF0A84FF),
    excel = Color(0xFF30D158),
    csv = Color(0xFF64D2FF),
    txt = Color(0xFF8E8E93),
    destructive = Color(0xFFFF453A),
    star = Color(0xFFFFD60A),
    shimmerBase = Color(0xFF1C1C1E),
    shimmerHighlight = Color(0xFF2C2C2E)
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

object AppSprings {
    val float: SpringSpec<Float> = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
    val offset: SpringSpec<IntOffset> = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium)
    val press: SpringSpec<Float> = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val gentleFloat: SpringSpec<Float> = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
}

object AppType {
    val LargeTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    )
    val Headline = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    )
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val BodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    )
    val Caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    )
    val Micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.3.sp
    )
}

private val AppTypography = Typography(
    displaySmall = AppType.LargeTitle,
    titleMedium = AppType.Headline,
    bodyMedium = AppType.Body,
    bodySmall = AppType.Caption,
    labelMedium = AppType.BodyMedium
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun QuickDocTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val appColors = if (darkTheme) DarkAppColors else LightAppColors
    val m3Colors = if (darkTheme) {
        darkColorScheme(
            primary = appColors.accent,
            onPrimary = Color.White,
            background = appColors.background,
            onBackground = appColors.primaryText,
            surface = appColors.surface,
            onSurface = appColors.primaryText,
            surfaceVariant = appColors.secondarySurface,
            onSurfaceVariant = appColors.secondaryText,
            error = appColors.destructive
        )
    } else {
        lightColorScheme(
            primary = appColors.accent,
            onPrimary = Color.White,
            background = appColors.background,
            onBackground = appColors.primaryText,
            surface = appColors.surface,
            onSurface = appColors.primaryText,
            surfaceVariant = appColors.secondarySurface,
            onSurfaceVariant = appColors.secondaryText,
            error = appColors.destructive
        )
    }

    CompositionLocalProvider(LocalAppColors provides appColors) {
        MaterialTheme(
            colorScheme = m3Colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
