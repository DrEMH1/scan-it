package com.example.docscan.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query(
        """
        SELECT d.id, d.title, d.createdAt, d.updatedAt, d.pdfPath,
               (SELECT COUNT(*) FROM pages p WHERE p.documentId = d.id) AS pageCount,
               (SELECT p.croppedPath FROM pages p WHERE p.documentId = d.id ORDER BY p.position ASC LIMIT 1) AS firstPagePath
        FROM documents d
        ORDER BY d.updatedAt DESC
        """
    )
    fun observeSummaries(): Flow<List<DocumentSummaryRow>>

    @Query(
        """
        SELECT d.id, d.title, d.createdAt, d.updatedAt, d.pdfPath,
               (SELECT COUNT(*) FROM pages p WHERE p.documentId = d.id) AS pageCount,
               (SELECT p.croppedPath FROM pages p WHERE p.documentId = d.id ORDER BY p.position ASC LIMIT 1) AS firstPagePath
        FROM documents d
        WHERE d.title LIKE '%' || :query || '%'
        ORDER BY d.updatedAt DESC
        """
    )
    fun searchSummaries(query: String): Flow<List<DocumentSummaryRow>>

    @Query(
        """
        SELECT d.id, d.title, d.createdAt, d.updatedAt, d.pdfPath,
               (SELECT COUNT(*) FROM pages p WHERE p.documentId = d.id) AS pageCount,
               (SELECT p.croppedPath FROM pages p WHERE p.documentId = d.id ORDER BY p.position ASC LIMIT 1) AS firstPagePath
        FROM documents d
        WHERE d.id = :id
        """
    )
    suspend fun getSummary(id: String): DocumentSummaryRow?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(document: DocumentEntity)

    @Query("UPDATE documents SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: String, title: String, now: Long)

    @Query("UPDATE documents SET pdfPath = :pdfPath, updatedAt = :now WHERE id = :id")
    suspend fun attachPdf(id: String, pdfPath: String, now: Long)

    @Query("UPDATE documents SET updatedAt = :now WHERE id = :id")
    suspend fun touch(id: String, now: Long)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT pdfPath FROM documents WHERE id = :id")
    suspend fun getPdfPath(id: String): String?
}
