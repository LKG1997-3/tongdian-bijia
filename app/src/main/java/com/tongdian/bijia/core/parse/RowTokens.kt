package com.tongdian.bijia.core.parse

/**
 * 把「一行里的多个文字节点」先拼成有意义的片段。
 *
 * 真实页面（美团 15.x / HyperOS）会把一个价格拆成三个控件：
 *   "¥"  |  "21."  |  "8"
 * 直接按空格拼起来就是 "¥ 21. 8"，只能读到 21，小数丢了。
 * 这里按规则把碎片粘回去：货币符号接数字、"21." 接 "8"、"22" 接 ".8"。
 */
object RowTokens {

    data class Piece(val text: String, val money: Boolean)

    private val CURRENCY_ONLY = Regex("^[¥￥]$")
    private val ALL_DIGITS = Regex("^\\d+$")
    private val DECIMAL_FRAGMENT = Regex("^[.,]\\d{1,2}$")
    private val STARTS_NUMBER = Regex("^[.,]?\\d")

    fun split(lines: List<TextLine>): List<Piece> {
        val raw = lines.mapNotNull { line ->
            TextCleaner.clean(line.text).takeIf { it.isNotEmpty() }
        }
        if (raw.isEmpty()) return emptyList()

        val merged = ArrayList<String>(raw.size)
        var i = 0
        while (i < raw.size) {
            var cur = raw[i]

            // "¥" 单独一个控件，后面紧跟数字
            if (CURRENCY_ONLY.matches(cur) && i + 1 < raw.size && STARTS_NUMBER.containsMatchIn(raw[i + 1])) {
                i++
                cur += raw[i]
            }

            // "¥21." + "8"  /  "22" + ".8"
            while (i + 1 < raw.size && joinable(cur, raw[i + 1])) {
                i++
                cur += raw[i]
            }

            merged.add(cur)
            i++
        }

        return merged.map { Piece(it, it.contains('¥') || it.contains('￥')) }
    }

    private fun joinable(a: String, b: String): Boolean {
        val body = a.trimStart('¥', '￥')
        val endsWithDot = body.endsWith('.') || body.endsWith(',')
        val allDigits = body.isNotEmpty() && body.all { it.isDigit() }
        return (endsWithDot && ALL_DIGITS.matches(b)) ||
            (allDigits && DECIMAL_FRAGMENT.matches(b))
    }

    /** 从片段里抽金额（只认带货币符号的片段） */
    fun amounts(pieces: List<Piece>): List<Double> =
        pieces.filter { it.money }.flatMap { MoneyParser.amounts(it.text) }

    /** 拼商品名的候选片段：非金额片段 + 金额片段去掉钱之后的残留文字 */
    fun nameTokens(pieces: List<Piece>): List<String> {
        val plain = pieces.filterNot { it.money }.map { it.text }
        val stripped = pieces.filter { it.money }
            .map { MoneyParser.stripMoney(it.text) }
            .filter { it.isNotBlank() }
        return (plain + stripped).map { it.trim() }.filter { it.isNotEmpty() }
    }
}
