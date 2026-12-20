package com.quickdocviewer.util

object Html {
    fun escape(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    fun document(body: String, darkMode: Boolean? = null): String {
        val themeAttr = when (darkMode) {
            true -> " data-theme=\"dark\""
            false -> " data-theme=\"light\""
            null -> ""
        }
        return """
            <!doctype html>
            <html$themeAttr><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; style-src 'unsafe-inline';">
            <style>
              :root { color-scheme: light dark; }
              body { margin: 0; padding: 20px; color: #3b4d5e; background: #f0f3f5; font: 15px sans-serif; line-height: 1.65; }
              .page { max-width: 760px; margin: 0 auto; padding: 28px; background: #fff; box-shadow: 0 4px 16px rgba(20,40,55,.08); }
              .table-wrap { overflow-x: auto; -webkit-overflow-scrolling: touch; }
              table { width: 100%; border-collapse: collapse; margin: 16px 0; font-size: 13px; }
              td, th { padding: 8px 10px; border: 1px solid #dce4e9; text-align: left; vertical-align: top; }
              th { color: #365a73; background: #eef6fa; font-weight: 700; }
              img { max-width: 100%; height: auto; }
              pre { white-space: pre-wrap; word-wrap: break-word; font-family: monospace; font-size: 13px; margin: 0; }
              h2 { margin-top: 0; font-size: 18px; }
              .sheet-note { color: #80909d; font-size: 12px; margin: 10px 0; }
              @media (prefers-color-scheme: dark) {
                html:not([data-theme="light"]) body { color: #d9e3e9; background: #1c2a34; }
                html:not([data-theme="light"]) .page { background: #263844; box-shadow: none; }
                html:not([data-theme="light"]) td, html:not([data-theme="light"]) th { border-color: #405461; }
                html:not([data-theme="light"]) th { color: #c4e3f2; background: #304b5a; }
                html:not([data-theme="light"]) .sheet-note { color: #9dafbb; }
              }
              html[data-theme="dark"] body { color: #d9e3e9; background: #1c2a34; }
              html[data-theme="dark"] .page { background: #263844; box-shadow: none; }
              html[data-theme="dark"] td, html[data-theme="dark"] th { border-color: #405461; }
              html[data-theme="dark"] th { color: #c4e3f2; background: #304b5a; }
              html[data-theme="dark"] .sheet-note { color: #9dafbb; }
            </style></head><body><main class="page">$body</main></body></html>
        """.trimIndent()
    }

    fun applyTheme(html: String, darkMode: Boolean): String {
        val value = if (darkMode) "dark" else "light"
        return when {
            html.contains("<html>") -> html.replaceFirst("<html>", "<html data-theme=\"$value\">")
            html.contains("data-theme=\"") -> html.replaceFirst(Regex("data-theme=\"(light|dark)\""), "data-theme=\"$value\"")
            else -> html
        }
    }
}
