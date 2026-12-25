package com.example.docscan.core.imaging

data class NormalizedPoint(val x: Float, val y: Float)

data class Quad(val corners: List<NormalizedPoint>) {
    init {
        require(corners.size == 4) { "A quad needs exactly four corners" }
    }

    fun moved(index: Int, to: NormalizedPoint): Quad =
        Quad(corners.toMutableList().also { it[index] = to })

    companion object {
        fun inset(margin: Float = 0.05f): Quad = Quad(
            listOf(
                NormalizedPoint(margin, margin),
                NormalizedPoint(1f - margin, margin),
                NormalizedPoint(1f - margin, 1f - margin),
                NormalizedPoint(margin, 1f - margin)
            )
        )

        fun fromUnordered(points: List<NormalizedPoint>): Quad {
            require(points.size == 4)
            val topLeft = points.minBy { it.x + it.y }
            val bottomRight = points.maxBy { it.x + it.y }
            val topRight = points.minBy { it.y - it.x }
            val bottomLeft = points.maxBy { it.y - it.x }
            return Quad(listOf(topLeft, topRight, bottomRight, bottomLeft))
        }
    }
}
