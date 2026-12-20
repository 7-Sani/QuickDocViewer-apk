package com.sani.docviewer.reader.data

data class RecentFile(
    val uri: String,
    val name: String,
    val type: String,
    val sizeBytes: Long,
    val openedAt: Long,
    val starred: Boolean = false
)
