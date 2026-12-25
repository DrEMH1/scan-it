package com.example.docscan.domain.model

enum class PageSizeOption(val label: String) {
    A4("A4"),
    LETTER("Letter"),
    FIT_TO_IMAGE("Fit Image")
}

enum class PdfQuality(val label: String, val scale: Float) {
    HIGH("High", 1f),
    MEDIUM("Balanced", 0.75f),
    LOW("Small", 0.5f)
}

data class PdfOptions(
    val pageSize: PageSizeOption = PageSizeOption.A4,
    val quality: PdfQuality = PdfQuality.MEDIUM
)

data class DocumentSummary(
    val id: String,
    val title: String,
    val pageCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val pdfPath: String?,
    val firstPagePath: String? = null
)
