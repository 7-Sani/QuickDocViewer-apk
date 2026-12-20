package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri
import com.sani.docviewer.reader.util.Content
import com.sani.docviewer.reader.util.Html
import kotlin.math.max

class LegacyParser : DocumentParser {
    override fun parse(resolver: ContentResolver, uri: Uri, title: String): ParsedDocument {
        val inferredType = if (title.endsWith(".xls", true)) DocumentType.XLS else DocumentType.DOC
        return parse(resolver, uri, title, inferredType)
    }

    override fun parse(resolver: ContentResolver, uri: Uri, title: String, type: DocumentType): ParsedDocument {
        return try {
            val bytes = Content.readLimited(resolver, uri, Content.MAX_TEXT_BYTES)
            parseBytes(bytes, title, type)
        } catch (error: DocumentParserException) {
            throw error
        } catch (error: IllegalArgumentException) {
            throw DocumentParserException("This legacy file is too large for a safe preview.", error)
        } catch (error: Exception) {
            throw DocumentParserException("This legacy file could not be opened. Try another app.", error)
        }
    }

    internal fun parseBytes(bytes: ByteArray, title: String, type: DocumentType): ParsedDocument {
        val text = extractText(bytes)
        if (text.isBlank()) throw DocumentParserException("This legacy file does not contain readable text.")
        val resolvedType = when (type) {
            DocumentType.XLS, DocumentType.DOC -> type
            else -> if (title.endsWith(".xls", true)) DocumentType.XLS else DocumentType.DOC
        }
        return ParsedDocument(
            title,
            resolvedType,
            text = text,
            html = Html.document("<h2>${Html.escape(title)}</h2><pre>${Html.escape(text)}</pre>")
        )
    }

    private fun extractText(bytes: ByteArray): String {
        val candidates = listOf(
            String(bytes, Charsets.UTF_8),
            String(bytes, Charsets.UTF_16LE)
        ).map(::normalizeReadable)
        return candidates.maxByOrNull(::score).orEmpty()
    }

    private fun normalizeReadable(raw: String): String {
        val cleaned = StringBuilder(raw.length.coerceAtMost(MAX_PREVIEW_CHARS))
        for (character in raw) {
            if (cleaned.length >= MAX_PREVIEW_CHARS) break
            when {
                character == '\r' -> cleaned.append('\n')
                character == '\n' || character == '\t' || character.code in 32..126 -> cleaned.append(character)
                else -> cleaned.append(' ')
            }
        }
        return cleaned.toString()
            .lineSequence()
            .map { line -> line.replace(HORIZONTAL_SPACES, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun score(value: String): Int {
        val wordChars = value.count { it.isLetterOrDigit() }
        val junkChars = value.count { it == '?' || it == '\uFFFD' }
        val spacedSingleChars = SPACED_SINGLES.findAll(value).sumOf { it.value.count(Char::isLetterOrDigit) }
        return max(0, wordChars - junkChars * 2 - spacedSingleChars * 2)
    }

    private companion object {
        const val MAX_PREVIEW_CHARS = 500_000
        val HORIZONTAL_SPACES = Regex("[ \\t]+")
        val SPACED_SINGLES = Regex("\\b[A-Za-z0-9](?: [A-Za-z0-9]){2,}\\b")
    }
}
