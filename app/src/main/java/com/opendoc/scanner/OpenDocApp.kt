package com.opendoc.scanner

import android.app.Application
import com.opendoc.scanner.di.AppContainer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class OpenDocApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        container = AppContainer(this)
    }
}
