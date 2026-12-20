package com.sani.docviewer.reader.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sani.docviewer.reader.R
import com.sani.docviewer.reader.ui.theme.AppColors
import com.sani.docviewer.reader.ui.theme.AppSprings
import com.sani.docviewer.reader.ui.theme.LocalAppColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.bouncyClickable(
    haptic: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = AppSprings.press,
        label = "press_scale"
    )
    val haptics = LocalHapticFeedback.current
    return this
        .scale(scale)
        .combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                if (haptic) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            onLongClick = onLongClick?.let { callback ->
                {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    callback()
                }
            }
        )
}

@Composable
fun HairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(0.5.dp)
            .background(colors.hairline)
    )
}

@Composable
fun DocumentSkeleton(modifier: Modifier = Modifier) {
    val colors = LocalAppColors.current
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_progress"
    )
    val brush = Brush.linearGradient(
        colors = listOf(colors.shimmerBase, colors.shimmerHighlight, colors.shimmerBase),
        start = Offset(progress * 900f, 0f),
        end = Offset(progress * 900f + 420f, 220f)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ShimmerLine(brush, widthFraction = 0.55f, height = 22.dp)
        Spacer(Modifier.height(4.dp))
        ShimmerLine(brush, widthFraction = 1f, height = 14.dp)
        ShimmerLine(brush, widthFraction = 0.94f, height = 14.dp)
        ShimmerLine(brush, widthFraction = 0.82f, height = 14.dp)
        Spacer(Modifier.height(8.dp))
        ShimmerLine(brush, widthFraction = 1f, height = 110.dp, radius = 12.dp)
        Spacer(Modifier.height(8.dp))
        ShimmerLine(brush, widthFraction = 0.96f, height = 14.dp)
        ShimmerLine(brush, widthFraction = 0.88f, height = 14.dp)
        ShimmerLine(brush, widthFraction = 0.65f, height = 14.dp)
    }
}

@Composable
private fun ShimmerLine(
    brush: Brush,
    widthFraction: Float,
    height: Dp,
    radius: Dp = 7.dp
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(brush)
    )
}

@Composable
fun SegmentedSheetControl(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    if (labels.size <= 4) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondarySurface.copy(alpha = if (colors.dark) 0.9f else 0.75f))
                .padding(3.dp)
        ) {
            val itemWidth = maxWidth / labels.size.coerceAtLeast(1)
            val indicatorOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
                label = "sheet_indicator"
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(itemWidth)
                    .height(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.surface)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    val selected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .width(itemWidth)
                            .height(32.dp)
                            .bouncyClickable(haptic = false) {
                                if (!selected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.primaryText else colors.secondaryText,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.secondarySurface.copy(alpha = if (colors.dark) 0.9f else 0.75f))
                .horizontalScroll(scrollState)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) colors.surface else Color.Transparent)
                        .bouncyClickable(haptic = false) {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            }
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.primaryText else colors.secondaryText,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

fun fileTypeColor(type: String, colors: AppColors): Color = when (type.lowercase()) {
    "pdf" -> colors.pdf
    "docx", "doc" -> colors.word
    "xlsx", "xls" -> colors.excel
    "csv" -> colors.csv
    else -> colors.txt
}

fun fileTypeIconRes(type: String): Int = when (type.lowercase()) {
    "pdf" -> R.drawable.ic_type_pdf
    "docx", "doc" -> R.drawable.ic_type_word
    "xlsx", "xls" -> R.drawable.ic_type_excel
    "csv" -> R.drawable.ic_type_csv
    else -> R.drawable.ic_type_txt
}
