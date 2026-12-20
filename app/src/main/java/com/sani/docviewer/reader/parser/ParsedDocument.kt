package com.sani.docviewer.reader.parser

data class NamedSection(
    val name: String,
    val html: String
)

data class ParsedDocument(
    val title: String,
    val type: DocumentType,
    val text: String = "",
    val html: String? = null,
    val sections: List<NamedSection> = emptyList()
)

class DocumentParserException(message: String, cause: Throwable? = null) : Exception(message, cause)
