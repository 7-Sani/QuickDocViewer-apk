package com.quickdocviewer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class RecentFilesStore(context: Context) {
    private val preferences = context.getSharedPreferences("recent-files", Context.MODE_PRIVATE)

    fun list(): List<RecentFile> {
        val raw = preferences.getString(KEY, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        val parsed = if (raw.trimStart().startsWith("[")) {
            decodeJson(raw)
        } else {
            raw.lineSequence().mapNotNull(::decodeLegacy).toList()
        }
        return parsed.sortedByDescending { it.openedAt }
    }

    fun add(file: RecentFile) {
        val updated = list().filterNot { it.uri == file.uri }.toMutableList()
        updated.add(0, file)
        save(updated.take(MAX_ITEMS))
    }

    fun remove(uri: String) {
        val updated = list().filterNot { it.uri == uri }
        save(updated)
    }

    private fun save(files: List<RecentFile>) {
        val array = JSONArray()
        for (file in files) {
            array.put(
                JSONObject()
                    .put("uri", file.uri)
                    .put("name", file.name)
                    .put("type", file.type)
                    .put("sizeBytes", file.sizeBytes)
                    .put("openedAt", file.openedAt)
            )
        }
        preferences.edit().putString(KEY, array.toString()).apply()
    }

    private fun decodeJson(raw: String): List<RecentFile> {
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    val uri = obj.optString("uri")
                    if (uri.isBlank()) continue
                    add(
                        RecentFile(
                            uri = uri,
                            name = obj.optString("name", "Document"),
                            type = obj.optString("type", "txt"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            openedAt = obj.optLong("openedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeLegacy(value: String): RecentFile? {
        val parts = value.split(LEGACY_DELIMITER)
        if (parts.size != 5) return null
        return parts[0].takeIf { it.isNotBlank() }?.let {
            RecentFile(
                uri = it,
                name = parts[1],
                type = parts[2],
                sizeBytes = parts[3].toLongOrNull() ?: 0L,
                openedAt = parts[4].toLongOrNull() ?: 0L
            )
        }
    }

    private companion object {
        const val KEY = "files"
        const val MAX_ITEMS = 20
        const val LEGACY_DELIMITER = "\u001F"
    }
}
