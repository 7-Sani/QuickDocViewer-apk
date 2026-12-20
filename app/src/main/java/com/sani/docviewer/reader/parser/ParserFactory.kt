package com.sani.docviewer.reader.parser

import android.content.ContentResolver
import android.net.Uri

object ParserFactory {
    fun parse(resolver: ContentResolver, uri: Uri, title: String, type: DocumentType): ParsedDocument {
        return when (type) {
            DocumentType.TXT, DocumentType.CSV -> TextParser().parse(resolver, uri, title, type)
            DocumentType.DOCX -> DocxParser().parse(resolver, uri, title, type)
            DocumentType.XLSX -> XlsxParser().parse(resolver, uri, title, type)
            DocumentType.DOC, DocumentType.XLS -> LegacyParser().parse(resolver, uri, title, type)
            DocumentType.PDF, DocumentType.UNKNOWN -> throw DocumentParserException("This file type is not supported by the offline viewer.")
        }
    }
}
