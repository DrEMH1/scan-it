package com.example.docscan.ui.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.docscan.core.imaging.EdgeDetector
import com.example.docscan.core.imaging.FilterSettings
import com.example.docscan.core.imaging.PerspectiveWarper
import com.example.docscan.core.imaging.Quad
import com.example.docscan.core.imaging.ScanFilter
import com.example.docscan.core.imaging.decodeOriented
import com.example.docscan.core.imaging.saveJpeg
import com.example.docscan.core.imaging.toSoftwareArgb8888
import com.example.docscan.data.file.SourceStore
import com.example.docscan.data.session.ScanSessionRepository
import com.example.docscan.domain.model.ScanPage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class LiveDetection(val quad: Quad?, val aspect: Float)

@HiltViewModel
class CameraViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val edgeDetector: EdgeDetector,
    private val warper: PerspectiveWarper,
    private val session: ScanSessionRepository,
    private val sourceStore: SourceStore
) : ViewModel() {

    private val _detection = MutableStateFlow(LiveDetection(null, 0f))
    val detection: StateFlow<LiveDetection> = _detection.asStateFlow()

    private val _autoCropEnabled = MutableStateFlow(true)
    val autoCropEnabled: StateFlow<Boolean> = _autoCropEnabled.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    val pageCount: StateFlow<List<ScanPage>> = session.pages

    private val analyzing = AtomicBoolean(false)

    fun toggleAutoCrop() {
        _autoCropEnabled.value = !_autoCropEnabled.value
    }

    fun onFrame(frame: ImageProxy) {
        if (!analyzing.compareAndSet(false, true)) {
            frame.close()
            return
        }
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.Default) { frame.toUprightBitmap() }
                val quad = edgeDetector.detect(bitmap)
                _detection.value = LiveDetection(quad, bitmap.width.toFloat() / bitmap.height)
                bitmap.recycle()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Skip bad frame
            } finally {
                frame.close()
                analyzing.set(false)
            }
        }
    }

    /**
     * Captures a high-res photo.
     * - If Auto Crop is ON: automatically detects edges, warps the page, adds to session
     *   with MAGIC_ENHANCE ready, and navigates straight to the filter screen.
     * - If Auto Crop is OFF (or detection fails): opens the manual Crop editor.
     */
    fun capture(
        imageCapture: ImageCapture,
        onAutoCropped: (pageId: String) -> Unit,
        onOpenManualCrop: (Uri) -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (_isProcessing.value) return
        _isProcessing.value = true

        val file = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    val capturedUri = Uri.fromFile(file)
                    if (!_autoCropEnabled.value) {
                        _isProcessing.value = false
                        onOpenManualCrop(capturedUri)
                        return
                    }
                    viewModelScope.launch {
                        try {
                            val autoPage = withContext(Dispatchers.IO) {
                                tryAutoCrop(capturedUri)
                            }
                            _isProcessing.value = false
                            if (autoPage != null) {
                                session.addPage(autoPage)
                                onAutoCropped(autoPage.id)
                            } else {
                                onOpenManualCrop(capturedUri)
                            }
                        } catch (_: Exception) {
                            _isProcessing.value = false
                            onOpenManualCrop(capturedUri)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    _isProcessing.value = false
                    onFailure(exception.message ?: "Capture failed")
                }
            }
        )
    }

    private suspend fun tryAutoCrop(uri: Uri): ScanPage? {
        val full = decodeOriented(context, uri, WORKING_DIM)
        val detected = try {
            edgeDetector.detect(full)
        } catch (_: Exception) {
            null
        }
        if (detected == null) {
            full.recycle()
            return null
        }
        val sourcePath = sourceStore.retain(uri)
        val warped = try {
            warper.warp(full, detected)
        } finally {
            full.recycle()
        }
        val croppedPath = try {
            val pagesDir = File(context.filesDir, "pages").apply { mkdirs() }
            val outFile = File(pagesDir, "${UUID.randomUUID()}.jpg")
            warped.saveJpeg(outFile, JPEG_QUALITY)
            outFile.absolutePath
        } finally {
            warped.recycle()
        }
        return ScanPage(
            sourcePath = sourcePath,
            quad = detected,
            croppedPath = croppedPath,
            filter = FilterSettings(filter = ScanFilter.MAGIC_ENHANCE)
        )
    }

    private fun ImageProxy.toUprightBitmap(): Bitmap {
        val raw = toBitmap().toSoftwareArgb8888()
        val rotation = imageInfo.rotationDegrees
        if (rotation == 0) return raw
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    private companion object {
        const val WORKING_DIM = 3000
        const val JPEG_QUALITY = 92
    }
}
