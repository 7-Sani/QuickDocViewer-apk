package com.quickdocviewer

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.quickdocviewer.data.RecentFile
import com.quickdocviewer.data.RecentFilesStore
import com.quickdocviewer.parser.DocumentType
import com.quickdocviewer.ui.DARK_ACCENT
import com.quickdocviewer.ui.DARK_BORDER
import com.quickdocviewer.ui.DARK_CARD
import com.quickdocviewer.ui.DARK_INK
import com.quickdocviewer.ui.DARK_MUTED
import com.quickdocviewer.ui.DARK_PAPER
import com.quickdocviewer.ui.LIGHT_ACCENT
import com.quickdocviewer.ui.LIGHT_BORDER
import com.quickdocviewer.ui.LIGHT_CARD
import com.quickdocviewer.ui.LIGHT_INK
import com.quickdocviewer.ui.LIGHT_MUTED
import com.quickdocviewer.ui.LIGHT_PAPER
import com.quickdocviewer.ui.applySystemBarInsets
import com.quickdocviewer.ui.dp
import com.quickdocviewer.ui.roundedBackground
import com.quickdocviewer.ui.setReadableText
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var store: RecentFilesStore
    private lateinit var recentContainer: LinearLayout
    private var darkMode = false
    private val backgroundColor: Int get() = if (darkMode) DARK_PAPER else LIGHT_PAPER
    private val cardColor: Int get() = if (darkMode) DARK_CARD else LIGHT_CARD
    private val borderColor: Int get() = if (darkMode) DARK_BORDER else LIGHT_BORDER
    private val inkColor: Int get() = if (darkMode) DARK_INK else LIGHT_INK
    private val mutedColor: Int get() = if (darkMode) DARK_MUTED else LIGHT_MUTED
    private val accentColor: Int get() = if (darkMode) DARK_ACCENT else LIGHT_ACCENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = RecentFilesStore(this)
        darkMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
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
        if (::recentContainer.isInitialized) renderRecentFiles()
    }

    private fun buildHome(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(backgroundColor)
            applySystemBarInsets(applyTop = true, applyBottom = false, applySides = true)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(backgroundColor)
            clipToPadding = false
            applySystemBarInsets(applyTop = false, applyBottom = true, applySides = false)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(28), dp(22), dp(30))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, -1))

        val brand = TextView(this).apply {
            text = "QuickDocViewer"
            setReadableText(inkColor, 26f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        content.addView(brand, LinearLayout.LayoutParams(-1, -2))

        val subtitle = TextView(this).apply {
            text = "A private space for your documents"
            setReadableText(mutedColor, 14f)
            setPadding(0, dp(7), 0, 0)
        }
        content.addView(subtitle)

        val privacy = TextView(this).apply {
            text = "PRIVATE BY DESIGN  ·  Files stay on this device"
            setReadableText(if (darkMode) 0xFF8CD0AD.toInt() else 0xFF438B70.toInt(), 11f)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = roundedBackground(
                if (darkMode) 0x223B8566 else 0xFFEAF7F0.toInt(),
                if (darkMode) 0x445FAD88 else 0xFFD5EEE1.toInt(),
                12f
            )
        }
        content.addView(privacy, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })

        val openButton = makeButton("Open a file", true).apply {
            setOnClickListener { launchPicker() }
        }
        content.addView(openButton, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(22) })

        val sectionTitle = TextView(this).apply {
            text = "Recent files"
            setReadableText(inkColor, 18f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        content.addView(sectionTitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(31) })

        recentContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(cardColor, borderColor, 14f)
        }
        content.addView(recentContainer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        renderRecentFiles()

        val formats = TextView(this).apply {
            text = "PDF  ·  DOCX  ·  DOC  ·  XLSX  ·  XLS  ·  CSV  ·  TXT"
            gravity = Gravity.CENTER
            setReadableText(mutedColor, 11f)
            setPadding(0, dp(27), 0, 0)
        }
        content.addView(formats)
        return root
    }

    private fun renderRecentFiles() {
        recentContainer.removeAllViews()
        val files = store.list()
        if (files.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No recent files yet.\nOpen a document to see it here."
                gravity = Gravity.CENTER
                setReadableText(mutedColor, 13f)
                setPadding(dp(20), dp(30), dp(20), dp(30))
            }
            recentContainer.addView(empty)
            return
        }
        files.forEachIndexed { index, file ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(13), dp(6), dp(13))
                setOnClickListener {
                    openFile(
                        uri = Uri.parse(file.uri),
                        name = file.name,
                        size = file.sizeBytes,
                        fallbackType = file.type,
                        fromRecents = true
                    )
                }
            }
            val type = TextView(this).apply {
                text = file.type.uppercase(Locale.US)
                gravity = Gravity.CENTER
                setReadableText(typeColor(file.type), 10f)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                background = roundedBackground(typeTint(file.type), null, 8f)
            }
            row.addView(type, LinearLayout.LayoutParams(dp(47), dp(39)))
            val copy = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            val name = TextView(this).apply {
                text = file.name
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setReadableText(inkColor, 13f)
            }
            val details = TextView(this).apply {
                text = "${formatSize(file.sizeBytes)}  ·  ${relativeTime(file.openedAt)}"
                setReadableText(mutedColor, 11f)
                setPadding(0, dp(5), 0, 0)
            }
            copy.addView(name)
            copy.addView(details)
            row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))

            val remove = Button(this).apply {
                text = "×"
                textSize = 18f
                isAllCaps = false
                contentDescription = "Remove ${file.name} from recent files"
                setTextColor(mutedColor)
                background = null
                setPadding(0, 0, 0, 0)
                setOnClickListener {
                    store.remove(file.uri)
                    renderRecentFiles()
                }
            }
            row.addView(remove, LinearLayout.LayoutParams(dp(40), dp(40)))
            recentContainer.addView(row)
            if (index < files.lastIndex) {
                recentContainer.addView(
                    View(this).apply { setBackgroundColor(if (darkMode) 0x22496070 else 0xFFEAEFF2.toInt()) },
                    LinearLayout.LayoutParams(-1, 1)
                )
            }
        }
    }

    private fun launchPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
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
            )
        }
        try {
            startActivityForResult(intent, REQUEST_OPEN)
        } catch (_: Exception) {
            Toast.makeText(this, "No file picker app is available.", Toast.LENGTH_SHORT).show()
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
            renderRecentFiles()
            Toast.makeText(this, "Access to this file expired. Please open it again.", Toast.LENGTH_SHORT).show()
            return
        }
        val detectedType = DocumentType.from(name, safeMimeType(uri))
        val documentType = if (detectedType != DocumentType.UNKNOWN) {
            detectedType
        } else {
            runCatching { DocumentType.valueOf(fallbackType.uppercase(Locale.US)) }.getOrDefault(DocumentType.UNKNOWN)
        }
        if (documentType == DocumentType.UNKNOWN) {
            Toast.makeText(this, "This file type is not supported.", Toast.LENGTH_SHORT).show()
            return
        }
        store.add(RecentFile(uri.toString(), name, documentType.name.lowercase(Locale.US), size, System.currentTimeMillis()))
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
        } catch (_: java.io.FileNotFoundException) {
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

    private fun makeButton(label: String, filled: Boolean): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setTextColor(if (filled) 0xFFFFFFFF.toInt() else accentColor)
        background = roundedBackground(if (filled) accentColor else cardColor, if (filled) null else accentColor, 12f)
        stateListAnimator = null
    }

    private fun typeColor(type: String): Int = when (type) {
        "pdf" -> if (darkMode) 0xFFF29A91.toInt() else 0xFFE2665A.toInt()
        "docx", "doc" -> if (darkMode) 0xFF83B9EC.toInt() else 0xFF4D91D2.toInt()
        "xlsx", "xls", "csv" -> if (darkMode) 0xFF7FD0A5.toInt() else 0xFF4BA678.toInt()
        else -> if (darkMode) 0xFFEAB96D.toInt() else 0xFFD1953D.toInt()
    }

    private fun typeTint(type: String): Int = when (type) {
        "pdf" -> if (darkMode) 0x33E2665A else 0xFFFFEFEC.toInt()
        "docx", "doc" -> if (darkMode) 0x334D91D2 else 0xFFEDF5FD.toInt()
        "xlsx", "xls", "csv" -> if (darkMode) 0x334BA678 else 0xFFECF8F0.toInt()
        else -> if (darkMode) 0x33D1953D else 0xFFFFF5E5.toInt()
    }

    private fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "Size unknown"
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private fun relativeTime(time: Long): String {
        val minutes = ((System.currentTimeMillis() - time) / 60000).coerceAtLeast(0)
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            minutes < 1440 -> "${minutes / 60}h ago"
            else -> "${minutes / 1440}d ago"
        }
    }

    private companion object {
        const val REQUEST_OPEN = 41
    }
}
