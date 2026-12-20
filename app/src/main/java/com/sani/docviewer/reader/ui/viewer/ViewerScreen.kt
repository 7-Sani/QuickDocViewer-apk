package com.sani.docviewer.reader.ui.viewer

import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.sani.docviewer.reader.R
import com.sani.docviewer.reader.parser.DocumentParserException
import com.sani.docviewer.reader.parser.DocumentType
import com.sani.docviewer.reader.parser.ParsedDocument
import com.sani.docviewer.reader.parser.ParserFactory
import com.sani.docviewer.reader.ui.components.DocumentSkeleton
import com.sani.docviewer.reader.ui.components.HairlineDivider
import com.sani.docviewer.reader.ui.components.SegmentedSheetControl
import com.sani.docviewer.reader.ui.components.bouncyClickable
import com.sani.docviewer.reader.ui.theme.AppSprings
import com.sani.docviewer.reader.ui.theme.AppType
import com.sani.docviewer.reader.ui.theme.LocalAppColors
import com.sani.docviewer.reader.util.Html
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ViewerScreen(
    uri: Uri,
    title: String,
    type: DocumentType,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenWithAnotherApp: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var parsedDoc by remember(uri, type) { mutableStateOf<ParsedDocument?>(null) }
    var isLoading by remember(uri, type) { mutableStateOf(type != DocumentType.PDF && type != DocumentType.UNKNOWN) }
    var errorMessage by remember(uri, type) {
        mutableStateOf(if (type == DocumentType.UNKNOWN) "This file type is not supported." else null)
    }

    var chromeVisible by remember { mutableStateOf(true) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }
    var lastWebQuery by remember { mutableStateOf("") }
    var webMatchText by remember { mutableStateOf("") }
    var selectedSheetIndex by rememberSaveable(uri) { mutableIntStateOf(0) }
    var moreMenuExpanded by remember { mutableStateOf(false) }

    // Text search state
    var txtMatchIndex by remember { mutableIntStateOf(0) }
    val txtLines = remember(parsedDoc) {
        val doc = parsedDoc
        if (doc != null && doc.html == null && doc.sections.isEmpty()) {
            doc.text.split('\n')
        } else {
            emptyList()
        }
    }
    val txtMatchLineIndices = remember(txtLines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty() || txtLines.isEmpty()) {
            emptyList()
        } else {
            txtLines.mapIndexedNotNull { index, line ->
                if (line.contains(q, ignoreCase = true)) index else null
            }.take(500)
        }
    }
    val txtListState = rememberLazyListState()

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarHeight = 52.dp + (if (searchOpen && type != DocumentType.PDF && errorMessage == null) 48.dp else 0.dp)
    val hasSheetTabs = (parsedDoc?.sections?.size ?: 0) > 1

    LaunchedEffect(uri, type) {
        if (type == DocumentType.PDF || type == DocumentType.UNKNOWN) return@LaunchedEffect
        isLoading = true
        errorMessage = null
        val result = withContext(Dispatchers.IO) {
            try {
                Result.success(ParserFactory.parse(context.contentResolver, uri, title, type))
            } catch (_: OutOfMemoryError) {
                Result.failure(Exception("This file is too large for this device's memory."))
            } catch (e: DocumentParserException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(Exception("This file could not be opened safely."))
            }
        }
        result.onSuccess { doc ->
            parsedDoc = doc
            selectedSheetIndex = 0
            isLoading = false
        }.onFailure { err ->
            errorMessage = err.message ?: "This file could not be opened safely."
            isLoading = false
        }
    }

    LaunchedEffect(txtMatchLineIndices, txtMatchIndex) {
        if (txtMatchLineIndices.isNotEmpty()) {
            val safeIdx = txtMatchIndex.coerceIn(0, txtMatchLineIndices.lastIndex)
            txtListState.animateScrollToItem(txtMatchLineIndices[safeIdx])
        }
    }

    fun triggerSearch(forward: Boolean) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            lastWebQuery = ""
            webMatchText = ""
            activeWebView?.clearMatches()
            return
        }
        val webView = activeWebView
        if (webView != null) {
            if (q != lastWebQuery) {
                lastWebQuery = q
                webView.findAllAsync(q)
            } else {
                webView.findNext(forward)
            }
            return
        }
        if (txtMatchLineIndices.isNotEmpty()) {
            txtMatchIndex = if (forward) {
                (txtMatchIndex + 1) % txtMatchLineIndices.size
            } else {
                (txtMatchIndex - 1 + txtMatchLineIndices.size) % txtMatchLineIndices.size
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        val currentError = errorMessage
        val doc = parsedDoc

        when {
            currentError != null -> {
                ErrorStateView(
                    message = currentError,
                    onOpenWithAnotherApp = onOpenWithAnotherApp,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusTop + 52.dp, bottom = navBottom)
                )
            }

            type == DocumentType.PDF -> {
                PdfViewerCompose(
                    uri = uri,
                    topContentPadding = statusTop + 52.dp,
                    bottomContentPadding = navBottom,
                    onToggleChrome = { chromeVisible = !chromeVisible },
                    onChromeVisibleChange = { chromeVisible = it },
                    onError = { errorMessage = it }
                )
            }

            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusTop + 56.dp, bottom = navBottom)
                ) {
                    DocumentSkeleton()
                }
            }

            doc != null && doc.sections.isNotEmpty() -> {
                val safeIndex = selectedSheetIndex.coerceIn(0, doc.sections.lastIndex)
                val htmlContent = remember(doc, safeIndex, colors.dark) {
                    Html.applyTheme(doc.sections[safeIndex].html, colors.dark)
                }
                DocumentWebView(
                    html = htmlContent,
                    backgroundColor = colors.background.toArgb(),
                    pendingSearch = if (searchOpen) searchQuery.trim() else "",
                    onWebViewReady = { activeWebView = it },
                    onMatchCount = { webMatchText = it },
                    onScrollDirection = { scrollingDown -> chromeVisible = !scrollingDown },
                    onTap = { chromeVisible = !chromeVisible },
                    modifier = Modifier.fillMaxSize()
                )
            }

            doc != null && doc.html != null -> {
                val htmlContent = remember(doc, colors.dark) {
                    Html.applyTheme(doc.html, colors.dark)
                }
                DocumentWebView(
                    html = htmlContent,
                    backgroundColor = colors.background.toArgb(),
                    pendingSearch = if (searchOpen) searchQuery.trim() else "",
                    onWebViewReady = { activeWebView = it },
                    onMatchCount = { webMatchText = it },
                    onScrollDirection = { scrollingDown -> chromeVisible = !scrollingDown },
                    onTap = { chromeVisible = !chromeVisible },
                    modifier = Modifier.fillMaxSize()
                )
            }

            doc != null -> {
                val q = if (searchOpen) searchQuery.trim() else ""
                val activeLine = txtMatchLineIndices.getOrNull(txtMatchIndex.coerceIn(0, (txtMatchLineIndices.size - 1).coerceAtLeast(0)))
                SelectionContainer {
                    LazyColumn(
                        state = txtListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = statusTop + topBarHeight + 16.dp,
                            bottom = navBottom + 36.dp
                        )
                    ) {
                        itemsIndexed(txtLines, key = { idx, _ -> idx }) { lineIndex, line ->
                            val annotated = remember(line, q, lineIndex == activeLine, colors.dark) {
                                buildAnnotatedString {
                                    append(line.ifEmpty { " " })
                                    if (q.isNotEmpty()) {
                                        val matchBg = if (lineIndex == activeLine) Color(0xFFFFCA28) else Color(0x66FFE082)
                                        var from = 0
                                        while (from <= line.length - q.length) {
                                            val found = line.indexOf(q, from, ignoreCase = true)
                                            if (found < 0) break
                                            addStyle(
                                                SpanStyle(
                                                    background = matchBg,
                                                    color = Color(0xFF000000)
                                                ),
                                                found,
                                                found + q.length
                                            )
                                            from = found + q.length.coerceAtLeast(1)
                                        }
                                    }
                                }
                            }
                            Text(
                                text = annotated,
                                style = AppType.Body.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp
                                ),
                                color = colors.primaryText
                            )
                        }
                    }
                }
            }
        }

        // Translucent auto-hiding top bar
        AnimatedVisibility(
            visible = chromeVisible || currentError != null || searchOpen,
            enter = slideInVertically(AppSprings.offset) { -it } + fadeIn(AppSprings.float),
            exit = slideOutVertically(AppSprings.offset) { -it } + fadeOut(AppSprings.float),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.translucentBar)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TopIconButton(R.drawable.ic_back, stringResource(R.string.back), onBack)
                    Text(
                        text = title,
                        style = AppType.Headline,
                        color = colors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    )
                    if (type != DocumentType.PDF && currentError == null) {
                        TopIconButton(R.drawable.ic_search, stringResource(R.string.search)) {
                            searchOpen = !searchOpen
                            if (!searchOpen) {
                                searchQuery = ""
                                lastWebQuery = ""
                                webMatchText = ""
                                activeWebView?.clearMatches()
                            }
                        }
                    }
                    TopIconButton(R.drawable.ic_share, stringResource(R.string.share), onShare)
                    Box {
                        TopIconButton(R.drawable.ic_more_vert, stringResource(R.string.more_options)) {
                            moreMenuExpanded = true
                        }
                        DropdownMenu(
                            expanded = moreMenuExpanded,
                            onDismissRequest = { moreMenuExpanded = false },
                            modifier = Modifier.background(colors.surface)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.open_with_another_app), color = colors.primaryText) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onOpenWithAnotherApp()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share), color = colors.primaryText) },
                                onClick = {
                                    moreMenuExpanded = false
                                    onShare()
                                }
                            )
                        }
                    }
                }

                // Slide-in search row
                AnimatedVisibility(
                    visible = searchOpen && type != DocumentType.PDF && currentError == null,
                    enter = fadeIn(AppSprings.float),
                    exit = fadeOut(AppSprings.float)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, bottom = 8.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.searchField)
                            .padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = colors.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_in_document),
                                    style = AppType.Caption,
                                    color = colors.secondaryText
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    txtMatchIndex = 0
                                    if (it.isBlank()) {
                                        lastWebQuery = ""
                                        webMatchText = ""
                                        activeWebView?.clearMatches()
                                    } else {
                                        lastWebQuery = it.trim()
                                        activeWebView?.findAllAsync(lastWebQuery)
                                    }
                                },
                                singleLine = true,
                                textStyle = AppType.Body.copy(fontSize = 14.sp, color = colors.primaryText),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    triggerSearch(forward = true)
                                    focusManager.clearFocus()
                                }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val countLabel = if (activeWebView != null) {
                            webMatchText
                        } else if (searchQuery.trim().isNotEmpty() && txtLines.isNotEmpty()) {
                            if (txtMatchLineIndices.isEmpty()) "0"
                            else "${txtMatchIndex.coerceIn(0, txtMatchLineIndices.lastIndex) + 1}/${txtMatchLineIndices.size}"
                        } else {
                            ""
                        }
                        if (countLabel.isNotEmpty()) {
                            Text(
                                text = countLabel,
                                style = AppType.Caption.copy(fontSize = 12.sp),
                                color = colors.secondaryText,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                        SmallIconButton(R.drawable.ic_chevron_up, stringResource(R.string.previous_match)) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            triggerSearch(forward = false)
                        }
                        SmallIconButton(R.drawable.ic_chevron_down, stringResource(R.string.next_match)) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            triggerSearch(forward = true)
                        }
                    }
                }
                HairlineDivider()
            }
        }

        // Translucent bottom segmented sheet bar for XLSX workbooks
        if (hasSheetTabs && doc != null) {
            AnimatedVisibility(
                visible = chromeVisible,
                enter = slideInVertically(AppSprings.offset) { it } + fadeIn(AppSprings.float),
                exit = slideOutVertically(AppSprings.offset) { it } + fadeOut(AppSprings.float),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.translucentBar)
                        .navigationBarsPadding()
                ) {
                    HairlineDivider()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        SegmentedSheetControl(
                            labels = doc.sections.map { it.name },
                            selectedIndex = selectedSheetIndex.coerceIn(0, doc.sections.lastIndex),
                            onSelect = { index ->
                                selectedSheetIndex = index
                                lastWebQuery = ""
                                webMatchText = ""
                                scope.launch { activeWebView?.scrollTo(0, 0) }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .bouncyClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = colors.accent,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun SmallIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .bouncyClickable(haptic = false, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = colors.accent,
            modifier = Modifier.size(18.dp)
        )
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun DocumentWebView(
    html: String,
    backgroundColor: Int,
    pendingSearch: String,
    onWebViewReady: (WebView) -> Unit,
    onMatchCount: (String) -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var lastLoadedHtml by remember { mutableStateOf("") }
    val latestPendingSearch by rememberUpdatedState(pendingSearch)
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val touchSlop = ViewConfiguration.get(ctx).scaledTouchSlop
            var downX = 0f
            var downY = 0f
            var downTime = 0L

            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                setBackgroundColor(backgroundColor)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun onPageFinished(view: WebView?, url: String?) {
                        val query = latestPendingSearch
                        if (query.isNotEmpty()) {
                            view?.findAllAsync(query)
                        }
                    }
                }
                setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                    if (!isDoneCounting) return@setFindListener
                    onMatchCount(if (numberOfMatches == 0) "0" else "${activeMatchOrdinal + 1}/$numberOfMatches")
                }
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    val dy = scrollY - oldScrollY
                    if (abs(dy) > 14) {
                        onScrollDirection(dy > 0 && scrollY > 40)
                    }
                }
                setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.x
                            downY = event.y
                            downTime = event.eventTime
                        }
                        MotionEvent.ACTION_UP -> {
                            val dt = event.eventTime - downTime
                            val moved = abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop
                            if (!moved && dt < 220L) {
                                onTap()
                            }
                        }
                    }
                    false
                }
                onWebViewReady(this)
            }
        },
        update = { webView ->
            webView.setBackgroundColor(backgroundColor)
            if (lastLoadedHtml != html) {
                lastLoadedHtml = html
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        },
        onRelease = { webView ->
            webView.stopLoading()
            webView.destroy()
        }
    )
}

@Composable
private fun ErrorStateView(
    message: String,
    onOpenWithAnotherApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val titleRes = when {
        message.contains("password", ignoreCase = true) -> R.string.error_title_password
        message.contains("large", ignoreCase = true) || message.contains("memory", ignoreCase = true) -> R.string.error_title_large
        message.contains("corrupt", ignoreCase = true) || message.contains("damaged", ignoreCase = true) -> R.string.error_title_corrupt
        else -> R.string.error_title_generic
    }

    Column(
        modifier = modifier.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.destructive.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_alert),
                contentDescription = null,
                tint = colors.destructive,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(titleRes),
            style = AppType.Headline.copy(fontSize = 20.sp),
            color = colors.primaryText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = AppType.Body,
            color = colors.secondaryText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(colors.accent)
                .bouncyClickable(onClick = onOpenWithAnotherApp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_external),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.open_with_another_app),
                style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }
}
