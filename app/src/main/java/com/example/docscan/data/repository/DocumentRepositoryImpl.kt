package com.example.docscan.data.repository

import androidx.room.withTransaction
import com.example.docscan.data.local.AppDatabase
import com.example.docscan.data.local.DocumentEntity
import com.example.docscan.data.local.toDomain
import com.example.docscan.data.local.toEntity
import com.example.docscan.domain.model.DocumentSummary
import com.example.docscan.domain.model.ScanPage
import com.example.docscan.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentRepositoryImpl @Inject constructor(
    private val db: AppDatabase
) : DocumentRepository {

    private val documents = db.documentDao()
    private val pages = db.pageDao()

    override fun observeDocuments(query: String): Flow<List<DocumentSummary>> {
        val source = if (query.isBlank()) documents.observeSummaries()
        else documents.searchSummaries(query.trim())
        return source.map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun getDocument(id: String): DocumentSummary? =
        withContext(Dispatchers.IO) { documents.getSummary(id)?.toDomain() }

    override fun observePages(documentId: String): Flow<List<ScanPage>> =
        pages.observePages(documentId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun getPages(documentId: String): List<ScanPage> =
        withContext(Dispatchers.IO) { pages.getPages(documentId).map { it.toDomain() } }

    override suspend fun createDocument(title: String, pages: List<ScanPage>): String =
        withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            db.withTransaction {
                documents.insert(
                    DocumentEntity(
                        id = id,
                        title = title,
                        createdAt = now,
                        updatedAt = now,
                        pdfPath = null
                    )
                )
                this@DocumentRepositoryImpl.pages.insertAll(
                    pages.mapIndexed { index, page -> page.toEntity(id, index) }
                )
            }
            id
        }

    override suspend fun replacePages(documentId: String, pages: List<ScanPage>) =
        withContext(Dispatchers.IO) {
            val previous = this@DocumentRepositoryImpl.pages.getPages(documentId).map { it.toDomain() }
            val keptIds = pages.map { it.id }.toSet()
            val removed = previous.filterNot { it.id in keptIds }

            db.withTransaction {
                this@DocumentRepositoryImpl.pages.deleteAllFor(documentId)
                this@DocumentRepositoryImpl.pages.insertAll(
                    pages.mapIndexed { index, page -> page.toEntity(documentId, index) }
                )
                documents.touch(documentId, System.currentTimeMillis())
            }

            removed.forEach { page ->
                File(page.croppedPath).delete()
                File(page.sourcePath).delete()
            }
            Unit
        }

    override suspend fun rename(documentId: String, title: String) =
        withContext(Dispatchers.IO) {
            documents.rename(documentId, title.trim().ifEmpty { "Untitled" }, System.currentTimeMillis())
        }

    override suspend fun attachPdf(documentId: String, pdfPath: String) =
        withContext(Dispatchers.IO) {
            val old = documents.getPdfPath(documentId)
            documents.attachPdf(documentId, pdfPath, System.currentTimeMillis())
            if (old != null && old != pdfPath) File(old).delete()
        }

    override suspend fun delete(documentId: String) = withContext(Dispatchers.IO) {
        val pdf = documents.getPdfPath(documentId)
        val stored = pages.getPages(documentId).map { it.toDomain() }
        documents.delete(documentId)
        pdf?.let { File(it).delete() }
        stored.forEach { page ->
            File(page.croppedPath).delete()
            File(page.sourcePath).delete()
        }
        Unit
    }
}
