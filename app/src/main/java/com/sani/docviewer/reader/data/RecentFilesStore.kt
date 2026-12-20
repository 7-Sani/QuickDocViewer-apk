package com.sani.docviewer.reader.data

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
        return sortFiles(parsed)
    }

    fun add(file: RecentFile) {
        val current = list()
        val existing = current.firstOrNull { it.uri == file.uri }
        val merged = file.copy(starred = existing?.starred ?: file.starred)
        val updated = current.filterNot { it.uri == file.uri }.toMutableList()
        updated.add(0, merged)
        save(sortFiles(updated).take(MAX_ITEMS))
    }

    fun toggleStar(uri: String): Boolean {
        var newState = false
        val updated = list().map { item ->
            if (item.uri == uri) {
                newState = !item.starred
                item.copy(starred = newState)
            } else {
                item
            }
        }
        save(sortFiles(updated))
        return newState
    }

    fun remove(uri: String) {
        save(list().filterNot { it.uri == uri })
    }

    fun restore(file: RecentFile) {
        val updated = list().filterNot { it.uri == file.uri }.toMutableList()
        updated.add(file)
        save(sortFiles(updated).take(MAX_ITEMS))
    }

    fun clear() {
        preferences.edit().remove(KEY).apply()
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
                    .put("starred", file.starred)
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
                            openedAt = obj.optLong("openedAt", 0L),
                            starred = obj.optBoolean("starred", false)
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
                openedAt = parts[4].toLongOrNull() ?: 0L,
                starred = false
            )
        }
    }

    companion object {
        private const val KEY = "files"
        private const val MAX_ITEMS = 20
        private const val LEGACY_DELIMITER = "\u001F"

        internal fun sortFiles(files: List<RecentFile>): List<RecentFile> {
            return files.sortedWith(
                compareByDescending<RecentFile> { it.starred }
                    .thenByDescending { it.openedAt }
            )
        }

        internal fun filterByName(files: List<RecentFile>, query: String): List<RecentFile> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return files
            return files.filter { it.name.contains(trimmed, ignoreCase = true) }
        }
    }
}
