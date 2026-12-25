package com.example.docscan.data.local

import com.example.docscan.core.imaging.FilterSettings
import com.example.docscan.core.imaging.NormalizedPoint
import com.example.docscan.core.imaging.Quad
import com.example.docscan.core.imaging.ScanFilter
import com.example.docscan.domain.model.DocumentSummary
import com.example.docscan.domain.model.ScanPage

fun ScanPage.toEntity(documentId: String, position: Int): PageEntity {
    val c = quad.corners
    return PageEntity(
        id = id,
        documentId = documentId,
        position = position,
        sourcePath = sourcePath,
        croppedPath = croppedPath,
        x0 = c[0].x, y0 = c[0].y,
        x1 = c[1].x, y1 = c[1].y,
        x2 = c[2].x, y2 = c[2].y,
        x3 = c[3].x, y3 = c[3].y,
        filterName = filter.filter.name,
        brightness = filter.brightness,
        contrast = filter.contrast,
        rotationQuarterTurns = rotationQuarterTurns
    )
}

fun PageEntity.toDomain(): ScanPage = ScanPage(
    id = id,
    sourcePath = sourcePath,
    quad = Quad(
        listOf(
            NormalizedPoint(x0, y0),
            NormalizedPoint(x1, y1),
            NormalizedPoint(x2, y2),
            NormalizedPoint(x3, y3)
        )
    ),
    croppedPath = croppedPath,
    filter = FilterSettings(
        filter = runCatching { ScanFilter.valueOf(filterName) }.getOrDefault(ScanFilter.ORIGINAL),
        brightness = brightness,
        contrast = contrast
    ),
    rotationQuarterTurns = rotationQuarterTurns
)

fun DocumentSummaryRow.toDomain(): DocumentSummary = DocumentSummary(
    id = id,
    title = title,
    pageCount = pageCount,
    createdAt = createdAt,
    updatedAt = updatedAt,
    pdfPath = pdfPath,
    firstPagePath = firstPagePath
)
