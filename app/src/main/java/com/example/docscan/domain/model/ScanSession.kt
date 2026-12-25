package com.example.docscan.domain.model

import com.example.docscan.core.imaging.FilterSettings
import com.example.docscan.core.imaging.Quad
import java.util.UUID

data class ScanPage(
    val id: String = UUID.randomUUID().toString(),
    val sourcePath: String,
    val quad: Quad,
    val croppedPath: String,
    val filter: FilterSettings = FilterSettings(),
    val rotationQuarterTurns: Int = 0
)
