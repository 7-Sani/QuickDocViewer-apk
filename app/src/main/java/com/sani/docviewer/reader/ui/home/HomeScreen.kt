package com.sani.docviewer.reader.ui.home

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sani.docviewer.reader.BuildConfig
import com.sani.docviewer.reader.R
import com.sani.docviewer.reader.data.RecentFile
import com.sani.docviewer.reader.data.RecentFilesStore
import com.sani.docviewer.reader.data.ThemeMode
import com.sani.docviewer.reader.ui.components.HairlineDivider
import com.sani.docviewer.reader.ui.components.bouncyClickable
import com.sani.docviewer.reader.ui.components.fileTypeColor
import com.sani.docviewer.reader.ui.components.fileTypeIconRes
import com.sani.docviewer.reader.ui.theme.AppSprings
import com.sani.docviewer.reader.ui.theme.AppType
import com.sani.docviewer.reader.ui.theme.LocalAppColors
import com.sani.docviewer.reader.util.Formatters
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class CategoryItem(
    val labelRes: Int,
    val iconRes: Int,
    val colorKey: String,
    val mimeTypes: Array<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    files: List<RecentFile>,
    themeMode: ThemeMode,
    onOpenPicker: (Array<String>) -> Unit,
    onOpenFile: (RecentFile) -> Unit,
    onToggleStar: (RecentFile) -> Unit,
    onRemoveFile: (RecentFile) -> Unit,
    onRestoreFile: (RecentFile) -> Unit,
    onClearAll: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onRateApp: () -> Unit
) {
    val colors = LocalAppColors.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current

    var query by rememberSaveable { mutableStateOf("") }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    var showPrivacy by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var firstLoadDone by rememberSaveable { mutableStateOf(false) }

    val filteredFiles by remember(files, query) {
        derivedStateOf { RecentFilesStore.filterByName(files, query) }
    }
    val starredFiles by remember(filteredFiles) {
        derivedStateOf { filteredFiles.filter { it.starred } }
    }
    val regularFiles by remember(filteredFiles) {
        derivedStateOf { filteredFiles.filterNot { it.starred } }
    }

    val collapseProgress by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f)
            }
        }
    }
    val smoothCollapse by animateFloatAsState(
        targetValue = collapseProgress,
        animationSpec = AppSprings.float,
        label = "title_collapse"
    )

    val blurRadius = if (showSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 14.dp else 0.dp
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val categories = remember {
        listOf(
            CategoryItem(R.string.type_pdf, R.drawable.ic_type_pdf, "pdf", arrayOf("application/pdf")),
            CategoryItem(
                R.string.type_word,
                R.drawable.ic_type_word,
                "docx",
                arrayOf(
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                )
            ),
            CategoryItem(
                R.string.type_excel,
                R.drawable.ic_type_excel,
                "xlsx",
                arrayOf(
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            ),
            CategoryItem(
                R.string.type_csv,
                R.drawable.ic_type_csv,
                "csv",
                arrayOf("text/csv", "text/comma-separated-values", "application/csv")
            ),
            CategoryItem(R.string.type_txt, R.drawable.ic_type_txt, "txt", arrayOf("text/plain"))
        )
    }

    val removedLabel = stringResource(R.string.removed_from_recents)
    val undoLabel = stringResource(R.string.action_undo)

    fun handleRemoveWithUndo(file: RecentFile) {
        onRemoveFile(file)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = removedLabel,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onRestoreFile(file)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!firstLoadDone) {
            delay(650)
            firstLoadDone = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .blur(blurRadius),
            contentPadding = PaddingValues(
                top = statusTop + 56.dp,
                bottom = navBottom + 104.dp
            )
        ) {
            // Large iOS collapsing title
            item(key = "large_title") {
                Text(
                    text = stringResource(R.string.documents_title),
                    style = AppType.LargeTitle,
                    color = colors.primaryText,
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .padding(top = 4.dp, bottom = 12.dp)
                        .graphicsLayer {
                            alpha = 1f - smoothCollapse
                            translationY = -smoothCollapse * 20f
                        }
                )
            }

            // Rounded iOS search field
            item(key = "search_bar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.searchField)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = colors.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_recent_hint),
                                style = AppType.Body,
                                color = colors.secondaryText
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = AppType.Body.copy(color = colors.primaryText),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    AnimatedVisibility(
                        visible = query.isNotEmpty(),
                        enter = fadeIn(AppSprings.float),
                        exit = fadeOut(AppSprings.float)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryText.copy(alpha = 0.22f))
                                .bouncyClickable { query = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.clear_search),
                                tint = colors.primaryText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // Horizontal row of file type cards
            item(key = "categories") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(categories, key = { _, item -> item.colorKey }) { _, item ->
                        val tint = fileTypeColor(item.colorKey, colors)
                        Column(
                            modifier = Modifier
                                .width(84.dp)
                                .shadow(
                                    elevation = if (colors.dark) 0.dp else 1.dp,
                                    shape = RoundedCornerShape(18.dp),
                                    ambientColor = Color.Black.copy(alpha = 0.05f),
                                    spotColor = Color.Black.copy(alpha = 0.05f)
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.surface)
                                .bouncyClickable { onOpenPicker(item.mimeTypes) }
                                .padding(vertical = 14.dp, horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tint.copy(alpha = if (colors.dark) 0.2f else 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(item.iconRes),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(item.labelRes),
                                style = AppType.Caption.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.primaryText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Empty states
            if (files.isEmpty()) {
                item(key = "empty_all") {
                    EmptyStateCard(
                        title = stringResource(R.string.empty_recent_title),
                        hint = stringResource(R.string.empty_recent_hint)
                    )
                }
            } else if (filteredFiles.isEmpty()) {
                item(key = "empty_search") {
                    EmptyStateCard(
                        title = stringResource(R.string.no_matching_recent),
                        hint = stringResource(R.string.no_matching_recent_hint)
                    )
                }
            }

            // Starred grouped inset list
            if (starredFiles.isNotEmpty()) {
                item(key = "header_starred") {
                    SectionLabel(stringResource(R.string.section_starred))
                }
                itemsIndexed(starredFiles, key = { _, file -> "star_${file.uri}" }) { index, file ->
                    val isFirst = index == 0
                    val isLast = index == starredFiles.lastIndex
                    GroupedRecentRow(
                        file = file,
                        isFirst = isFirst,
                        isLast = isLast,
                        staggerIndex = index,
                        animateEntrance = !firstLoadDone,
                        onOpen = { onOpenFile(file) },
                        onToggleStar = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStar(file)
                        },
                        onRemove = { handleRemoveWithUndo(file) },
                        modifier = Modifier.animateItemPlacement(AppSprings.offset)
                    )
                }
                item(key = "spacer_after_starred") {
                    Spacer(Modifier.height(20.dp))
                }
            }

            // Recent grouped inset list
            if (regularFiles.isNotEmpty()) {
                item(key = "header_recent") {
                    SectionLabel(stringResource(R.string.section_recent))
                }
                itemsIndexed(regularFiles, key = { _, file -> "rec_${file.uri}" }) { index, file ->
                    val isFirst = index == 0
                    val isLast = index == regularFiles.lastIndex
                    GroupedRecentRow(
                        file = file,
                        isFirst = isFirst,
                        isLast = isLast,
                        staggerIndex = index + starredFiles.size,
                        animateEntrance = !firstLoadDone,
                        onOpen = { onOpenFile(file) },
                        onToggleStar = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleStar(file)
                        },
                        onRemove = { handleRemoveWithUndo(file) },
                        modifier = Modifier.animateItemPlacement(AppSprings.offset)
                    )
                }
            }
        }

        // Translucent top bar with centered collapsed title + Settings icon
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(colors.translucentBar.copy(alpha = (0.15f + 0.8f * smoothCollapse).coerceAtMost(0.92f)))
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.documents_title),
                    style = AppType.Headline,
                    color = colors.primaryText,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .alpha(smoothCollapse)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .bouncyClickable { showSettings = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.settings),
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            if (smoothCollapse > 0.05f) {
                HairlineDivider(modifier = Modifier.alpha(smoothCollapse))
            }
        }

        // Snackbar host above the floating Open file button
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 84.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = if (colors.dark) Color(0xFF2C2C2E) else Color(0xFF1C1C1E),
                contentColor = Color.White,
                actionColor = colors.accent,
                shape = RoundedCornerShape(14.dp)
            )
        }

        // Floating pill "Open file" button
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(28.dp),
                    ambientColor = colors.accent.copy(alpha = 0.25f),
                    spotColor = colors.accent.copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(28.dp))
                .background(colors.accent)
                .bouncyClickable {
                    onOpenPicker(ALL_SUPPORTED_MIMES)
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_folder_plus),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.open_file),
                style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
        }
    }

    // Settings Bottom Sheet
    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.background,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings),
                    style = AppType.Headline.copy(fontSize = 20.sp),
                    color = colors.primaryText,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Appearance selector
                Text(
                    text = stringResource(R.string.menu_theme).uppercase(Locale.US),
                    style = AppType.Micro.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                ) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to R.string.theme_system,
                        ThemeMode.LIGHT to R.string.theme_light,
                        ThemeMode.DARK to R.string.theme_dark
                    )
                    modes.forEachIndexed { index, (mode, labelRes) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onThemeChange(mode)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = AppType.Body,
                                color = colors.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            if (themeMode == mode) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_check),
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (index < modes.lastIndex) {
                            HairlineDivider(startIndent = 16.dp)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                ) {
                    SheetActionRow(
                        title = stringResource(R.string.menu_clear_recent),
                        tint = if (files.isEmpty()) colors.secondaryText else colors.destructive,
                        enabled = files.isNotEmpty()
                    ) {
                        showSettings = false
                        showClearConfirm = true
                    }
                    HairlineDivider(startIndent = 16.dp)
                    SheetActionRow(title = stringResource(R.string.menu_privacy), tint = colors.primaryText) {
                        showSettings = false
                        showPrivacy = true
                    }
                    HairlineDivider(startIndent = 16.dp)
                    SheetActionRow(title = stringResource(R.string.menu_rate_app), tint = colors.primaryText) {
                        showSettings = false
                        onRateApp()
                    }
                    HairlineDivider(startIndent = 16.dp)
                    SheetActionRow(title = stringResource(R.string.menu_about), tint = colors.primaryText) {
                        showSettings = false
                        showAbout = true
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.clear_recent_title), color = colors.primaryText) },
            text = { Text(stringResource(R.string.clear_recent_message), color = colors.secondaryText) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAll()
                }) {
                    Text(stringResource(R.string.action_clear), color = colors.destructive)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.accent)
                }
            }
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.privacy_title), color = colors.primaryText) },
            text = { Text(stringResource(R.string.privacy_message), color = colors.secondaryText) },
            confirmButton = {
                TextButton(onClick = { showPrivacy = false }) {
                    Text(stringResource(R.string.action_done), color = colors.accent)
                }
            }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.about_title), color = colors.primaryText) },
            text = {
                Text(
                    stringResource(R.string.about_message, BuildConfig.VERSION_NAME),
                    color = colors.secondaryText
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(stringResource(R.string.action_done), color = colors.accent)
                }
            }
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalAppColors.current
    Text(
        text = text.uppercase(Locale.US),
        style = AppType.Micro.copy(fontSize = 12.sp, letterSpacing = 0.5.sp),
        color = colors.secondaryText,
        modifier = Modifier.padding(start = 32.dp, end = 20.dp, bottom = 8.dp)
    )
}

