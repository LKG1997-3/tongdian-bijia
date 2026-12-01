package com.tongdian.bijia.core.parse

object MoneyParser {

    /** 带货币符号或“元”的金额 */
    private val RE_YUAN = Regex("(?:¥|￥)\\s*(\\d{1,5}(?:\\.\\d{1,2})?)|(\\d{1,5}(?:\\.\\d{1,2})?)\\s*元")

    /** 整行就是一个金额，例如 "12.5" / "¥12.5" / "12.5元"（OCR 常丢掉符号） */
    private val RE_WHOLE_ROW = Regex("^\\s*(?:¥|￥)?\\s*(\\d{1,5}(?:\\.\\d{1,2})?)\\s*元?\\s*$")

    private val RE_MONEY_TOKEN = Regex("(?:¥|￥)\\s*\\d{1,5}(?:\\.\\d{1,2})?|\\d{1,5}(?:\\.\\d{1,2})?\\s*元")

    fun amounts(text: String): List<Double> {
        val out = ArrayList<Double>(2)
        RE_YUAN.findAll(text).forEach { m ->
            val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
            raw.toDoubleOrNull()?.let { out.add(it) }
        }
        return out
    }

    fun wholeRowAmount(text: String): Double? =
        RE_WHOLE_ROW.find(text)?.groupValues?.get(1)?.toDoubleOrNull()

    /** 把金额从一段文字里删掉，留下商品名 */
    fun stripMoney(text: String): String =
        RE_MONEY_TOKEN.replace(text, " ").replace(Regex("\\s+"), " ").trim()
}
