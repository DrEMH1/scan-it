package com.example.docscan.core.imaging

import org.opencv.android.OpenCVLoader

object OpenCvBootstrap {
    private val loaded: Boolean by lazy { OpenCVLoader.initLocal() }

    fun ensureLoaded() {
        check(loaded) { "OpenCV native libraries failed to load" }
    }
}