@Composable
private fun SheetActionRow(
    title: String,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = AppType.Body, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupedRecentRow(
    file: RecentFile,
    isFirst: Boolean,
    isLast: Boolean,
    staggerIndex: Int,
    animateEntrance: Boolean,
    onOpen: () -> Unit,
    onToggleStar: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(
        topStart = if (isFirst) 16.dp else 0.dp,
        topEnd = if (isFirst) 16.dp else 0.dp,
        bottomStart = if (isLast) 16.dp else 0.dp,
        bottomEnd = if (isLast) 16.dp else 0.dp
    )
    val badgeColor = fileTypeColor(file.type, colors)
    val entrance = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animateEntrance) {
            delay((staggerIndex.coerceAtMost(8) * 32).toLong())
            entrance.animateTo(1f, AppSprings.float)
        }
    }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onRemove()
                true
            } else {
                false
            }
        }
    )

    val sizeText = Formatters.formatFileSize(file.sizeBytes, stringResource(R.string.size_unknown))
    val timeText = Formatters.relativeTime(
        timeMs = file.openedAt,
        justNowLabel = stringResource(R.string.time_just_now),
        oneHourAgoLabel = stringResource(R.string.time_one_hour_ago),
        yesterdayLabel = stringResource(R.string.time_yesterday)
    )
    val meta = "${file.type.uppercase(Locale.US)} · $sizeText · $timeText"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * 24f
            }
    ) {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = false,
            backgroundContent = {
                val bg by animateColorAsState(
                    targetValue = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) {
                        colors.destructive
                    } else {
                        colors.destructive.copy(alpha = 0.78f)
                    },
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                    label = "swipe_bg"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(bg)
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash),
                        contentDescription = stringResource(R.string.action_remove),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(colors.surface)
                    .bouncyClickable(onLongClick = onRemove, onClick = onOpen)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeColor.copy(alpha = if (colors.dark) 0.2f else 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(fileTypeIconRes(file.type)),
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = AppType.BodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = meta,
                            style = AppType.Caption,
                            color = colors.secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val starScale by animateFloatAsState(
                        targetValue = if (file.starred) 1.12f else 1f,
                        animationSpec = AppSprings.press,
                        label = "star_scale"
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .bouncyClickable(haptic = false, onClick = onToggleStar),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(
                                if (file.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline
                            ),
                            contentDescription = stringResource(
                                if (file.starred) R.string.star_remove else R.string.star_add
                            ),
                            tint = if (file.starred) colors.star else colors.secondaryText,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    scaleX = starScale
                                    scaleY = starScale
                                }
                        )
                    }
                }
                if (!isLast) {
                    HairlineDivider(startIndent = 68.dp)
                }
            }
        }
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    hint: String
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.hairline, RoundedCornerShape(20.dp))
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.ic_empty_docs),
            contentDescription = null,
            modifier = Modifier.size(width = 120.dp, height = 96.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = AppType.Headline,
            color = colors.primaryText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = hint,
            style = AppType.Caption,
            color = colors.secondaryText,
            textAlign = TextAlign.Center
        )
    }
}

val ALL_SUPPORTED_MIMES = arrayOf(
    "application/pdf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "text/csv",
    "text/comma-separated-values",
    "application/csv",
    "text/plain"
)
