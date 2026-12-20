package com.sani.docviewer.reader.parser

import android.webkit.MimeTypeMap

enum class DocumentType {
    PDF,
    DOCX,
    DOC,
    XLSX,
    XLS,
    CSV,
    TXT,
    UNKNOWN;

    companion object {
        fun from(name: String, mimeType: String?): DocumentType {
            val extension = name.substringAfterLast('.', "").lowercase()
            return when {
                extension == "pdf" || mimeType == "application/pdf" -> PDF
                extension == "docx" || mimeType == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> DOCX
                extension == "doc" || mimeType == "application/msword" -> DOC
                extension == "xlsx" || mimeType == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> XLSX
                extension == "xls" || mimeType == "application/vnd.ms-excel" -> XLS
                extension == "csv" ||
                    mimeType == "text/csv" ||
                    mimeType == "text/comma-separated-values" ||
                    mimeType == "application/csv" -> CSV
                extension == "txt" || mimeType == "text/plain" -> TXT
                else -> MimeTypeMap.getSingleton()?.getExtensionFromMimeType(mimeType.orEmpty())?.let { from("file.$it", null) } ?: UNKNOWN
            }
        }
    }
}
