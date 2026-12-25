package com.example.docscan.ui.session

import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.docscan.data.session.ScanSessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ScanSessionViewModel @Inject constructor(
    private val session: ScanSessionRepository
) : ViewModel() {

    fun hasPages(): Boolean = session.pages.value.isNotEmpty()

    fun pageCount(): Int = session.pages.value.size

    fun startNewSession() = session.clear()

    fun enqueueGalleryImports(uris: List<Uri>): String? {
        if (uris.isEmpty()) return null
        session.enqueueImports(uris.drop(1).map { it.toString() })
        return uris.first().toString()
    }

    fun nextImport(): String? = session.nextImport()

    fun clearImports() = session.clearImports()
}
