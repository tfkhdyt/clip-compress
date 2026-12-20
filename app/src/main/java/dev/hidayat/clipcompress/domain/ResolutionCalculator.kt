package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.ResolutionPreset
import dev.hidayat.clipcompress.model.ScaleResult
import kotlin.math.roundToInt

private fun evenFloor(value: Int): Int {
    if (value <= 0) return 0
    return (value / 2) * 2
}

private fun evenRound(value: Double): Int {
    if (value <= 0.0) return 2
    return (value / 2.0).roundToInt() * 2
}

fun computeScale(
    srcWidth: Int,
    srcHeight: Int,
    preset: ResolutionPreset,
    customWidth: Int? = null,
    customHeight: Int? = null
): ScaleResult {
    if (srcWidth <= 0 || srcHeight <= 0) {
        return ScaleResult(width = 0, height = 0, needsScaling = false)
    }

    val boundingBox: Pair<Int, Int>? = when (preset) {
        ResolutionPreset.SOURCE -> null
        ResolutionPreset.CUSTOM -> {
            if (customWidth != null && customHeight != null && customWidth > 0 && customHeight > 0) {
                customWidth to customHeight
            } else {
                null
            }
        }
        else -> {
            val longEdge = preset.longEdge ?: return ScaleResult(srcWidth, srcHeight, false)
            val shortEdge = preset.shortEdge ?: return ScaleResult(srcWidth, srcHeight, false)
            if (srcWidth >= srcHeight) longEdge to shortEdge else shortEdge to longEdge
        }
    }

    if (boundingBox == null) {
        val width = evenFloor(srcWidth).coerceAtLeast(2)
        val height = evenFloor(srcHeight).coerceAtLeast(2)
        return ScaleResult(
            width = width,
            height = height,
            needsScaling = width != srcWidth || height != srcHeight
        )
    }

    val boxWidth = evenFloor(boundingBox.first).coerceAtLeast(2)
    val boxHeight = evenFloor(boundingBox.second).coerceAtLeast(2)
    val factor = minOf(
        1.0,
        boxWidth.toDouble() / srcWidth.toDouble(),
        boxHeight.toDouble() / srcHeight.toDouble()
    )
    val width = evenRound(srcWidth * factor).coerceIn(2, boxWidth)
    val height = evenRound(srcHeight * factor).coerceIn(2, boxHeight)
    return ScaleResult(
        width = width,
        height = height,
        needsScaling = width != srcWidth || height != srcHeight
    )
}
