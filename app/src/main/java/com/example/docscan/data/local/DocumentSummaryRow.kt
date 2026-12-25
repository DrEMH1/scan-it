package com.example.docscan.data.local

data class DocumentSummaryRow(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pdfPath: String?,
    val pageCount: Int,
    val firstPagePath: String?
)
