package com.quickdocviewer

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.quickdocviewer.data.ThemePrefs
import com.quickdocviewer.parser.DocumentParserException
import com.quickdocviewer.parser.DocumentType
import com.quickdocviewer.parser.ParsedDocument
import com.quickdocviewer.parser.ParserFactory
import com.quickdocviewer.ui.DARK_ACCENT
import com.quickdocviewer.ui.DARK_BORDER
import com.quickdocviewer.ui.DARK_CANVAS
import com.quickdocviewer.ui.DARK_CARD
import com.quickdocviewer.ui.DARK_INK
import com.quickdocviewer.ui.DARK_INPUT
import com.quickdocviewer.ui.DARK_MUTED
import com.quickdocviewer.ui.DARK_PAPER
import com.quickdocviewer.ui.DARK_PILL
import com.quickdocviewer.ui.LIGHT_ACCENT
import com.quickdocviewer.ui.LIGHT_BORDER
import com.quickdocviewer.ui.LIGHT_CANVAS
import com.quickdocviewer.ui.LIGHT_CARD
import com.quickdocviewer.ui.LIGHT_INK
import com.quickdocviewer.ui.LIGHT_INPUT
import com.quickdocviewer.ui.LIGHT_MUTED
import com.quickdocviewer.ui.LIGHT_PAPER
import com.quickdocviewer.ui.LIGHT_PILL
import com.quickdocviewer.ui.PdfViewerLayout
import com.quickdocviewer.ui.applySystemBarInsets
import com.quickdocviewer.ui.dp
import com.quickdocviewer.ui.roundedBackground
import com.quickdocviewer.ui.setReadableText
import com.quickdocviewer.ui.setSystemBarAppearance
import com.quickdocviewer.util.Html
import java.util.concurrent.Executors

class ViewerActivity : Activity() {
    private lateinit var uri: Uri
    private lateinit var title: String
    private lateinit var type: DocumentType
    private lateinit var contentContainer: LinearLayout
    private lateinit var searchRow: LinearLayout
    private lateinit var searchField: EditText
    private lateinit var matchCountView: TextView
    private var darkMode = false

    private val backgroundColor: Int get() = if (darkMode) DARK_PAPER else LIGHT_PAPER
    private val cardColor: Int get() = if (darkMode) DARK_CARD else LIGHT_CARD
    private val canvasColor: Int get() = if (darkMode) DARK_CANVAS else LIGHT_CANVAS
    private val inputColor: Int get() = if (darkMode) DARK_INPUT else LIGHT_INPUT
    private val borderColor: Int get() = if (darkMode) DARK_BORDER else LIGHT_BORDER
    private val inkColor: Int get() = if (darkMode) DARK_INK else LIGHT_INK
    private val mutedColor: Int get() = if (darkMode) DARK_MUTED else LIGHT_MUTED
    private val accentColor: Int get() = if (darkMode) DARK_ACCENT else LIGHT_ACCENT
    private val pillColor: Int get() = if (darkMode) DARK_PILL else LIGHT_PILL

