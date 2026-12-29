package com.example

import android.app.Application
import com.example.core.ConsentAndAdsManager
import com.example.core.DevicePdfScanner
import com.example.core.NetworkMonitor
import com.example.core.PdfEngine
import com.example.core.ThumbnailCache
import com.example.data.AliPdfDatabase
import com.example.data.AppPreferences
import com.example.data.DocumentRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(application: Application) {
    val database: AliPdfDatabase = AliPdfDatabase.getInstance(application)
    val repository: DocumentRepository = DocumentRepository(application, database.documentDao())
    val preferences: AppPreferences = AppPreferences(application)
    val pdfScanner: DevicePdfScanner = DevicePdfScanner(application)
    val thumbnailCache: ThumbnailCache = ThumbnailCache(application)
    val consentAndAdsManager: ConsentAndAdsManager = ConsentAndAdsManager(application)
    val networkMonitor: NetworkMonitor = NetworkMonitor(application)
}

class AliPdfApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Delete any leftover decrypted temp files and PdfBox scratch files on every app start
        PdfEngine.purgeTempDirs(this)
        // Initialize PdfBox-Android resources
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
        container = AppContainer(this)
    }
}
