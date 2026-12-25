package com.example.docscan.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PerspectiveWarper @Inject constructor() {

    suspend fun warp(
        source: Bitmap,
        quad: Quad,
        maxOutputDimension: Int = MAX_OUTPUT_DIM
    ): Bitmap = withContext(Dispatchers.Default) {
        OpenCvBootstrap.ensureLoaded()
        val software = source.toSoftwareArgb8888()
        val w = software.width.toFloat()
        val h = software.height.toFloat()

        val src = quad.corners.map { Point((it.x * w).toDouble(), (it.y * h).toDouble()) }
        val (tl, tr, br, bl) = src

        val naturalW = max(dist(tl, tr), dist(bl, br))
        val naturalH = max(dist(tl, bl), dist(tr, br))
        val scale = min(1.0, maxOutputDimension / max(naturalW, naturalH))
        val outW = max(1, (naturalW * scale).roundToInt())
        val outH = max(1, (naturalH * scale).roundToInt())

        val srcPts = MatOfPoint2f(tl, tr, br, bl)
        val dstPts = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(outW - 1.0, 0.0),
            Point(outW - 1.0, outH - 1.0),
            Point(0.0, outH - 1.0)
        )
        val transform = Imgproc.getPerspectiveTransform(srcPts, dstPts)

        try {
            Mat().useAndRelease { rgba ->
                Utils.bitmapToMat(software, rgba)
                Mat().useAndRelease { warped ->
                    Imgproc.warpPerspective(
                        rgba, warped, transform,
                        Size(outW.toDouble(), outH.toDouble()),
                        Imgproc.INTER_LINEAR
                    )
                    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    Utils.matToBitmap(warped, out)
                    out
                }
            }
        } finally {
            srcPts.release()
            dstPts.release()
            transform.release()
        }
    }

    private fun dist(a: Point, b: Point): Double = hypot(a.x - b.x, a.y - b.y)

    private companion object {
        const val MAX_OUTPUT_DIM = 2480
    }
}
