package com.example.docscan.core.imaging

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.roundToInt

fun Bitmap.scaledToMaxDimension(maxDimension: Int): Bitmap {
    val largest = max(width, height)
    if (largest <= maxDimension) return this
    val ratio = maxDimension.toFloat() / largest
    return Bitmap.createScaledBitmap(
        this,
        (width * ratio).roundToInt(),
        (height * ratio).roundToInt(),
        true
    )
}
