package com.example.docscan.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max

class EdgeDetector @Inject constructor() {

    /**
     * Multi-pass document edge detector:
     * 1) Gaussian blur + Canny edges + morphology close/dilate
     * 2) Otsu threshold fallback (catches white paper on low-contrast/textured desks)
     */
    suspend fun detect(source: Bitmap): Quad? = withContext(Dispatchers.Default) {
        OpenCvBootstrap.ensureLoaded()
        val working = source.toSoftwareArgb8888().scaledToMaxDimension(DETECTION_DIM)

        Mat().useAndRelease { rgba ->
            Utils.bitmapToMat(working, rgba)
            Mat().useAndRelease { gray ->
                Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
                val firstPass = detectWithCanny(gray)
                firstPass ?: detectWithOtsu(gray)
            }
        }
    }

    private fun detectWithCanny(gray: Mat): Quad? =
        Mat().useAndRelease { blurred ->
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Mat().useAndRelease { edges ->
                Imgproc.Canny(blurred, edges, 50.0, 150.0)
                val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
                Mat().useAndRelease { closed ->
                    try {
                        Imgproc.morphologyEx(edges, closed, Imgproc.MORPH_CLOSE, kernel)
                        Imgproc.dilate(closed, closed, kernel)
                    } finally {
                        kernel.release()
                    }
                    findBestQuad(closed, gray.cols(), gray.rows())
                }
            }
        }

    private fun detectWithOtsu(gray: Mat): Quad? =
        Mat().useAndRelease { blurred ->
            Imgproc.GaussianBlur(gray, blurred, Size(7.0, 7.0), 0.0)
            Mat().useAndRelease { binary ->
                Imgproc.threshold(
                    blurred, binary, 0.0, 255.0,
                    Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU
                )
                val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0))
                Mat().useAndRelease { cleaned ->
                    try {
                        Imgproc.morphologyEx(binary, cleaned, Imgproc.MORPH_OPEN, kernel)
                        Imgproc.morphologyEx(cleaned, cleaned, Imgproc.MORPH_CLOSE, kernel)
                    } finally {
                        kernel.release()
                    }
                    findBestQuad(cleaned, gray.cols(), gray.rows())
                }
            }
        }

    private fun findBestQuad(mask: Mat, width: Int, height: Int): Quad? {
        val totalArea = (width * height).toDouble()
        val minArea = totalArea * MIN_AREA_RATIO
        val maxArea = totalArea * MAX_AREA_RATIO

        val contours = ArrayList<MatOfPoint>()
        try {
            Mat().useAndRelease { hierarchy ->
                Imgproc.findContours(
                    mask, contours, hierarchy,
                    Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE
                )
            }

            var bestPoints: Array<Point>? = null
            var bestScore = 0.0

            for (contour in contours) {
                val area = Imgproc.contourArea(contour)
                if (area < minArea || area > maxArea) continue

                val curve = MatOfPoint2f(*contour.toArray())
                val approx = MatOfPoint2f()
                try {
                    val perimeter = Imgproc.arcLength(curve, true)
                    Imgproc.approxPolyDP(curve, approx, 0.025 * perimeter, true)
                    if (approx.rows() == 4 && isConvex(approx)) {
                        val pts = approx.toArray()
                        val ordered = orderPoints(pts)
                        if (hasReasonableAngles(ordered)) {
                            val score = area / totalArea
                            if (score > bestScore) {
                                bestScore = score
                                bestPoints = ordered
                            }
                        }
                    }
                } finally {
                    curve.release()
                    approx.release()
                }
            }

            val points = bestPoints ?: return null
            return Quad(
                points.map {
                    NormalizedPoint(
                        x = (it.x / width).toFloat().coerceIn(0f, 1f),
                        y = (it.y / height).toFloat().coerceIn(0f, 1f)
                    )
                }
            )
        } finally {
            contours.forEach { it.release() }
        }
    }

    private fun orderPoints(pts: Array<Point>): Array<Point> {
        val tl = pts.minBy { it.x + it.y }
        val br = pts.maxBy { it.x + it.y }
        val tr = pts.minBy { it.y - it.x }
        val bl = pts.maxBy { it.y - it.x }
        return arrayOf(tl, tr, br, bl)
    }

    private fun hasReasonableAngles(pts: Array<Point>): Boolean {
        for (i in 0 until 4) {
            val prev = pts[(i + 3) % 4]
            val curr = pts[i]
            val next = pts[(i + 1) % 4]
            val cos = angleCos(prev, curr, next)
            if (abs(cos) > MAX_ANGLE_COS) return false
        }
        return true
    }

    private fun angleCos(a: Point, b: Point, c: Point): Double {
        val dx1 = a.x - b.x
        val dy1 = a.y - b.y
        val dx2 = c.x - b.x
        val dy2 = c.y - b.y
        val denom = max(1e-6, hypot(dx1, dy1) * hypot(dx2, dy2))
        return (dx1 * dx2 + dy1 * dy2) / denom
    }

    private fun isConvex(approx: MatOfPoint2f): Boolean {
        val asInt = MatOfPoint(*approx.toArray())
        return try {
            Imgproc.isContourConvex(asInt)
        } finally {
            asInt.release()
        }
    }

    private companion object {
        const val DETECTION_DIM = 640
        const val MIN_AREA_RATIO = 0.12
        const val MAX_AREA_RATIO = 0.98
        // Allows perspective tilt while rejecting super skinny triangles/slivers
        const val MAX_ANGLE_COS = 0.75
    }
}
