package com.example.docscan.data.session

import com.example.docscan.core.imaging.FilterSettings
import com.example.docscan.domain.model.ScanPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScanSessionRepository @Inject constructor() {

    private val _pages = MutableStateFlow<List<ScanPage>>(emptyList())
    val pages: StateFlow<List<ScanPage>> = _pages.asStateFlow()

    private val importQueue = ArrayDeque<String>()

    fun addPage(page: ScanPage) {
        _pages.update { it + page }
    }

    fun setPages(pages: List<ScanPage>) {
        _pages.value = pages
    }

    fun replacePage(page: ScanPage) {
        _pages.update { list -> list.map { if (it.id == page.id) page else it } }
    }

    fun updatePage(id: String, transform: (ScanPage) -> ScanPage) {
        _pages.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    fun removePage(id: String) {
        _pages.update { list -> list.filterNot { it.id == id } }
    }

    fun movePage(from: Int, to: Int) {
        _pages.update { list ->
            if (from !in list.indices || to !in list.indices) return@update list
            list.toMutableList().apply { add(to, removeAt(from)) }
        }
    }

    fun applyFilterToAll(settings: FilterSettings) {
        _pages.update { list -> list.map { it.copy(filter = settings) } }
    }

    fun enqueueImports(uris: List<String>) {
        importQueue.addAll(uris)
    }

    fun nextImport(): String? = importQueue.removeFirstOrNull()

    fun clearImports() {
        importQueue.clear()
    }

    fun clear() {
        _pages.value = emptyList()
        importQueue.clear()
    }
}
