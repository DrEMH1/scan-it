package com.example.docscan.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.docscan.data.pdf.PdfExporter
import com.example.docscan.domain.model.DocumentSummary
import com.example.docscan.domain.model.PdfOptions
import com.example.docscan.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: DocumentRepository,
    private val exporter: PdfExporter
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val documents: StateFlow<List<DocumentSummary>> = _query
        .flatMapLatest { repository.observeDocuments(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun setQuery(text: String) {
        _query.value = text
    }

    fun rename(id: String, title: String) {
        viewModelScope.launch { repository.rename(id, title) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun ensurePdf(id: String, onReady: (path: String, title: String) -> Unit) {
        viewModelScope.launch {
            try {
                val doc = repository.getDocument(id) ?: return@launch
                val path = doc.pdfPath ?: run {
                    val pages = repository.getPages(id)
                    exporter.export(id, pages, PdfOptions()).also { repository.attachPdf(id, it) }
                }
                onReady(path, doc.title)
            } catch (e: Exception) {
                _message.value = "Could not prepare the PDF."
            }
        }
    }
}
