package com.example.docscan.core.imaging

import org.opencv.core.Mat

internal inline fun <R> Mat.useAndRelease(block: (Mat) -> R): R =
    try {
        block(this)
    } finally {
        release()
    }
