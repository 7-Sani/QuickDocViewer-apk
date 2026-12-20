package com.sani.docviewer.reader.util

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
              * { box-sizing: border-box; }
              body {
                margin: 0;
                padding: 72px 16px 96px 16px;
                color: #1C1C1E;
                background: #F2F2F7;
                font: 15px/1.62 -apple-system, "SF Pro Text", Roboto, system-ui, sans-serif;
                -webkit-font-smoothing: antialiased;
              }
              .page {
                max-width: 760px;
                margin: 0 auto;
                padding: 24px 20px;
                background: #FFFFFF;
                border-radius: 16px;
                box-shadow: 0 1px 3px rgba(0,0,0,.04);
              }
              p { margin: 0 0 12px 0; }
              p:last-child { margin-bottom: 0; }
              h2 { margin: 0 0 14px 0; font-size: 18px; font-weight: 600; letter-spacing: -0.01em; }
              .table-wrap {
                overflow-x: auto;
                -webkit-overflow-scrolling: touch;
                border-radius: 12px;
                border: 0.5px solid rgba(0,0,0,.10);
                margin: 12px 0;
              }
              table {
                width: 100%;
                border-collapse: separate;
                border-spacing: 0;
                margin: 0;
                font-size: 13px;
                line-height: 1.45;
              }
              th, td {
                padding: 9px 12px;
                border-right: 0.5px solid rgba(0,0,0,.08);
                border-bottom: 0.5px solid rgba(0,0,0,.08);
                text-align: left;
                vertical-align: top;
                white-space: nowrap;
              }
              th:last-child, td:last-child { border-right: none; }
              tbody tr:last-child td { border-bottom: none; }
              thead th {
                position: sticky;
                top: 0;
                z-index: 2;
                color: #0A84FF;
                background: #F2F2F7;
                font-weight: 600;
              }
              img { max-width: 100%; height: auto; border-radius: 10px; margin: 8px 0; }
              pre {
                white-space: pre-wrap;
                word-wrap: break-word;
                font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
                font-size: 13px;
                line-height: 1.55;
                margin: 0;
              }
              .sheet-note {
                color: #8E8E93;
                font-size: 12px;
                margin: 0 0 10px 0;
              }
              @media (prefers-color-scheme: dark) {
                html:not([data-theme="light"]) body { color: #F2F2F7; background: #000000; }
                html:not([data-theme="light"]) .page { background: #1C1C1E; box-shadow: none; }
                html:not([data-theme="light"]) .table-wrap { border-color: rgba(255,255,255,.12); }
                html:not([data-theme="light"]) th, html:not([data-theme="light"]) td { border-color: rgba(255,255,255,.09); }
                html:not([data-theme="light"]) thead th { color: #64D2FF; background: #2C2C2E; }
                html:not([data-theme="light"]) .sheet-note { color: #8E8E93; }
              }
              html[data-theme="dark"] body { color: #F2F2F7; background: #000000; }
              html[data-theme="dark"] .page { background: #1C1C1E; box-shadow: none; }
              html[data-theme="dark"] .table-wrap { border-color: rgba(255,255,255,.12); }
              html[data-theme="dark"] th, html[data-theme="dark"] td { border-color: rgba(255,255,255,.09); }
              html[data-theme="dark"] thead th { color: #64D2FF; background: #2C2C2E; }
              html[data-theme="dark"] .sheet-note { color: #8E8E93; }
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
