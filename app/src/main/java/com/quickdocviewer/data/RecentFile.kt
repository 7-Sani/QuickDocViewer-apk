package com.quickdocviewer.data

data class RecentFile(
    val uri: String,
    val name: String,
    val type: String,
    val sizeBytes: Long,
    val openedAt: Long,
    val starred: Boolean = false
)
