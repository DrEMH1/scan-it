package com.example.docscan.core.imaging

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min

class DocumentFilterEngine @Inject constructor() {

    suspend fun process(source: Bitmap, settings: FilterSettings): Bitmap =
        withContext(Dispatchers.Default) {
            OpenCvBootstrap.ensureLoaded()
            val software = source.toSoftwareArgb8888()

            Mat().useAndRelease { rgba ->
                Utils.bitmapToMat(software, rgba)
                Mat().useAndRelease { rgb ->
                    Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
                    applyFilter(rgb, settings.filter).useAndRelease { filtered ->
                        if (settings.isIdentityAdjustment) {
                            toBitmap(filtered)
                        } else {
                            adjustBrightnessContrast(filtered, settings.brightness, settings.contrast)
                                .useAndRelease { adjusted -> toBitmap(adjusted) }
                        }
                    }
                }
            }
        }

    private fun applyFilter(rgb: Mat, filter: ScanFilter): Mat = when (filter) {
        ScanFilter.ORIGINAL -> rgb.clone()
        ScanFilter.LIGHTEN -> lighten(rgb)
        ScanFilter.MAGIC_ENHANCE -> magicEnhance(rgb)
        ScanFilter.REMOVE_SHADOW -> removeShadow(rgb)
        ScanFilter.BLACK_WHITE -> blackAndWhite(rgb)
    }

    private fun lighten(rgb: Mat): Mat =
        Mat().also { rgb.convertTo(it, -1, 1.12, 26.0) }

    private fun magicEnhance(rgb: Mat): Mat =
        removeShadow(rgb).useAndRelease { flat ->
            Mat().useAndRelease { blurred ->
                Imgproc.GaussianBlur(flat, blurred, Size(0.0, 0.0), 2.0)
                Mat().useAndRelease { sharpened ->
                    Core.addWeighted(flat, 1.5, blurred, -0.5, 0.0, sharpened)
                    Mat().also { sharpened.convertTo(it, -1, 1.1, -12.0) }
                }
            }
        }

    private fun removeShadow(rgb: Mat): Mat {
        val channels = ArrayList<Mat>()
        Core.split(rgb, channels)
        val flattened = channels.map { flattenChannel(it) }
        channels.forEach { it.release() }

        return Mat().also { out ->
            Core.merge(flattened, out)
            flattened.forEach { it.release() }
        }
    }

    private fun blackAndWhite(rgb: Mat): Mat =
        Mat().useAndRelease { gray ->
            Imgproc.cvtColor(rgb, gray, Imgproc.COLOR_RGB2GRAY)
            flattenChannel(gray).useAndRelease { flat ->
                Mat().useAndRelease { binary ->
                    val blockSize = (max(rgb.cols(), rgb.rows()) / 40).coerceAtLeast(15) or 1
                    Imgproc.adaptiveThreshold(
                        flat, binary, 255.0,
                        Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                        Imgproc.THRESH_BINARY,
                        blockSize, 12.0
                    )
                    Mat().also { Imgproc.cvtColor(binary, it, Imgproc.COLOR_GRAY2RGB) }
                }
            }
        }

    private fun flattenChannel(channel: Mat): Mat {
        val scale = min(1.0, PROCESSING_DIM / max(channel.cols(), channel.rows()))

        return Mat().useAndRelease { small ->
            Imgproc.resize(channel, small, Size(), scale, scale, Imgproc.INTER_AREA)

            Mat().useAndRelease { closed ->
                val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(17.0, 17.0))
                Imgproc.morphologyEx(small, closed, Imgproc.MORPH_CLOSE, kernel)
                kernel.release()

                Mat().useAndRelease { blurred ->
                    Imgproc.GaussianBlur(closed, blurred, Size(0.0, 0.0), 7.0)

                    Mat().useAndRelease { background ->
                        Imgproc.resize(blurred, background, channel.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
                        Mat().also { Core.divide(channel, background, it, 255.0) }
                    }
                }
            }
        }
    }

    private fun adjustBrightnessContrast(rgb: Mat, brightness: Float, contrast: Float): Mat {
        val alpha = contrast.toDouble()
        val beta = 128.0 * (1.0 - alpha) + brightness
        return Mat().also { rgb.convertTo(it, -1, alpha, beta) }
    }

    private fun toBitmap(rgb: Mat): Bitmap {
        val bitmap = Bitmap.createBitmap(rgb.cols(), rgb.rows(), Bitmap.Config.ARGB_8888)
        Mat().useAndRelease { rgba ->
            Imgproc.cvtColor(rgb, rgba, Imgproc.COLOR_RGB2RGBA)
            Utils.matToBitmap(rgba, bitmap)
        }
        return bitmap
    }

    private companion object {
        const val PROCESSING_DIM = 400.0
    }
}
