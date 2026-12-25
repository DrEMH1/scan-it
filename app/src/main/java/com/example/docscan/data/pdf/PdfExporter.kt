package com.example.docscan.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.docscan.core.imaging.DocumentFilterEngine
import com.example.docscan.core.imaging.toSoftwareArgb8888
import com.example.docscan.domain.model.PageSizeOption
import com.example.docscan.domain.model.PdfOptions
import com.example.docscan.domain.model.ScanPage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.roundToInt

@Singleton
class PdfExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: DocumentFilterEngine
) {
    private val dir: File get() = File(context.filesDir, "pdfs").apply { mkdirs() }

    suspend fun export(documentId: String, pages: List<ScanPage>, options: PdfOptions): String =
        withContext(Dispatchers.IO) {
            require(pages.isNotEmpty()) { "Cannot export an empty document" }

            val target = File(dir, "$documentId.pdf")
            val temp = File(dir, "$documentId.tmp")
            val pdf = PdfDocument()
            try {
                pages.forEachIndexed { index, page ->
                    renderPage(pdf, index + 1, page, options)
                }
                FileOutputStream(temp).use { pdf.writeTo(it) }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                target.absolutePath
            } catch (e: Exception) {
                temp.delete()
                throw e
            } finally {
                pdf.close()
            }
        }

    private suspend fun renderPage(
        pdf: PdfDocument,
        pageNumber: Int,
        page: ScanPage,
        options: PdfOptions
    ) {
        val source = BitmapFactory.decodeFile(
            page.croppedPath,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        )?.toSoftwareArgb8888() ?: error("Cannot read page ${page.croppedPath}")

        val filtered = try {
            engine.process(source, page.filter)
        } finally {
            source.recycle()
        }
        val oriented = rotate(filtered, page.rotationQuarterTurns)
        if (oriented !== filtered) filtered.recycle()

        val pixelW = oriented.width
        val pixelH = oriented.height
        val (pageW, pageH) = when (options.pageSize) {
            PageSizeOption.A4 -> 595 to 842
            PageSizeOption.LETTER -> 612 to 792
            PageSizeOption.FIT_TO_IMAGE -> (pixelW * POINTS_PER_INCH / SOURCE_DPI).roundToInt() to
                (pixelH * POINTS_PER_INCH / SOURCE_DPI).roundToInt()
        }

        val embedded = downsample(oriented, options.quality.scale)
        if (embedded !== oriented) oriented.recycle()

        val info = PdfDocument.PageInfo.Builder(
            pageW.coerceAtLeast(1),
            pageH.coerceAtLeast(1),
            pageNumber
        ).create()
        val pdfPage = pdf.startPage(info)
        try {
            val canvas = pdfPage.canvas
            canvas.drawColor(Color.WHITE)
            val dest = if (options.pageSize == PageSizeOption.FIT_TO_IMAGE) {
                RectF(0f, 0f, pageW.toFloat(), pageH.toFloat())
            } else {
                fitInside(pageW.toFloat(), pageH.toFloat(), embedded.width.toFloat(), embedded.height.toFloat())
            }
            canvas.drawBitmap(embedded, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
        } finally {
            pdf.finishPage(pdfPage)
            embedded.recycle()
        }
    }

    private fun rotate(bitmap: Bitmap, quarterTurns: Int): Bitmap {
        val turns = ((quarterTurns % 4) + 4) % 4
        if (turns == 0) return bitmap
        val matrix = Matrix().apply { postRotate(turns * 90f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun downsample(bitmap: Bitmap, scale: Float): Bitmap {
        if (scale >= 1f) return bitmap
        val w = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun fitInside(pageW: Float, pageH: Float, contentW: Float, contentH: Float): RectF {
        val scale = min(pageW / contentW, pageH / contentH)
        val w = contentW * scale
        val h = contentH * scale
        val left = (pageW - w) / 2f
        val top = (pageH - h) / 2f
        return RectF(left, top, left + w, top + h)
    }

    private companion object {
        const val POINTS_PER_INCH = 72f
        const val SOURCE_DPI = 300f
    }
}
