package com.quickdocviewer

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.quickdocviewer.data.RecentFile
import com.quickdocviewer.data.RecentFilesStore
import com.quickdocviewer.data.ThemeMode
import com.quickdocviewer.data.ThemePrefs
import com.quickdocviewer.parser.DocumentType
import com.quickdocviewer.ui.ThemePalette
import com.quickdocviewer.ui.applySystemBarInsets
import com.quickdocviewer.ui.applySystemBarMargins
import com.quickdocviewer.ui.borderlessRipple
import com.quickdocviewer.ui.dp
import com.quickdocviewer.ui.dpF
import com.quickdocviewer.ui.gradientHeaderBackground
import com.quickdocviewer.ui.paletteFor
import com.quickdocviewer.ui.rippleBackground
import com.quickdocviewer.ui.roundedBackground
import com.quickdocviewer.ui.setReadableText
import com.quickdocviewer.ui.setSystemBarAppearance
import com.quickdocviewer.util.Formatters
import java.io.FileNotFoundException
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var store: RecentFilesStore
    private lateinit var recentCard: LinearLayout
    private lateinit var searchField: EditText
    private lateinit var clearSearchButton: ImageButton
    private lateinit var palette: ThemePalette
    private var darkMode = false
    private var currentQuery = ""
    private var animateNextRender = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = RecentFilesStore(this)
        darkMode = ThemePrefs.isDarkMode(this)
        palette = paletteFor(darkMode)
        setSystemBarAppearance(lightStatusBar = false, lightNavigationBar = !darkMode)
        setContentView(buildHome())
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::recentCard.isInitialized) {
            renderRecentFiles(animate = animateNextRender)
            animateNextRender = false
        }
    }

    private fun buildHome(): View {
        val root = FrameLayout(this).apply {
            setBackgroundColor(palette.paper)
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(palette.paper)
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            applySystemBarInsets(applyTop = false, applyBottom = true, applySides = false)
        }

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(98))
        }
        scroll.addView(page, FrameLayout.LayoutParams(-1, -2))
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))

        page.addView(buildHeader(), LinearLayout.LayoutParams(-1, -2))

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(8))
            applySystemBarInsets(applyTop = false, applyBottom = false, applySides = true)
        }
        page.addView(body, LinearLayout.LayoutParams(-1, -2))

        body.addView(buildPrivacyChip(), LinearLayout.LayoutParams(-2, -2))

        val browseLabel = TextView(this).apply {
            text = getString(R.string.section_browse)
            setReadableText(palette.ink, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        body.addView(browseLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        body.addView(buildTypeGrid(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val recentLabel = TextView(this).apply {
            text = getString(R.string.section_recent)
            setReadableText(palette.ink, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        body.addView(recentLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })

        body.addView(buildSearchField(), LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) })

        recentCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(palette.card, palette.border, 16f)
            clipToOutline = true
        }
        body.addView(recentCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val fab = buildFab()
        root.addView(
            fab,
            FrameLayout.LayoutParams(-2, dp(52)).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                rightMargin = dp(20)
                bottomMargin = dp(20)
            }
        )
        fab.applySystemBarMargins(applyTop = false, applyBottom = true, applySides = true)

        renderRecentFiles(animate = true)
        animateNextRender = false
        return root
    }

    private fun buildHeader(): View {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = gradientHeaderBackground(0xFF1E4FD8.toInt(), 0xFF3B82F6.toInt(), 28f)
            elevation = dpF(4f)
            setPadding(dp(20), dp(18), dp(10), dp(24))
            applySystemBarInsets(applyTop = true, applyBottom = false, applySides = true)
        }

        val iconFrame = FrameLayout(this).apply {
            background = roundedBackground(0x28FFFFFF, 0x44FFFFFF, 16f)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        val appIcon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = getString(R.string.app_name)
            clipToOutline = true
            background = roundedBackground(0xFF1E4FD8.toInt(), null, 13f)
        }
        iconFrame.addView(appIcon, FrameLayout.LayoutParams(dp(48), dp(48)))
        header.addView(iconFrame, LinearLayout.LayoutParams(dp(54), dp(54)))

        val textStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(8), 0)
        }
        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            setReadableText(Color.WHITE, 22f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val subtitle = TextView(this).apply {
            text = getString(R.string.home_subtitle)
            setReadableText(0xFFDCE7FF.toInt(), 13f)
            setPadding(0, dp(4), 0, 0)
        }
        textStack.addView(title)
        textStack.addView(subtitle)
        header.addView(textStack, LinearLayout.LayoutParams(0, -2, 1f))

        val overflow = ImageButton(this).apply {
            setImageResource(R.drawable.ic_more_vert)
            setColorFilter(Color.WHITE)
            background = borderlessRipple(0x33FFFFFF, 22f)
            contentDescription = getString(R.string.more_options)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { showOverflowMenu(it) }
        }
        header.addView(overflow, LinearLayout.LayoutParams(dp(44), dp(44)))
        return header
    }

    private fun buildPrivacyChip(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(12), dp(6))
            background = roundedBackground(palette.chipBg, palette.chipBorder, 999f)

            val lock = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_lock)
                setColorFilter(palette.chipText)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(lock, LinearLayout.LayoutParams(dp(14), dp(14)))

            val label = TextView(this@MainActivity).apply {
                text = getString(R.string.privacy_chip)
                setReadableText(palette.chipText, 11.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(6), 0, 0, 0)
            }
            addView(label)
        }
    }

    private data class FileTypeCardSpec(
        val labelRes: Int,
        val iconRes: Int,
        val color: Int,
        val mimeTypes: Array<String>
    )

    private fun buildTypeGrid(): View {
        val specs = listOf(
            FileTypeCardSpec(
                R.string.type_pdf,
                R.drawable.ic_type_pdf,
                0xFFE53935.toInt(),
                arrayOf("application/pdf")
            ),
            FileTypeCardSpec(
                R.string.type_word,
                R.drawable.ic_type_word,
                0xFF1976D2.toInt(),
                arrayOf(
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                )
            ),
            FileTypeCardSpec(
                R.string.type_excel,
                R.drawable.ic_type_excel,
                0xFF2E7D32.toInt(),
                arrayOf(
                    "application/vnd.ms-excel",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
            ),
            FileTypeCardSpec(
                R.string.type_csv,
                R.drawable.ic_type_csv,
                0xFF00897B.toInt(),
                arrayOf("text/csv", "text/comma-separated-values", "application/csv")
            ),
            FileTypeCardSpec(
                R.string.type_txt,
                R.drawable.ic_type_txt,
                0xFF546E7A.toInt(),
                arrayOf("text/plain")
            )
        )

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        specs.take(3).forEachIndexed { index, spec ->
            row1.addView(
                buildTypeCard(spec),
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (index < 2) marginEnd = dp(10)
                }
            )
        }
        container.addView(row1, LinearLayout.LayoutParams(-1, -2))

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        specs.drop(3).forEachIndexed { index, spec ->
            row2.addView(
                buildTypeCard(spec),
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (index == 0) marginEnd = dp(10)
                }
            )
        }
        container.addView(row2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        return container
    }

    private fun buildTypeCard(spec: FileTypeCardSpec): View {
        val tintBg = if (darkMode) {
            Color.argb(46, Color.red(spec.color), Color.green(spec.color), Color.blue(spec.color))
        } else {
            Color.argb(24, Color.red(spec.color), Color.green(spec.color), Color.blue(spec.color))
        }
        val rippleColor = Color.argb(38, Color.red(spec.color), Color.green(spec.color), Color.blue(spec.color))
        val iconTint = if (darkMode) lighten(spec.color, 0.25f) else spec.color

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(10), dp(14), dp(10), dp(14))
            background = rippleBackground(palette.card, rippleColor, palette.border, 16f)
            setOnClickListener { launchPicker(spec.mimeTypes) }

            val badge = FrameLayout(this@MainActivity).apply {
                background = roundedBackground(tintBg, null, 13f)
            }
            val icon = ImageView(this@MainActivity).apply {
                setImageResource(spec.iconRes)
                setColorFilter(iconTint)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            badge.addView(icon, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            addView(badge, LinearLayout.LayoutParams(dp(42), dp(42)))

            val label = TextView(this@MainActivity).apply {
                text = getString(spec.labelRes)
                setReadableText(palette.ink, 13f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(0, dp(8), 0, 0)
            }
            addView(label)
        }
    }

    private fun buildSearchField(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(6), 0)
            background = roundedBackground(palette.input, palette.border, 14f)
        }
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_search)
            setColorFilter(palette.muted)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))

        searchField = EditText(this).apply {
            hint = getString(R.string.search_recent_hint)
            setHintTextColor(palette.muted)
            setTextColor(palette.ink)
            textSize = 14f
            background = null
            setSingleLine(true)
            setPadding(dp(10), 0, dp(4), 0)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    currentQuery = s?.toString().orEmpty()
                    clearSearchButton.visibility = if (currentQuery.isEmpty()) View.GONE else View.VISIBLE
                    renderRecentFiles(animate = false)
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        row.addView(searchField, LinearLayout.LayoutParams(0, -1, 1f))

        clearSearchButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(palette.muted)
            background = borderlessRipple(palette.ripple, 18f)
            contentDescription = getString(R.string.clear_search)
            visibility = View.GONE
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { searchField.setText("") }
        }
        row.addView(clearSearchButton, LinearLayout.LayoutParams(dp(36), dp(36)))
        return row
    }

    private fun buildFab(): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            elevation = dpF(6f)
            setPadding(dp(18), 0, dp(20), 0)
            background = rippleBackground(palette.fabBg, 0x33FFFFFF, null, 26f)
            setOnClickListener { launchPicker(ALL_SUPPORTED_MIMES) }

            val icon = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_folder_plus)
                setColorFilter(palette.fabText)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(icon, LinearLayout.LayoutParams(dp(20), dp(20)))

            val label = TextView(this@MainActivity).apply {
                text = getString(R.string.open_file)
                setReadableText(palette.fabText, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setPadding(dp(8), 0, 0, 0)
            }
            addView(label)
        }
    }

    private fun renderRecentFiles(animate: Boolean) {
        recentCard.removeAllViews()
        val allFiles = store.list()
        val files = RecentFilesStore.filterByName(allFiles, currentQuery)

        if (allFiles.isEmpty()) {
            recentCard.addView(buildEmptyState(isSearchMiss = false))
            return
        }
        if (files.isEmpty()) {
            recentCard.addView(buildEmptyState(isSearchMiss = true))
            return
        }

        val now = System.currentTimeMillis()
        files.forEachIndexed { index, file ->
            val row = buildRecentRow(file, now)
            if (animate) {
                row.alpha = 0f
                row.translationY = dpF(8f)
                row.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220L)
                    .setStartDelay((index.coerceAtMost(7) * 28).toLong())
                    .start()
            }
            recentCard.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (index < files.lastIndex) {
                recentCard.addView(
                    View(this).apply { setBackgroundColor(palette.border) },
                    LinearLayout.LayoutParams(-1, 1).apply { marginStart = dp(68) }
                )
            }
        }
    }

    private fun buildRecentRow(file: RecentFile, nowMs: Long): View {
        val badgeColor = typeColor(file.type)
        val badgeTint = if (darkMode) {
            Color.argb(46, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor))
        } else {
            Color.argb(24, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor))
        }
        val badgeTextColor = if (darkMode) lighten(badgeColor, 0.25f) else badgeColor

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(14), dp(12), dp(6), dp(12))
            background = rippleBackground(palette.card, palette.ripple, null, 0f)
            setOnClickListener {
                openFile(
                    uri = Uri.parse(file.uri),
                    name = file.name,
                    size = file.sizeBytes,
                    fallbackType = file.type,
                    fromRecents = true
                )
            }
            setOnLongClickListener {
                confirmRemoveRecent(file)
                true
            }

            val badge = TextView(this@MainActivity).apply {
                text = file.type.uppercase(Locale.US)
                gravity = Gravity.CENTER
                setReadableText(badgeTextColor, 10f)
                typeface = Typeface.DEFAULT_BOLD
                background = roundedBackground(badgeTint, null, 11f)
            }
            addView(badge, LinearLayout.LayoutParams(dp(44), dp(42)))

            val copy = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(6), 0)
            }
            val name = TextView(this@MainActivity).apply {
                text = file.name
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setReadableText(palette.ink, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            val sizeText = Formatters.formatFileSize(file.sizeBytes, getString(R.string.size_unknown))
            val timeText = Formatters.relativeTime(
                timeMs = file.openedAt,
                nowMs = nowMs,
                justNowLabel = getString(R.string.time_just_now),
                oneHourAgoLabel = getString(R.string.time_one_hour_ago),
                yesterdayLabel = getString(R.string.time_yesterday)
            )
            val meta = TextView(this@MainActivity).apply {
                text = "${file.type.uppercase(Locale.US)}  ·  $sizeText  ·  $timeText"
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setReadableText(palette.muted, 11.5f)
                setPadding(0, dp(4), 0, 0)
            }
            copy.addView(name)
            copy.addView(meta)
            addView(copy, LinearLayout.LayoutParams(0, -2, 1f))

            val star = ImageButton(this@MainActivity).apply {
                setImageResource(if (file.starred) R.drawable.ic_star_filled else R.drawable.ic_star_outline)
                if (file.starred) clearColorFilter() else setColorFilter(palette.muted)
                background = borderlessRipple(palette.ripple, 20f)
                contentDescription = getString(if (file.starred) R.string.star_remove else R.string.star_add)
                setPadding(dp(9), dp(9), dp(9), dp(9))
                setOnClickListener {
                    store.toggleStar(file.uri)
                    renderRecentFiles(animate = false)
                }
            }
            addView(star, LinearLayout.LayoutParams(dp(40), dp(40)))
        }
    }

    private fun buildEmptyState(isSearchMiss: Boolean): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(30), dp(24), dp(32))

            val illustration = ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_empty_docs)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(illustration, LinearLayout.LayoutParams(dp(120), dp(96)))

            val title = TextView(this@MainActivity).apply {
                text = getString(if (isSearchMiss) R.string.no_matching_recent else R.string.empty_recent_title)
                gravity = Gravity.CENTER
                setReadableText(palette.ink, 15f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, dp(14), 0, 0)
            }
            addView(title)

            val hint = TextView(this@MainActivity).apply {
                text = getString(if (isSearchMiss) R.string.no_matching_recent_hint else R.string.empty_recent_hint)
                gravity = Gravity.CENTER
                setReadableText(palette.muted, 12.5f)
                setPadding(0, dp(6), 0, 0)
            }
            addView(hint)
        }
    }

    private fun showOverflowMenu(anchor: View) {
        val menuTheme = if (darkMode) {
            android.R.style.Theme_Material_NoActionBar
        } else {
            android.R.style.Theme_Material_Light_NoActionBar
        }
        val menu = PopupMenu(ContextThemeWrapper(this, menuTheme), anchor, Gravity.END)
        menu.menu.add(0, MENU_THEME, 0, R.string.menu_theme)
        menu.menu.add(0, MENU_CLEAR_RECENT, 1, R.string.menu_clear_recent)
        menu.menu.add(0, MENU_ABOUT, 2, R.string.menu_about)
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_THEME -> showThemeDialog()
                MENU_CLEAR_RECENT -> confirmClearRecents()
                MENU_ABOUT -> showAboutDialog()
            }
            true
        }
        menu.show()
    }

    private fun dialogBuilder(): AlertDialog.Builder {
        val themeRes = if (darkMode) {
            android.R.style.Theme_Material_Dialog_Alert
        } else {
            android.R.style.Theme_Material_Light_Dialog_Alert
        }
        return AlertDialog.Builder(this, themeRes)
    }

    private fun showThemeDialog() {
        val modes = arrayOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM)
        val labels = arrayOf(
            getString(R.string.theme_light),
            getString(R.string.theme_dark),
            getString(R.string.theme_system)
        )
        val currentIndex = modes.indexOf(ThemePrefs.getMode(this)).coerceAtLeast(0)
        dialogBuilder()
            .setTitle(R.string.theme_dialog_title)
            .setSingleChoiceItems(labels, currentIndex) { dialog, which ->
                ThemePrefs.setMode(this, modes[which])
                dialog.dismiss()
                recreate()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmClearRecents() {
        if (store.list().isEmpty()) return
        dialogBuilder()
            .setTitle(R.string.clear_recent_title)
            .setMessage(R.string.clear_recent_message)
            .setPositiveButton(R.string.action_clear) { _, _ ->
                store.clear()
                renderRecentFiles(animate = false)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmRemoveRecent(file: RecentFile) {
        dialogBuilder()
            .setTitle(R.string.remove_recent_title)
            .setMessage(getString(R.string.remove_recent_message, file.name))
            .setPositiveButton(R.string.action_remove) { _, _ ->
                store.remove(file.uri)
                renderRecentFiles(animate = false)
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun showAboutDialog() {
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0" }
        dialogBuilder()
            .setTitle(R.string.about_title)
            .setMessage(getString(R.string.about_message, versionName))
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }

    private fun launchPicker(mimeTypes: Array<String>) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
        }
        try {
            startActivityForResult(intent, REQUEST_OPEN)
        } catch (_: Exception) {
            Toast.makeText(this, R.string.file_picker_missing, Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Activity result API is unavailable without adding a dependency")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_OPEN && resultCode == RESULT_OK) data?.data?.let { uri ->
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
            val name = displayName(uri) ?: "Document"
            val size = displaySize(uri)
            val resolvedType = DocumentType.from(name, safeMimeType(uri)).name.lowercase(Locale.US)
            openFile(uri, name, size, resolvedType, fromRecents = false)
        }
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        if (incoming?.action != Intent.ACTION_VIEW) return
        incoming.data?.let { uri ->
            if ((incoming.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                }
            }
            val name = displayName(uri) ?: uri.lastPathSegment ?: "Document"
            val resolvedType = DocumentType.from(name, safeMimeType(uri) ?: incoming.type).name.lowercase(Locale.US)
            openFile(uri, name, displaySize(uri), resolvedType, fromRecents = false)
        }
    }

    private fun openFile(
        uri: Uri,
        name: String,
        size: Long,
        fallbackType: String,
        fromRecents: Boolean
    ) {
        if (fromRecents && !canReadUri(uri)) {
            store.remove(uri.toString())
            renderRecentFiles(animate = false)
            Toast.makeText(this, R.string.file_access_expired, Toast.LENGTH_SHORT).show()
            return
        }
        val detectedType = DocumentType.from(name, safeMimeType(uri))
        val documentType = if (detectedType != DocumentType.UNKNOWN) {
            detectedType
        } else {
            runCatching { DocumentType.valueOf(fallbackType.uppercase(Locale.US)) }.getOrDefault(DocumentType.UNKNOWN)
        }
        if (documentType == DocumentType.UNKNOWN) {
            Toast.makeText(this, R.string.file_type_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        store.add(RecentFile(uri.toString(), name, documentType.name.lowercase(Locale.US), size, System.currentTimeMillis()))
        animateNextRender = true
        startActivity(Intent(this, ViewerActivity::class.java).apply {
            data = uri
            putExtra(ViewerActivity.EXTRA_TITLE, name)
            putExtra(ViewerActivity.EXTRA_TYPE, documentType.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    private fun canReadUri(uri: Uri): Boolean {
        return try {
            contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (_: SecurityException) {
            false
        } catch (_: FileNotFoundException) {
            false
        } catch (_: Exception) {
            true
        }
    }

    private fun safeMimeType(uri: Uri): String? {
        return try {
            contentResolver.getType(uri)
        } catch (_: Exception) {
            null
        }
    }

    private fun displayName(uri: Uri): String? = queryMetadata(uri) { cursor ->
        cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(cursor::getString)
    }

    private fun displaySize(uri: Uri): Long = queryMetadata(uri) { cursor ->
        cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let(cursor::getLong) ?: 0L
    } ?: 0L

    private fun <T> queryMetadata(uri: Uri, read: (Cursor) -> T): T? {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) read(cursor) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun typeColor(type: String): Int = when (type) {
        "pdf" -> 0xFFE53935.toInt()
        "docx", "doc" -> 0xFF1976D2.toInt()
        "xlsx", "xls" -> 0xFF2E7D32.toInt()
        "csv" -> 0xFF00897B.toInt()
        else -> 0xFF546E7A.toInt()
    }

    private fun lighten(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private companion object {
        const val REQUEST_OPEN = 41
        const val MENU_THEME = 1
        const val MENU_CLEAR_RECENT = 2
        const val MENU_ABOUT = 3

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
    }
}
