package com.example.docscan.domain.repository

import com.example.docscan.domain.model.DocumentSummary
import com.example.docscan.domain.model.ScanPage
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun observeDocuments(query: String): Flow<List<DocumentSummary>>
    suspend fun getDocument(id: String): DocumentSummary?
    fun observePages(documentId: String): Flow<List<ScanPage>>
    suspend fun getPages(documentId: String): List<ScanPage>
    suspend fun createDocument(title: String, pages: List<ScanPage>): String
    suspend fun replacePages(documentId: String, pages: List<ScanPage>)
    suspend fun rename(documentId: String, title: String)
    suspend fun attachPdf(documentId: String, pdfPath: String)
    suspend fun delete(documentId: String)
}
