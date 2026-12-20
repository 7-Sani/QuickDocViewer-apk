package com.sani.docviewer.reader.util

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream

object Content {
    const val MAX_TEXT_BYTES = 10 * 1024 * 1024
    const val MAX_ARCHIVE_BYTES = 30 * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 1000

    fun readLimited(resolver: ContentResolver, uri: Uri, limit: Int): ByteArray {
        val input = resolver.openInputStream(uri) ?: error("Unable to open this file.")
        return input.use { stream -> readLimited(stream, limit) }
    }

    fun readLimited(input: InputStream, limit: Int): ByteArray {
        if (limit < 0) throw IllegalArgumentException("This file is too large for a safe preview.")
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw IllegalArgumentException("This file is too large for a safe preview.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}
