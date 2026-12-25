package com.example.docscan.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.docscan.core.imaging.DocumentFilterEngine
import com.example.docscan.core.imaging.FilterSettings
import com.example.docscan.core.imaging.ScanFilter
import com.example.docscan.core.imaging.scaledToMaxDimension
import com.example.docscan.core.imaging.toSoftwareArgb8888
import com.example.docscan.data.session.ScanSessionRepository
import com.example.docscan.domain.model.ScanPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class FilterUiState(
    val page: ScanPage? = null,
    val settings: FilterSettings = FilterSettings(),
    val preview: Bitmap? = null,
    val isRendering: Boolean = false,
    val applyToAll: Boolean = false,
    val pageIndex: Int = 0,
    val pageCount: Int = 0,
    val error: String? = null
)

@HiltViewModel
class FilterEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val session: ScanSessionRepository,
    private val engine: DocumentFilterEngine
) : ViewModel() {

    private val pageId: String? = savedStateHandle.get<String>("pageId")

    private val _state = MutableStateFlow(FilterUiState())
    val state: StateFlow<FilterUiState> = _state.asStateFlow()

    private var renderJob: Job? = null
    private var sourceBitmap: Bitmap? = null
    private val retiredPreviews = mutableListOf<Bitmap>()

    init {
        viewModelScope.launch {
            val page = session.pages.value.firstOrNull { it.id == pageId }
            if (page == null) {
                _state.update { it.copy(error = "This page is no longer available.") }
                return@launch
            }
            val source = withContext(Dispatchers.IO) { loadPreviewSource(page.croppedPath) }
            sourceBitmap = source

            _state.update {
                it.copy(
                    page = page,
                    settings = page.filter,
                    pageCount = session.pages.value.size,
                    pageIndex = session.pages.value.indexOfFirst { p -> p.id == page.id }
                )
            }
            scheduleRender(immediate = true)
        }
    }

    private fun loadPreviewSource(path: String): Bitmap {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, options)
            ?: error("Cannot decode cropped page")
        return decoded.toSoftwareArgb8888().scaledToMaxDimension(PREVIEW_DIM)
    }

    fun setFilter(filter: ScanFilter) {
        _state.update { it.copy(settings = it.settings.copy(filter = filter)) }
        scheduleRender(immediate = true)
    }

    fun setBrightness(value: Float) {
        _state.update { it.copy(settings = it.settings.copy(brightness = value)) }
        scheduleRender(immediate = false)
    }

    fun setContrast(value: Float) {
        _state.update { it.copy(settings = it.settings.copy(contrast = value)) }
        scheduleRender(immediate = false)
    }

    fun setApplyToAll(enabled: Boolean) {
        _state.update { it.copy(applyToAll = enabled) }
    }

    fun reset() {
        _state.update { it.copy(settings = FilterSettings()) }
        scheduleRender(immediate = true)
    }

    private fun scheduleRender(immediate: Boolean) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(RENDER_DEBOUNCE_MS)
            val source = sourceBitmap ?: return@launch
            val settings = _state.value.settings
            _state.update { it.copy(isRendering = true) }
            try {
                val rendered = engine.process(source, settings)
                val previous = _state.value.preview
                _state.update { it.copy(preview = rendered, isRendering = false) }
                if (previous != null && previous !== rendered) retire(previous)
            } catch (e: Exception) {
                _state.update { it.copy(isRendering = false, error = "Filter failed.") }
            }
        }
    }

    private fun retire(bitmap: Bitmap) {
        retiredPreviews += bitmap
        viewModelScope.launch {
            delay(RECYCLE_GRACE_MS)
            if (!bitmap.isRecycled && bitmap !== _state.value.preview) bitmap.recycle()
            retiredPreviews.remove(bitmap)
        }
    }

    fun save(onDone: () -> Unit) {
        val current = _state.value
        val page = current.page ?: return
        if (current.applyToAll) {
            session.applyFilterToAll(current.settings)
        } else {
            session.updatePage(page.id) { it.copy(filter = current.settings) }
        }
        onDone()
    }

    override fun onCleared() {
        renderJob?.cancel()
        retiredPreviews.forEach { if (!it.isRecycled) it.recycle() }
        retiredPreviews.clear()
        _state.value.preview?.takeIf { !it.isRecycled }?.recycle()
        sourceBitmap?.takeIf { !it.isRecycled }?.recycle()
        super.onCleared()
    }

    private companion object {
        const val PREVIEW_DIM = 1024
        const val RENDER_DEBOUNCE_MS = 120L
        const val RECYCLE_GRACE_MS = 400L
    }
}
