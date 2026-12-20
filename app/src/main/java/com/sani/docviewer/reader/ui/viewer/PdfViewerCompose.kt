package com.sani.docviewer.reader.ui.viewer

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sani.docviewer.reader.ui.components.DocumentSkeleton
import com.sani.docviewer.reader.ui.theme.AppSprings
import com.sani.docviewer.reader.ui.theme.LocalAppColors
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
fun PdfViewerCompose(
    uri: Uri,
    topContentPadding: androidx.compose.ui.unit.Dp,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onToggleChrome: () -> Unit,
    onChromeVisibleChange: (Boolean) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var renderer by remember(uri) { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember(uri) { mutableIntStateOf(0) }
    var isLoading by remember(uri) { mutableStateOf(true) }
    val renderMutex = remember(uri) { Mutex() }

    val cacheBytes = remember {
        (Runtime.getRuntime().maxMemory() / 6L)
            .coerceIn(16L * 1024L * 1024L, 64L * 1024L * 1024L)
            .toInt()
    }
    val bitmapCache = remember(uri) {
        object : LruCache<Int, Bitmap>(cacheBytes) {
            override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
        }
    }

    LaunchedEffect(uri) {
        isLoading = true
        val result = withContext(Dispatchers.IO) {
            try {
                val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalArgumentException("This PDF cannot be opened by the selected file provider.")
                val opened = try {
                    PdfRenderer(descriptor)
                } catch (e: Throwable) {
                    runCatching { descriptor.close() }
                    throw e
                }
                Result.success(opened)
            } catch (e: OutOfMemoryError) {
                Result.failure(Exception("This PDF is too large for this device's memory."))
            } catch (e: Exception) {
                Result.failure(Exception("This PDF could not be rendered. It may be password protected or damaged."))
            }
        }
        result.onSuccess { opened ->
            renderer = opened
            pageCount = opened.pageCount.coerceAtMost(500)
            isLoading = false
        }.onFailure { err ->
            isLoading = false
            onError(err.message ?: "Unable to open this PDF.")
        }
    }

    DisposableEffect(uri) {
        onDispose {
            val active = renderer
            renderer = null
            bitmapCache.evictAll()
            if (active != null) {
                scope.launch(Dispatchers.IO) {
                    renderMutex.withLock {
                        runCatching { active.close() }
                    }
                }
            }
        }
    }

    if (isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(top = topContentPadding)
        ) {
            DocumentSkeleton()
        }
        return
    }

    val activeRenderer = renderer ?: return
    val listState = rememberLazyListState()

    val currentPage by remember {
        derivedStateOf {
            (listState.firstVisibleItemIndex + 1).coerceIn(1, max(1, pageCount))
        }
    }

    var showPill by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var lastHapticPage by remember { mutableIntStateOf(1) }

    // Auto-hide page indicator pill after 1.5s & toggle chrome on scroll
    LaunchedEffect(listState.isScrollInProgress, currentPage, isScrubbing) {
        if (listState.isScrollInProgress || isScrubbing) {
            showPill = true
            onChromeVisibleChange(false)
        } else {
            delay(1500)
            showPill = false
        }
    }

    val scaleAnim = remember { Animatable(1f) }
    val offsetXAnim = remember { Animatable(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val viewportHeightPx = with(density) { maxHeight.toPx() }
        val targetBitmapWidth = (viewportWidthPx * 1.15f).toInt().coerceIn(480, 1600)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleChrome() },
                        onDoubleTap = {
                            scope.launch {
                                val next = if (scaleAnim.value > 1.25f) 1f else 2.2f
                                scaleAnim.animateTo(next, AppSprings.float)
                                if (next == 1f) {
                                    offsetXAnim.animateTo(0f, AppSprings.float)
                                }
                            }
                        }
                    )
                }
                .pointerInput(viewportWidthPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2 || scaleAnim.value > 1.02f) {
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (pointerCount >= 2 || (scaleAnim.value > 1.02f && kotlin.math.abs(pan.x) > kotlin.math.abs(pan.y))) {
                                    val newScale = (scaleAnim.value * zoom).coerceIn(1f, 4f)
                                    val maxOffsetX = (viewportWidthPx * (newScale - 1f)) / 2f
                                    val newOffsetX = (offsetXAnim.value + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
                                    scope.launch {
                                        scaleAnim.snapTo(newScale)
                                        offsetXAnim.snapTo(newOffsetX)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Spring snap-back if near 1f
                        if (scaleAnim.value < 1.05f) {
                            scope.launch {
                                scaleAnim.animateTo(1f, AppSprings.float)
                                offsetXAnim.animateTo(0f, AppSprings.float)
                            }
                        }
                    }
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationX = offsetXAnim.value
                    },
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topContentPadding + 12.dp,
                    bottom = bottomContentPadding + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(count = pageCount, key = { it }) { pageIndex ->
                    PdfPageCard(
                        renderer = activeRenderer,
                        renderMutex = renderMutex,
                        cache = bitmapCache,
                        pageIndex = pageIndex,
                        targetWidthPx = targetBitmapWidth
                    )
                }
            }
        }

        // Translucent page indicator pill ("3 / 24") that fades after 1.5s
        AnimatedVisibility(
            visible = pageCount > 0 && showPill,
            enter = fadeIn(AppSprings.float),
            exit = fadeOut(AppSprings.gentleFloat),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentPadding + 22.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xCC1C1C1E))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "$currentPage / $pageCount",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Fast-scroll scrubber along the right edge
        if (pageCount > 1) {
            val trackTopPx = with(density) { (topContentPadding + 20.dp).toPx() }
            val trackBottomPaddingPx = with(density) { (bottomContentPadding + 28.dp).toPx() }
            val thumbHeightDp = 42.dp
            val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
            val usableTrackPx = (viewportHeightPx - trackTopPx - trackBottomPaddingPx - thumbHeightPx).coerceAtLeast(1f)
            val fraction = if (pageCount <= 1) 0f else (currentPage - 1).toFloat() / (pageCount - 1).toFloat()

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxHeight()
                    .width(28.dp)
                    .pointerInput(pageCount, usableTrackPx) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                isScrubbing = true
                                showPill = true
                            },
                            onDragEnd = { isScrubbing = false },
                            onDragCancel = { isScrubbing = false },
                            onVerticalDrag = { change, _ ->
                                change.consume()
                                val y = (change.position.y - trackTopPx - thumbHeightPx / 2f).coerceIn(0f, usableTrackPx)
                                val targetIndex = ((y / usableTrackPx) * (pageCount - 1)).roundToInt().coerceIn(0, pageCount - 1)
                                if (targetIndex + 1 != lastHapticPage) {
                                    lastHapticPage = targetIndex + 1
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                scope.launch {
                                    listState.scrollToItem(targetIndex)
                                }
                            }
                        )
                    }
            ) {
                AnimatedVisibility(
                    visible = showPill || isScrubbing,
                    enter = fadeIn(AppSprings.float),
                    exit = fadeOut(AppSprings.gentleFloat),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 4.dp)
                        .offset {
                            IntOffset(0, (trackTopPx + fraction * usableTrackPx).roundToInt())
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(thumbHeightDp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(colors.accent.copy(alpha = if (isScrubbing) 1f else 0.78f))
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    renderer: PdfRenderer,
    renderMutex: Mutex,
    cache: LruCache<Int, Bitmap>,
    pageIndex: Int,
    targetWidthPx: Int
) {
    val colors = LocalAppColors.current
    var bitmap by remember(pageIndex, renderer) { mutableStateOf(cache.get(pageIndex)) }
    var aspect by remember(pageIndex, renderer) { mutableStateOf(0.707f) }

    LaunchedEffect(pageIndex, renderer, targetWidthPx) {
        if (bitmap != null) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            renderMutex.withLock {
                cache.get(pageIndex)?.let { return@withLock it to (it.width.toFloat() / max(1, it.height)) }
                try {
                    val page = renderer.openPage(pageIndex)
                    try {
                        val ratio = page.width.toFloat() / max(1, page.height)
                        val height = (targetWidthPx / ratio).roundToInt().coerceIn(1, 2400)
                        val bmp = Bitmap.createBitmap(targetWidthPx, height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(pageIndex, bmp)
                        bmp to ratio
                    } finally {
                        page.close()
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
        if (rendered != null) {
            aspect = rendered.second
            bitmap = rendered.first
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect.coerceIn(0.4f, 2.2f))
            .shadow(
                elevation = if (colors.dark) 0.dp else 2.dp,
                shape = RoundedCornerShape(10.dp),
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.08f)
            )
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (colors.dark) Color(0xFF2C2C2E) else Color(0xFFECECF1))
            )
        }
    }
}
