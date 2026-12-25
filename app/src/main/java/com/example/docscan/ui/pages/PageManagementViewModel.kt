package com.example.docscan.ui.pages

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.docscan.data.pdf.PdfExporter
import com.example.docscan.data.session.ScanSessionRepository
import com.example.docscan.domain.model.PageSizeOption
import com.example.docscan.domain.model.PdfOptions
import com.example.docscan.domain.model.PdfQuality
import com.example.docscan.domain.model.ScanPage
import com.example.docscan.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class PageManagementUiState(
    val pages: List<ScanPage> = emptyList(),
    val documentId: String? = null,
    val pageSize: PageSizeOption = PageSizeOption.A4,
    val quality: PdfQuality = PdfQuality.MEDIUM,
    val isBusy: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class PageManagementViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val session: ScanSessionRepository,
    private val documents: DocumentRepository,
    private val exporter: PdfExporter
) : ViewModel() {

    private val routeDocumentId: String = savedStateHandle.get<String>("documentId").orEmpty()

    private val options = MutableStateFlow(
        PageManagementUiState(documentId = routeDocumentId.ifEmpty { null })
    )

    val state: StateFlow<PageManagementUiState> =
        combine(session.pages, options) { pages, opts -> opts.copy(pages = pages) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PageManagementUiState())

    init {
        if (routeDocumentId.isNotEmpty()) {
            viewModelScope.launch {
                runCatching { documents.getPages(routeDocumentId) }
                    .onSuccess { session.setPages(it) }
                    .onFailure { options.update { s -> s.copy(error = "Could not load this document.") } }
            }
        }
    }

    fun move(from: Int, to: Int) = session.movePage(from, to)

    fun rotate(id: String) =
        session.updatePage(id) { it.copy(rotationQuarterTurns = (it.rotationQuarterTurns + 1) % 4) }

    fun delete(id: String) = session.removePage(id)

    fun setPageSize(size: PageSizeOption) = options.update { it.copy(pageSize = size) }

    fun setQuality(quality: PdfQuality) = options.update { it.copy(quality = quality) }

    fun importFromGallery(uris: List<Uri>, onStartCrop: (String) -> Unit) {
        if (uris.isEmpty()) return
        session.enqueueImports(uris.drop(1).map { it.toString() })
        onStartCrop(uris.first().toString())
    }

    fun saveDraft(onFinished: () -> Unit) = launchTask(onFinished) {
        persist()
    }

    fun exportPdf(onFinished: () -> Unit) = launchTask(onFinished) {
        val id = persist()
        val current = options.value
        val path = exporter.export(
            id,
            session.pages.value,
            PdfOptions(pageSize = current.pageSize, quality = current.quality)
        )
        documents.attachPdf(id, path)
    }

    private fun launchTask(onFinished: () -> Unit, block: suspend () -> Unit) {
        if (options.value.isBusy) return
        viewModelScope.launch {
            options.update { it.copy(isBusy = true, error = null) }
            try {
                block()
                session.clear()
                options.update { it.copy(isBusy = false) }
                onFinished()
            } catch (e: Exception) {
                options.update {
                    it.copy(isBusy = false, error = "Could not save: ${e.message ?: "unknown error"}")
                }
            }
        }
    }

    private suspend fun persist(): String {
        val pages = session.pages.value
        require(pages.isNotEmpty()) { "Add at least one page first" }
        val existing = options.value.documentId
        return if (existing == null) {
            val id = documents.createDocument(defaultTitle(), pages)
            options.update { it.copy(documentId = id) }
            id
        } else {
            documents.replacePages(existing, pages)
            existing
        }
    }

    private fun defaultTitle(): String =
        "Scan " + SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
}
