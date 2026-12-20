package com.sani.docviewer.reader

import android.app.Application

class QuickDocApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Intentionally minimal for <500ms cold startup; all stores and parsers init lazily.
    }
}
