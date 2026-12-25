package com.example.docscan.ui.common

import androidx.compose.ui.geometry.Offset
import com.example.docscan.core.imaging.NormalizedPoint

data class FitRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    fun toPixel(p: NormalizedPoint): Offset =
        Offset(left + p.x * width, top + p.y * height)
}

fun fitRect(containerWidth: Float, containerHeight: Float, contentAspect: Float): FitRect {
    if (containerWidth <= 0f || containerHeight <= 0f || contentAspect <= 0f) {
        return FitRect(0f, 0f, 0f, 0f)
    }
    val containerAspect = containerWidth / containerHeight
    return if (contentAspect > containerAspect) {
        val h = containerWidth / contentAspect
        FitRect(0f, (containerHeight - h) / 2f, containerWidth, h)
    } else {
        val w = containerHeight * contentAspect
        FitRect((containerWidth - w) / 2f, 0f, w, containerHeight)
    }
}
