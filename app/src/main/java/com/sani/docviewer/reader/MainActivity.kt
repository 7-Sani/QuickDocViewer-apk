package com.sani.docviewer.reader

import android.content.ClipData
import android.content.Intent
import android.content.res.Configuration
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sani.docviewer.reader.data.RecentFile
import com.sani.docviewer.reader.data.RecentFilesStore
import com.sani.docviewer.reader.data.ThemeMode
import com.sani.docviewer.reader.data.ThemePrefs
import com.sani.docviewer.reader.parser.DocumentType
import com.sani.docviewer.reader.ui.home.HomeScreen
import com.sani.docviewer.reader.ui.theme.AppSprings
import com.sani.docviewer.reader.ui.theme.QuickDocTheme
import com.sani.docviewer.reader.ui.viewer.ViewerScreen
import java.io.FileNotFoundException
import java.util.Locale

private data class ActiveDocument(
    val uri: Uri,
    val title: String,
    val type: DocumentType
)

class MainActivity : ComponentActivity() {
    private val store by lazy { RecentFilesStore(this) }
    private var incomingDocument by mutableStateOf<ActiveDocument?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingDocument = extractIncomingDocument(intent)

        setContent {
            var themeMode by remember { mutableStateOf(ThemePrefs.getMode(this)) }
            val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val darkTheme = when (themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            var recentFiles by remember { mutableStateOf(store.list()) }
            var activeDocument by remember { mutableStateOf(incomingDocument) }

            LaunchedEffect(incomingDocument) {
                val pending = incomingDocument ?: return@LaunchedEffect
                activeDocument = pending
                recentFiles = store.list()
                incomingDocument = null
            }

            val pickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (_: SecurityException) {
                    }
                    val name = displayName(uri) ?: "Document"
                    val size = displaySize(uri)
                    val docType = DocumentType.from(name, safeMimeType(uri))
                    if (docType == DocumentType.UNKNOWN) {
                        Toast.makeText(this, R.string.file_type_unsupported, Toast.LENGTH_SHORT).show()
                    } else {
                        store.add(RecentFile(uri.toString(), name, docType.name.lowercase(Locale.US), size, System.currentTimeMillis()))
                        recentFiles = store.list()
                        activeDocument = ActiveDocument(uri, name, docType)
                    }
                }
            }

            BackHandler(enabled = activeDocument != null) {
                activeDocument = null
                recentFiles = store.list()
            }

            QuickDocTheme(darkTheme = darkTheme) {
                AnimatedContent(
                    targetState = activeDocument,
                    transitionSpec = {
                        if (targetState != null) {
                            (fadeIn(AppSprings.float) + scaleIn(initialScale = 0.94f, animationSpec = AppSprings.float)) togetherWith
                                (fadeOut(AppSprings.float) + scaleOut(targetScale = 1.03f, animationSpec = AppSprings.float))
                        } else {
                            (fadeIn(AppSprings.float) + scaleIn(initialScale = 1.03f, animationSpec = AppSprings.float)) togetherWith
                                (fadeOut(AppSprings.float) + scaleOut(targetScale = 0.94f, animationSpec = AppSprings.float))
                        }
                    },
                    label = "home_viewer_transition"
                ) { currentDoc ->
                    if (currentDoc == null) {
                        HomeScreen(
                            files = recentFiles,
                            themeMode = themeMode,
                            onOpenPicker = { mimeTypes ->
                                try {
                                    pickerLauncher.launch(mimeTypes)
                                } catch (_: Exception) {
                                    Toast.makeText(this@MainActivity, R.string.file_picker_missing, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onOpenFile = { file ->
                                val uri = Uri.parse(file.uri)
                                if (!canReadUri(uri)) {
                                    store.remove(file.uri)
                                    recentFiles = store.list()
                                    Toast.makeText(this@MainActivity, R.string.file_access_expired, Toast.LENGTH_SHORT).show()
                                } else {
                                    val detected = DocumentType.from(file.name, safeMimeType(uri))
                                    val docType = if (detected != DocumentType.UNKNOWN) {
                                        detected
                                    } else {
                                        runCatching { DocumentType.valueOf(file.type.uppercase(Locale.US)) }
                                            .getOrDefault(DocumentType.UNKNOWN)
                                    }
                                    if (docType == DocumentType.UNKNOWN) {
                                        Toast.makeText(this@MainActivity, R.string.file_type_unsupported, Toast.LENGTH_SHORT).show()
                                    } else {
                                        store.add(
                                            file.copy(
                                                type = docType.name.lowercase(Locale.US),
                                                openedAt = System.currentTimeMillis()
                                            )
                                        )
                                        recentFiles = store.list()
                                        activeDocument = ActiveDocument(uri, file.name, docType)
                                    }
                                }
                            },
                            onToggleStar = { file ->
                                store.toggleStar(file.uri)
                                recentFiles = store.list()
                            },
                            onRemoveFile = { file ->
                                store.remove(file.uri)
                                recentFiles = store.list()
                            },
                            onRestoreFile = { file ->
                                store.restore(file)
                                recentFiles = store.list()
                            },
                            onClearAll = {
                                store.clear()
                                recentFiles = emptyList()
                            },
                            onThemeChange = { newMode ->
                                ThemePrefs.setMode(this@MainActivity, newMode)
                                themeMode = newMode
                            },
                            onRateApp = { openRateApp() }
                        )
                    } else {
                        ViewerScreen(
                            uri = currentDoc.uri,
                            title = currentDoc.title,
                            type = currentDoc.type,
                            onBack = {
                                activeDocument = null
                                recentFiles = store.list()
                            },
                            onShare = { shareFile(currentDoc.uri, currentDoc.title) },
                            onOpenWithAnotherApp = { openWithAnotherApp(currentDoc.uri) }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingDocument = extractIncomingDocument(intent)
    }

    private fun extractIncomingDocument(incoming: Intent?): ActiveDocument? {
        if (incoming?.action != Intent.ACTION_VIEW) return null
        val uri = incoming.data ?: return null
        if ((incoming.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
        }
        val name = displayName(uri) ?: uri.lastPathSegment ?: "Document"
        val size = displaySize(uri)
        val docType = DocumentType.from(name, safeMimeType(uri) ?: incoming.type)
        if (docType == DocumentType.UNKNOWN) {
            Toast.makeText(this, R.string.file_type_unsupported, Toast.LENGTH_SHORT).show()
            return null
        }
        store.add(RecentFile(uri.toString(), name, docType.name.lowercase(Locale.US), size, System.currentTimeMillis()))
        return ActiveDocument(uri, name, docType)
    }

    private fun shareFile(uri: Uri, title: String) {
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
                type = safeMimeType(uri) ?: "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.share)))
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to share this file.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openWithAnotherApp(uri: Uri) {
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
                setDataAndType(uri, safeMimeType(uri) ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            Toast.makeText(this, "No compatible app was found.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openRateApp() {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
        try {
            startActivity(market)
        } catch (_: Exception) {
            try {
                startActivity(web)
            } catch (_: Exception) {
                Toast.makeText(this, R.string.rate_app_missing, Toast.LENGTH_SHORT).show()
            }
        }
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
}
