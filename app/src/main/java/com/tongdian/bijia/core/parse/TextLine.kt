package com.tongdian.bijia.core.parse

/**
 * 一行 OCR 文本 + 归一化后的几何信息。
 * 坐标统一用图片像素（OCR 结果原始坐标），解析时只比较相对位置。
 */
data class TextLine(
    val text: String,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val width: Float get() = (right - left).coerceAtLeast(1f)
}

object RowGrouper {

    /**
     * 把散乱的行按“同一水平行”聚成行组，行内按 x 从左到右排序。
     * 阈值取行高的一半，避免把上下两行粘在一起。
     */
    fun group(lines: List<TextLine>): List<List<TextLine>> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines.filter { it.text.isNotBlank() }.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<TextLine>>()
        var current = mutableListOf<TextLine>()
        var anchorY = 0f
        var anchorH = 0f

        for (line in sorted) {
            if (current.isEmpty()) {
                current.add(line)
                anchorY = line.centerY
                anchorH = line.height
                continue
            }
            val tolerance = maxOf(anchorH, line.height) * 0.55f
            if (kotlin.math.abs(line.centerY - anchorY) <= tolerance) {
                current.add(line)
                anchorY = current.map { it.centerY }.average().toFloat()
                anchorH = current.map { it.height }.average().toFloat()
            } else {
                rows.add(current)
                current = mutableListOf(line)
                anchorY = line.centerY
                anchorH = line.height
            }
        }
        if (current.isNotEmpty()) rows.add(current)

        return rows.map { row -> row.sortedBy { it.left } }
    }

    /** 行组转成纯文本行（行内多段合并，用空格分隔） */
    fun rowsToText(rows: List<List<TextLine>>): List<String> =
        rows.map { row -> row.joinToString(" ") { it.text.trim() }.trim() }
            .filter { it.isNotEmpty() }
}
