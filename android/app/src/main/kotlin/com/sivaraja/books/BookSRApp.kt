package com.sivaraja.books

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class BookSRApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
