package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri

interface DocumentParser {
    fun parse(resolver: ContentResolver, uri: Uri, title: String): ParsedDocument

    fun parse(resolver: ContentResolver, uri: Uri, title: String, type: DocumentType): ParsedDocument {
        return parse(resolver, uri, title)
    }
}
