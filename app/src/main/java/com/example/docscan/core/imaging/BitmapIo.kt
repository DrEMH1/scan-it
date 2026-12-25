package com.example.docscan.core.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.InputStream
import kotlin.math.max

typealias StreamOpener = () -> InputStream?

fun Bitmap.toSoftwareArgb8888(): Bitmap =
    if (config == Bitmap.Config.ARGB_8888) this
    else copy(Bitmap.Config.ARGB_8888, false) ?: error("Could not convert bitmap to ARGB_8888")

fun Bitmap.saveJpeg(file: File, quality: Int) {
    file.outputStream().use { compress(Bitmap.CompressFormat.JPEG, quality, it) }
}

fun decodeOriented(context: Context, uri: Uri, maxDimension: Int): Bitmap =
    decodeOriented({ context.contentResolver.openInputStream(uri) }, maxDimension)

fun decodeOriented(open: StreamOpener, maxDimension: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unreadable image" }

    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxDimension)
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inMutable = false
    }
    val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Could not decode image")

    val orientation = open()?.use {
        ExifInterface(it).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } ?: ExifInterface.ORIENTATION_NORMAL

    return applyOrientation(decoded, orientation)
        .toSoftwareArgb8888()
        .scaledToMaxDimension(maxDimension)
}

private fun sampleSizeFor(width: Int, height: Int, maxDimension: Int): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= maxDimension) sample *= 2
    return sample
}

private fun applyOrientation(source: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postScale(-1f, 1f)
            matrix.postRotate(90f)
        }
        else -> return source
    }
    val rotated = Bitmap.createBitmap(
        source, 0, 0, source.width, source.height, matrix, true
    )
    if (rotated !== source) source.recycle()
    return rotated
}
