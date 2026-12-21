package com.sivaraja.books

import android.app.Application
import com.sivaraja.books.service.BackgroundScanService
import com.sivaraja.books.service.TranslationService
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BookSRApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        BackgroundScanService.ensureWeeklyScheduled(applicationContext)
        appScope.launch {
            runCatching {
                TranslationService.instance.ensureBundledModelInstalled(applicationContext)
            }
        }
    }
}
