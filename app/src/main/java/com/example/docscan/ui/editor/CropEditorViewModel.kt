package com.example.docscan.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.docscan.core.imaging.EdgeDetector
import com.example.docscan.core.imaging.NormalizedPoint
import com.example.docscan.core.imaging.PerspectiveWarper
import com.example.docscan.core.imaging.Quad
import com.example.docscan.core.imaging.decodeOriented
import com.example.docscan.core.imaging.saveJpeg
import com.example.docscan.data.file.SourceStore
import com.example.docscan.data.session.ScanSessionRepository
import com.example.docscan.domain.model.ScanPage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class CropUiState(
    val preview: Bitmap? = null,
    val quad: Quad? = null,
    val isDetecting: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class CropEditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val edgeDetector: EdgeDetector,
    private val warper: PerspectiveWarper,
    private val session: ScanSessionRepository,
    private val sourceStore: SourceStore
) : ViewModel() {

    private val sourceUri: Uri =
        Uri.parse(checkNotNull(savedStateHandle.get<String>("sourceUri")))

    /** Non-empty when re-cropping an existing page in the session. */
    private val existingPageId: String = savedStateHandle.get<String>("pageId").orEmpty()

    private val _state = MutableStateFlow(CropUiState())
    val state: StateFlow<CropUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) {
                    decodeOriented(context, sourceUri, PREVIEW_DIM)
                }
                val existing = session.pages.value.firstOrNull { it.id == existingPageId }
                _state.update {
                    it.copy(
                        preview = preview,
                        quad = existing?.quad ?: Quad.inset()
                    )
                }
                if (existing == null) autoDetect()
            } catch (e: Exception) {
                _state.update { it.copy(error = "Could not open this image.") }
            }
        }
    }

    fun autoDetect() {
        val preview = _state.value.preview ?: return
        viewModelScope.launch {
            _state.update { it.copy(isDetecting = true) }
            val detected = runCatching { edgeDetector.detect(preview) }.getOrNull()
            _state.update { it.copy(isDetecting = false, quad = detected ?: Quad.inset()) }
        }
    }

    fun resetCrop() {
        _state.update { it.copy(quad = Quad.inset()) }
    }

    fun moveCorner(index: Int, delta: NormalizedPoint) {
        _state.update { current ->
            val quad = current.quad ?: return@update current
            val corner = quad.corners[index]
            val moved = NormalizedPoint(
                x = (corner.x + delta.x).coerceIn(0f, 1f),
                y = (corner.y + delta.y).coerceIn(0f, 1f)
            )
            current.copy(quad = quad.moved(index, moved))
        }
    }

    fun confirmCrop(onSaved: (pageId: String) -> Unit) {
        val quad = _state.value.quad ?: return
        if (_state.value.isSaving) return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                val pageId = withContext(Dispatchers.IO) {
                    val existing = session.pages.value.firstOrNull { it.id == existingPageId }
                    if (existing != null) {
                        val newCropped = cropToFile(Uri.fromFile(File(existing.sourcePath)), quad)
                        session.replacePage(existing.copy(quad = quad, croppedPath = newCropped))
                        existing.id
                    } else {
                        val sourcePath = sourceStore.retain(sourceUri)
                        val croppedPath = cropToFile(Uri.fromFile(File(sourcePath)), quad)
                        val newPage = ScanPage(
                            sourcePath = sourcePath,
                            quad = quad,
                            croppedPath = croppedPath
                        )
                        session.addPage(newPage)
                        newPage.id
                    }
                }
                _state.update { it.copy(isSaving = false) }
                onSaved(pageId)
            } catch (e: Exception) {
                _state.update { it.copy(isSaving = false, error = "Could not crop this page.") }
            }
        }
    }

    private suspend fun cropToFile(source: Uri, quad: Quad): String {
        val full = decodeOriented(context, source, WORKING_DIM)
        val warped = try {
            warper.warp(full, quad)
        } finally {
            full.recycle()
        }
        try {
            val file = File(pagesDir(), "${UUID.randomUUID()}.jpg")
            warped.saveJpeg(file, JPEG_QUALITY)
            return file.absolutePath
        } finally {
            warped.recycle()
        }
    }

    private fun pagesDir(): File = File(context.filesDir, "pages").apply { mkdirs() }

    override fun onCleared() {
        val preview = _state.value.preview
        if (preview != null && !preview.isRecycled) preview.recycle()
        _state.update { it.copy(preview = null) }
        super.onCleared()
    }

    private companion object {
        const val PREVIEW_DIM = 1280
        const val WORKING_DIM = 3000
        const val JPEG_QUALITY = 92
    }
}