    private var currentWebView: WebView? = null
    private var currentScrollView: ScrollView? = null
    private var currentTextView: TextView? = null
    private var currentPlainText: String = ""
    private var pdfViewer: PdfViewerLayout? = null
    private var lastSearchQuery: String = ""
    private var textMatchOffsets: List<Int> = emptyList()
    private var textMatchIndex: Int = -1

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var destroyed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        uri = intent.data ?: run { finish(); return }
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Document"
        type = intent.getStringExtra(EXTRA_TYPE)
            ?.let { runCatching { DocumentType.valueOf(it) }.getOrNull() }
            ?: DocumentType.UNKNOWN
        darkMode = ThemePrefs.isDarkMode(this)
        setSystemBarAppearance(lightStatusBar = !darkMode, lightNavigationBar = !darkMode)
        setContentView(buildViewer())
        loadDocument()
    }

    override fun onDestroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        pdfViewer?.close()
        pdfViewer = null
        executor.shutdownNow()
        currentWebView?.let { webView ->
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        currentWebView = null
        currentScrollView = null
        currentTextView = null
        super.onDestroy()
    }

    private fun buildViewer(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(12), dp(8))
            setBackgroundColor(cardColor)
            applySystemBarInsets(applyTop = true, applyBottom = false, applySides = true)
        }
        val back = Button(this).apply {
            text = "‹"
            textSize = 27f
            isAllCaps = false
            contentDescription = "Back"
            setTextColor(mutedColor)
            background = null
            setOnClickListener { finish() }
        }
        toolbar.addView(back, LinearLayout.LayoutParams(dp(45), dp(46)))
        val titleView = TextView(this).apply {
            text = title
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setReadableText(inkColor, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(4), 0, dp(8), 0)
        }
        toolbar.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        val share = Button(this).apply {
            text = "Share"
            isAllCaps = false
            textSize = 12f
            setTextColor(accentColor)
            background = roundedBackground(pillColor, null, 9f)
            stateListAnimator = null
            setOnClickListener { shareFile() }
        }
        toolbar.addView(share, LinearLayout.LayoutParams(dp(70), dp(38)))
        root.addView(toolbar)

        root.addView(
            View(this).apply { setBackgroundColor(borderColor) },
            LinearLayout.LayoutParams(-1, 1)
        )

        searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(6), dp(8))
            setBackgroundColor(cardColor)
            visibility = if (type == DocumentType.PDF) View.GONE else View.VISIBLE
            applySystemBarInsets(applyTop = false, applyBottom = false, applySides = true)
        }
        searchField = EditText(this).apply {
            hint = "Search in document"
            setHintTextColor(mutedColor)
            setTextColor(inkColor)
            textSize = 13f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(12), 0, dp(8), 0)
            background = roundedBackground(inputColor, null, 9f)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    findText(forward = true)
                    true
                } else {
                    false
                }
            }
        }
        searchRow.addView(searchField, LinearLayout.LayoutParams(0, dp(40), 1f))
        matchCountView = TextView(this).apply {
            text = ""
            gravity = Gravity.CENTER
            setReadableText(mutedColor, 11f)
            setPadding(dp(8), 0, dp(2), 0)
        }
        searchRow.addView(matchCountView, LinearLayout.LayoutParams(-2, dp(40)))
        val prevButton = Button(this).apply {
            text = "‹"
            textSize = 18f
            isAllCaps = false
            contentDescription = "Previous match"
            setTextColor(accentColor)
            background = null
            setPadding(0, 0, 0, 0)
            setOnClickListener { findText(forward = false) }
        }
        searchRow.addView(prevButton, LinearLayout.LayoutParams(dp(32), dp(40)))
        val nextButton = Button(this).apply {
            text = "›"
            textSize = 18f
            isAllCaps = false
            contentDescription = "Next match"
            setTextColor(accentColor)
            background = null
            setPadding(0, 0, 0, 0)
            setOnClickListener { findText(forward = true) }
        }
        searchRow.addView(nextButton, LinearLayout.LayoutParams(dp(32), dp(40)))
        val find = Button(this).apply {
            text = "Find"
            isAllCaps = false
            textSize = 12f
            setTextColor(accentColor)
            background = null
            setPadding(dp(2), 0, dp(2), 0)
            setOnClickListener { findText(forward = true) }
        }
        searchRow.addView(find, LinearLayout.LayoutParams(dp(46), dp(40)))
        root.addView(searchRow)

        contentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(canvasColor)
            applySystemBarInsets(applyTop = false, applyBottom = true, applySides = true)
        }
        root.addView(contentContainer, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    private fun loadDocument() {
        if (type == DocumentType.UNKNOWN) {
            showError("This file type is not supported.")
            return
        }
        if (type == DocumentType.PDF) {
            val viewer = PdfViewerLayout(this, darkMode = darkMode)
            pdfViewer = viewer
            contentContainer.addView(viewer, LinearLayout.LayoutParams(-1, -1))
            viewer.load(uri) { message -> showError(message) }
            return
        }
        showLoading()
        executor.execute {
            try {
                val parsed = ParserFactory.parse(contentResolver, uri, title, type)
                mainHandler.post { if (!destroyed) showDocument(parsed) }
            } catch (_: OutOfMemoryError) {
                mainHandler.post { if (!destroyed) showError("This file is too large for this device’s memory.") }
            } catch (error: Exception) {
                val message = if (error is DocumentParserException) error.message.orEmpty() else "This file could not be opened safely."
                mainHandler.post { if (!destroyed) showError(message.ifBlank { "This file could not be opened safely." }) }
            }
        }
    }

    private fun showLoading() {
        contentContainer.removeAllViews()
        val loading = TextView(this).apply {
            text = "Preparing a private preview…"
            gravity = Gravity.CENTER
            setReadableText(mutedColor, 14f)
        }
        contentContainer.addView(loading, LinearLayout.LayoutParams(-1, -1))
    }

    private fun showDocument(document: ParsedDocument) {
        currentWebView?.let {
            it.stopLoading()
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        currentWebView = null
        currentScrollView = null
        currentTextView = null
        currentPlainText = ""
        lastSearchQuery = ""
        textMatchOffsets = emptyList()
        textMatchIndex = -1
        matchCountView.text = ""
        contentContainer.removeAllViews()

        if (document.sections.isNotEmpty()) {
            val tabScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                setBackgroundColor(cardColor)
            }
            val tabs = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setBackgroundColor(cardColor)
            }
            tabScroll.addView(tabs, ViewGroup.LayoutParams(-2, -2))

            val webView = makeWebView()
            currentWebView = webView
            val tabButtons = mutableListOf<Button>()

            fun selectTab(selectedIndex: Int) {
                tabButtons.forEachIndexed { index, button ->
                    val active = index == selectedIndex
                    button.setTextColor(if (active) accentColor else mutedColor)
                    button.background = if (active) roundedBackground(pillColor, null, 8f) else null
                }
                val sectionHtml = Html.applyTheme(document.sections[selectedIndex].html, darkMode)
                lastSearchQuery = ""
                matchCountView.text = ""
                webView.clearMatches()
                webView.scrollTo(0, 0)
                webView.loadDataWithBaseURL(null, sectionHtml, "text/html", "UTF-8", null)
            }

            document.sections.forEachIndexed { index, section ->
                val tab = Button(this).apply {
                    text = section.name
                    isAllCaps = false
                    textSize = 12f
                    minWidth = 0
                    minimumWidth = 0
                    setPadding(dp(14), 0, dp(14), 0)
                    stateListAnimator = null
                    setOnClickListener { selectTab(index) }
                }
                tabButtons += tab
                tabs.addView(
                    tab,
                    LinearLayout.LayoutParams(-2, dp(36)).apply {
                        if (index < document.sections.lastIndex) marginEnd = dp(6)
                    }
                )
            }

            contentContainer.addView(tabScroll, LinearLayout.LayoutParams(-1, -2))
            contentContainer.addView(
                View(this).apply { setBackgroundColor(borderColor) },
                LinearLayout.LayoutParams(-1, 1)
            )
            contentContainer.addView(webView, LinearLayout.LayoutParams(-1, 0, 1f))
            selectTab(0)
            return
        }

        if (document.html != null) {
            val webView = makeWebView()
            currentWebView = webView
            contentContainer.addView(webView, LinearLayout.LayoutParams(-1, -1))
            webView.loadDataWithBaseURL(null, Html.applyTheme(document.html, darkMode), "text/html", "UTF-8", null)
            return
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(if (darkMode) DARK_CARD else LIGHT_CARD)
        }
        currentPlainText = document.text
        val textView = TextView(this).apply {
            text = currentPlainText
            textSize = 14f
            setTextColor(inkColor)
            setPadding(dp(22), dp(22), dp(22), dp(40))
            setTextIsSelectable(true)
            typeface = android.graphics.Typeface.MONOSPACE
        }
        currentScrollView = scroll
        currentTextView = textView
        scroll.addView(textView)
        contentContainer.addView(scroll, LinearLayout.LayoutParams(-1, -1))
    }

    private fun makeWebView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        setBackgroundColor(canvasColor)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
                val pendingQuery = searchField.text.toString().trim()
                if (pendingQuery.isNotEmpty() && view === currentWebView) {
                    lastSearchQuery = pendingQuery
                    view?.findAllAsync(pendingQuery)
                }
            }
        }
        setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
            if (!isDoneCounting || destroyed) return@setFindListener
            matchCountView.text = if (numberOfMatches == 0) {
                "0"
            } else {
                "${activeMatchOrdinal + 1}/$numberOfMatches"
            }
        }
    }

    private fun findText(forward: Boolean) {
        val query = searchField.text.toString().trim()
        if (query.isEmpty()) {
            lastSearchQuery = ""
            matchCountView.text = ""
            currentWebView?.clearMatches()
            currentTextView?.text = currentPlainText
            textMatchOffsets = emptyList()
            textMatchIndex = -1
            return
        }
        currentWebView?.let { webView ->
            if (query != lastSearchQuery) {
                lastSearchQuery = query
                webView.findAllAsync(query)
            } else {
                webView.findNext(forward)
            }
            return
        }
        val textView = currentTextView ?: return
        if (query != lastSearchQuery) {
            lastSearchQuery = query
            textMatchOffsets = findAllOccurrences(currentPlainText, query)
            textMatchIndex = if (textMatchOffsets.isEmpty()) -1 else 0
        } else if (textMatchOffsets.isNotEmpty()) {
            textMatchIndex = if (forward) {
                (textMatchIndex + 1) % textMatchOffsets.size
            } else {
                (textMatchIndex - 1 + textMatchOffsets.size) % textMatchOffsets.size
            }
        }
        if (textMatchOffsets.isEmpty()) {
            textView.text = currentPlainText
            matchCountView.text = "0"
            Toast.makeText(this, "No matches found", Toast.LENGTH_SHORT).show()
            return
        }
        matchCountView.text = "${textMatchIndex + 1}/${textMatchOffsets.size}"
        val spannable = SpannableString(currentPlainText)
        val matchHighlight = if (darkMode) 0x555E9EC7 else 0x55FFE082
        val activeHighlight = if (darkMode) 0xBB3A8EC2.toInt() else 0xFFFFCA28.toInt()
        textMatchOffsets.forEachIndexed { index, offset ->
            val color = if (index == textMatchIndex) activeHighlight else matchHighlight
            spannable.setSpan(
                BackgroundColorSpan(color),
                offset,
                offset + query.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        textView.text = spannable
        val activeOffset = textMatchOffsets[textMatchIndex]
        textView.post {
            val layout = textView.layout ?: return@post
            val line = layout.getLineForOffset(activeOffset)
            val targetY = (layout.getLineTop(line) - dp(24)).coerceAtLeast(0)
            currentScrollView?.smoothScrollTo(0, targetY)
        }
    }

    private fun findAllOccurrences(source: String, query: String): List<Int> {
        val offsets = mutableListOf<Int>()
        var fromIndex = 0
        while (fromIndex <= source.length - query.length) {
            val found = source.indexOf(query, fromIndex, ignoreCase = true)
            if (found < 0) break
            offsets += found
            fromIndex = found + query.length.coerceAtLeast(1)
            if (offsets.size >= MAX_TEXT_SEARCH_MATCHES) break
        }
        return offsets
    }

    private fun showError(message: String) {
        searchRow.visibility = View.GONE
        contentContainer.removeAllViews()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
        }
        val titleView = TextView(this).apply {
            text = "Couldn’t open this file"
            gravity = Gravity.CENTER
            setReadableText(inkColor, 18f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val detail = TextView(this).apply {
            text = message
            gravity = Gravity.CENTER
            setReadableText(mutedColor, 13f)
            setPadding(0, dp(10), 0, dp(18))
        }
        val openWith = Button(this).apply {
            text = "Open with another app"
            isAllCaps = false
            setTextColor(0xFFFFFFFF.toInt())
            background = roundedBackground(accentColor, null, 10f)
            stateListAnimator = null
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener { openWithAnotherApp() }
        }
        box.addView(titleView)
        box.addView(detail)
        box.addView(openWith, LinearLayout.LayoutParams(-2, dp(46)))
        contentContainer.addView(box, LinearLayout.LayoutParams(-1, -1))
    }

    private fun openWithAnotherApp() {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            Toast.makeText(
                this,
                "Direct file:// links cannot be handed off on this Android version. Open the file via the picker.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, safeMimeType() ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            Toast.makeText(this, "No compatible app was found.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFile() {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            Toast.makeText(
                this,
                "Direct file:// links cannot be shared on this Android version. Open the file via the picker.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = safeMimeType() ?: "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, "Share document"))
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to share this file.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun safeMimeType(): String? {
        return try {
            contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_TYPE = "type"
        private const val MAX_TEXT_SEARCH_MATCHES = 500
    }
}
