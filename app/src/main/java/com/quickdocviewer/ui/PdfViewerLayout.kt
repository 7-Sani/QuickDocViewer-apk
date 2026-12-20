package com.quickdocviewer.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.max

class PdfViewerLayout(
    private val context: Context,
    private val darkMode: Boolean = false
) : ScrollView(context) {
    private val canvasColor = if (darkMode) DARK_CANVAS else LIGHT_CANVAS
    private val noteColor = if (darkMode) DARK_MUTED else LIGHT_MUTED
    private val zoomWrapper = FrameLayout(context).apply {
        setBackgroundColor(canvasColor)
    }
    private val pages = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(24))
        setBackgroundColor(canvasColor)
    }
    private val heightSpacer = View(context)
    private val pageViews = mutableListOf<ImageView>()
    private val inFlightPages = ConcurrentHashMap.newKeySet<Int>()
    private val cacheBytes = (Runtime.getRuntime().maxMemory() / 6L)
        .coerceIn(MIN_CACHE_BYTES, MAX_CACHE_BYTES)
        .toInt()
    private val bitmapCache = object : LruCache<Int, Bitmap>(cacheBytes) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scheduleVisibleRender = Runnable { updateVisiblePages() }

    @Volatile private var closed = false
    private var renderer: PdfRenderer? = null
    private var currentScale = 1f
    private var panX = 0f
    private var lastTouchX = 0f
    private var isPanning = false
    private var multiTouchActive = false

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            applyScale((currentScale * detector.scaleFactor).coerceIn(MIN_SCALE, MAX_SCALE), detector.focusY)
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            val targetScale = if (currentScale > 1.25f) 1f else 2f
            applyScale(targetScale, e.y)
            return true
        }
    })

    init {
        setBackgroundColor(canvasColor)
        isFillViewport = true
        zoomWrapper.addView(heightSpacer, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0))
        zoomWrapper.addView(pages, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(zoomWrapper, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        pages.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            pages.pivotX = pages.width / 2f
            pages.pivotY = 0f
            clampPan()
            syncSpacerHeight()
        }
    }

    fun load(uri: Uri, onError: (String) -> Unit) {
        tryExecute {
            try {
                val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalArgumentException("This PDF cannot be opened by the selected file provider.")
                val activeRenderer = try {
                    PdfRenderer(descriptor)
                } catch (error: Throwable) {
                    runCatching { descriptor.close() }
                    throw error
                }
                synchronized(this) {
                    if (closed) {
                        runCatching { activeRenderer.close() }
                        return@tryExecute
                    }
                    renderer = activeRenderer
                }
                mainHandler.post {
                    if (!closed) loadPages(activeRenderer)
                }
            } catch (_: OutOfMemoryError) {
                mainHandler.post {
                    if (!closed) onError("This PDF is too large for this device’s memory.")
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (!closed) onError("This PDF could not be rendered. It may be password protected or damaged.")
                }
            }
        }
    }

    private fun loadPages(activeRenderer: PdfRenderer) {
        val totalPages = activeRenderer.pageCount
        val pageCount = totalPages.coerceAtMost(MAX_PDF_PAGES)
        val estimatedWidth = max(1, resources.displayMetrics.widthPixels - context.dp(32))
        val estimatedHeight = (estimatedWidth * A4_ASPECT_RATIO).toInt().coerceIn(context.dp(240), MAX_PAGE_HEIGHT)
        pageViews.clear()
        pages.removeAllViews()

        repeat(pageCount) {
            val pageView = ImageView(context).apply {
                setBackgroundColor(Color.WHITE)
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
                setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            }
            pageViews += pageView
            pages.addView(
                pageView,
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, estimatedHeight).apply {
                    bottomMargin = context.dp(16)
                }
            )
        }

        if (totalPages > MAX_PDF_PAGES) {
            val note = TextView(context).apply {
                text = "Showing the first $MAX_PDF_PAGES of $totalPages pages."
                gravity = Gravity.CENTER
                setReadableText(noteColor, 12f)
                setPadding(0, context.dp(8), 0, context.dp(16))
            }
            pages.addView(note, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        post { if (!closed) updateVisiblePages() }
    }

    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) {
        super.onScrollChanged(l, t, oldl, oldt)
        mainHandler.removeCallbacks(scheduleVisibleRender)
        mainHandler.postDelayed(scheduleVisibleRender, SCROLL_DEBOUNCE_MS)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { if (!closed) updateVisiblePages() }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.pointerCount > 1) return true
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                isPanning = currentScale > 1f
                multiTouchActive = false
                super.onTouchEvent(event)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouchActive = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (multiTouchActive || scaleDetector.isInProgress || event.pointerCount > 1) {
                    lastTouchX = event.x
                    return true
                }
                if (currentScale > 1f && isPanning) {
                    val dx = event.x - lastTouchX
                    panX += dx
                    clampPan()
                }
                lastTouchX = event.x
                super.onTouchEvent(event)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remainingIndex = if (event.actionIndex == 0) 1 else 0
                if (remainingIndex < event.pointerCount) {
                    lastTouchX = event.getX(remainingIndex)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasMultiTouch = multiTouchActive
                multiTouchActive = false
                isPanning = false
                if (!wasMultiTouch) {
                    super.onTouchEvent(event)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun applyScale(nextScale: Float, focusY: Float) {
        val oldScale = currentScale
        if (nextScale == oldScale) return
        val contentFocusY = (scrollY + focusY) / oldScale
        currentScale = nextScale
        pages.pivotX = pages.width / 2f
        pages.pivotY = 0f
        pages.scaleX = currentScale
        pages.scaleY = currentScale
        if (currentScale <= 1f) {
            panX = 0f
        }
        clampPan()
        syncSpacerHeight()
        val targetScrollY = (contentFocusY * currentScale - focusY).toInt().coerceAtLeast(0)
        post {
            if (!closed) {
                val maxScroll = max(0, zoomWrapper.height - height)
                scrollTo(0, targetScrollY.coerceAtMost(maxScroll))
                updateVisiblePages()
            }
        }
    }

    private fun clampPan() {
        val maxPan = (pages.width * (currentScale - 1f)) / 2f
        panX = panX.coerceIn(-maxPan, maxPan)
        pages.translationX = panX
    }

    private fun syncSpacerHeight() {
        val targetHeight = (pages.height * currentScale).toInt()
        val params = heightSpacer.layoutParams
        if (kotlin.math.abs(params.height - targetHeight) > 1) {
            params.height = targetHeight
            heightSpacer.post { if (!closed) heightSpacer.requestLayout() }
        }
    }

    private fun updateVisiblePages() {
        if (closed || pageViews.isEmpty()) return
        val activeRenderer = renderer ?: return
        val scale = currentScale.coerceAtLeast(1f)
        val viewTop = (scrollY / scale).toInt()
        val viewBottom = ((scrollY + height) / scale).toInt()

        var firstVisible = -1
        var lastVisible = -1
        for (index in pageViews.indices) {
            val view = pageViews[index]
            val pageTop = view.top
            val pageBottom = view.bottom
            if (pageBottom >= viewTop && pageTop <= viewBottom) {
                if (firstVisible < 0) firstVisible = index
                lastVisible = index
            }
        }
        if (firstVisible < 0) {
            firstVisible = 0
            lastVisible = 0
        }

        val renderStart = (firstVisible - RENDER_BUFFER_PAGES).coerceAtLeast(0)
        val renderEnd = (lastVisible + RENDER_BUFFER_PAGES).coerceAtMost(pageViews.lastIndex)
        val keepStart = (firstVisible - KEEP_ATTACHED_BUFFER_PAGES).coerceAtLeast(0)
        val keepEnd = (lastVisible + KEEP_ATTACHED_BUFFER_PAGES).coerceAtMost(pageViews.lastIndex)

        for (index in pageViews.indices) {
            val view = pageViews[index]
            if (index < keepStart || index > keepEnd) {
                if (view.drawable != null) {
                    view.setImageDrawable(null)
                }
                continue
            }
            if (index in renderStart..renderEnd) {
                val cached = bitmapCache.get(index)
                if (cached != null) {
                    if (view.drawable == null) {
                        view.setImageBitmap(cached)
                    }
                    continue
                }
                if (inFlightPages.add(index)) {
                    renderPage(activeRenderer, index, view)
                }
            }
        }
    }

    private fun renderPage(activeRenderer: PdfRenderer, index: Int, pageView: ImageView) {
        tryExecute {
            var bitmap: Bitmap? = null
            var failed = false
            try {
                synchronized(activeRenderer) {
                    if (closed || renderer !== activeRenderer) return@tryExecute
                    val page = activeRenderer.openPage(index)
                    try {
                        val width = minOf(MAX_PAGE_WIDTH, max(1, resources.displayMetrics.widthPixels - context.dp(32)))
                        val height = ((width.toLong() * page.height) / max(1, page.width))
                            .coerceIn(1L, MAX_PAGE_HEIGHT.toLong())
                            .toInt()
                        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    } finally {
                        page.close()
                    }
                }
            } catch (_: OutOfMemoryError) {
                bitmap = null
                failed = true
                bitmapCache.trimToSize(cacheBytes / 2)
            } catch (_: Exception) {
                bitmap = null
                failed = true
            } finally {
                inFlightPages.remove(index)
            }

            mainHandler.post {
                if (closed) return@post
                val rendered = bitmap
                if (rendered == null) {
                    if (failed) {
                        pageView.contentDescription = "Unable to render page ${index + 1}"
                    }
                    return@post
                }
                bitmapCache.put(index, rendered)
                pageView.setImageBitmap(rendered)
                val params = pageView.layoutParams as LinearLayout.LayoutParams
                if (params.height != rendered.height) {
                    params.height = rendered.height
                    pageView.requestLayout()
                    syncSpacerHeight()
                }
            }
        }
    }

    private fun tryExecute(task: () -> Unit) {
        if (closed || executor.isShutdown) return
        try {
            executor.execute(task)
        } catch (_: RejectedExecutionException) {
            // Ignored while tearing down.
        }
    }

    fun close() {
        val activeRenderer = synchronized(this) {
            if (closed) return
            closed = true
            val current = renderer
            renderer = null
            current
        }
        mainHandler.removeCallbacksAndMessages(null)
        inFlightPages.clear()
        executor.shutdownNow()
        pageViews.forEach { it.setImageDrawable(null) }
        pageViews.clear()
        bitmapCache.evictAll()
        if (activeRenderer != null) {
            Thread({
                synchronized(activeRenderer) {
                    runCatching { activeRenderer.close() }
                }
            }, "PdfRendererCloser").apply {
                isDaemon = true
                start()
            }
        }
    }

    private companion object {
        const val MAX_PDF_PAGES = 500
        const val MAX_PAGE_WIDTH = 1600
        const val MAX_PAGE_HEIGHT = 2400
        const val MIN_CACHE_BYTES = 16L * 1024 * 1024
        const val MAX_CACHE_BYTES = 64L * 1024 * 1024
        const val A4_ASPECT_RATIO = 1.414f
        const val RENDER_BUFFER_PAGES = 2
        const val KEEP_ATTACHED_BUFFER_PAGES = 4
        const val SCROLL_DEBOUNCE_MS = 40L
        const val MIN_SCALE = 1f
        const val MAX_SCALE = 4f
    }
}
