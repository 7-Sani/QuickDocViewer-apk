package com.sani.docviewer.reader.data

import android.content.Context
import android.content.res.Configuration

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = values().firstOrNull { it.key == key } ?: SYSTEM
    }
}

object ThemePrefs {
    private const val PREFS_NAME = "quickdocviewer-settings"
    private const val KEY_THEME = "theme_mode"

    fun getMode(context: Context): ThemeMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_THEME, null)
        return ThemeMode.fromKey(raw)
    }

    fun setMode(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, mode.key)
            .apply()
    }

    fun isDarkMode(context: Context): Boolean {
        return when (getMode(context)) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }
}
