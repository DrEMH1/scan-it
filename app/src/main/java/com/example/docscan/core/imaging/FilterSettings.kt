package com.example.docscan.core.imaging

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    LIGHTEN("Lighten"),
    MAGIC_ENHANCE("Enhance"),
    REMOVE_SHADOW("No Shadow"),
    BLACK_WHITE("B&W")
}

data class FilterSettings(
    val filter: ScanFilter = ScanFilter.ORIGINAL,
    val brightness: Float = 0f,
    val contrast: Float = 1f
) {
    val isIdentityAdjustment: Boolean get() = brightness == 0f && contrast == 1f
}
