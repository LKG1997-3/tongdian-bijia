package com.tongdian.bijia.core.match

import com.tongdian.bijia.core.parse.TextCleaner
import kotlin.math.roundToInt

enum class BaseUnit(val cn: String) {
    GRAM("克"),
    ML("毫升"),
    PIECE("件"),
    UNKNOWN(""),
}

/**
 * 商品规格归一化结果。
 * 例：「农夫山泉 550ml×12瓶」→ baseUnit=ML, totalAmount=6600, packSize=12
 */
data class Measure(
    val baseUnit: BaseUnit,
    val totalAmount: Double,
    val packSize: Int,
    val explicitMultiplier: Int? = null,
    val raw: String = "",
) {
    val basisLabel: String
        get() = when (baseUnit) {
            BaseUnit.GRAM -> "每100g"
            BaseUnit.ML -> "每100ml"
            BaseUnit.PIECE -> "每件"
            BaseUnit.UNKNOWN -> ""
        }

    fun unitPrice(price: Double): Double? {
        if (price <= 0 || totalAmount <= 0) return null
        return when (baseUnit) {
            BaseUnit.GRAM -> price / (totalAmount / 100.0)
            BaseUnit.ML -> price / (totalAmount / 100.0)
            BaseUnit.PIECE -> price / totalAmount
            BaseUnit.UNKNOWN -> null
        }
    }
}

object UnitNormalizer {

    private val RE_KG = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:kg|千克|公斤)")
    private val RE_G = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:g|克|公克)")
    private val RE_ML = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:ml|毫升)")
    private val RE_L = Regex("(\\d+(?:\\.\\d+)?)\\s*(?:l|升)")
    private val RE_JIN = Regex("(\\d+(?:\\.\\d+)?)\\s*斤")
    private val RE_LIANG = Regex("(\\d+(?:\\.\\d+)?)\\s*两")

    /** 显式倍数：550ml*12、x6、×3 */
    private val RE_MULT = Regex("[*x×]\\s*(\\d{1,3})(?![\\d.])")

    /** 件数：12瓶、6枚、2份 */
    private val RE_PACK = Regex("(\\d{1,3})\\s*(?:瓶|袋|包|罐|盒|支|片|个|件|枚|条|块|只|听|桶|杯|份|卷|抽|根|颗|粒|套|把|提)")

    fun measure(name: String, spec: String = ""): Measure? {
        val text = TextCleaner.clean("$name $spec").lowercase()
        if (text.isEmpty()) return null

        val explicitMult = RE_MULT.find(text)?.groupValues?.get(1)?.toIntOrNull()
        val packCount = RE_PACK.find(text)?.groupValues?.get(1)?.toIntOrNull()

        // 重量 / 体积：按从大到小的单位优先匹配，避免 "1kg" 被当成 "1" + 其它
        val gram: Double? = RE_KG.find(text)?.let { it.groupValues[1].toDouble() * 1000 }
            ?: RE_G.find(text)?.let { it.groupValues[1].toDouble() }
            ?: RE_JIN.find(text)?.let { it.groupValues[1].toDouble() * 500 }
            ?: RE_LIANG.find(text)?.let { it.groupValues[1].toDouble() * 50 }

        if (gram != null && gram > 0) {
            val mult = explicitMult ?: 1
            return Measure(
                baseUnit = BaseUnit.GRAM,
                totalAmount = gram * mult,
                packSize = mult,
                explicitMultiplier = explicitMult,
                raw = text,
            )
        }

        val ml: Double? = RE_ML.find(text)?.let { it.groupValues[1].toDouble() }
            ?: RE_L.find(text)?.let { it.groupValues[1].toDouble() * 1000 }

        if (ml != null && ml > 0) {
            val mult = explicitMult ?: 1
            return Measure(
                baseUnit = BaseUnit.ML,
                totalAmount = ml * mult,
                packSize = mult,
                explicitMultiplier = explicitMult,
                raw = text,
            )
        }

        val count = explicitMult ?: packCount
        if (count != null && count > 0) {
            return Measure(
                baseUnit = BaseUnit.PIECE,
                totalAmount = count.toDouble(),
                packSize = count,
                explicitMultiplier = explicitMult,
                raw = text,
            )
        }

        return null
    }

    /**
     * 两件商品的规格是否“同一口径”。返回 0..1。
     * 1 = 同单位且总量接近；0 = 明显不同规格。
     */
    fun compat(a: Measure?, b: Measure?): Double {
        if (a == null || b == null) return 0.55
        if (a.baseUnit != b.baseUnit) return 0.25
        if (a.baseUnit == BaseUnit.UNKNOWN) return 0.5
        val hi = maxOf(a.totalAmount, b.totalAmount)
        val lo = minOf(a.totalAmount, b.totalAmount)
        if (lo <= 0) return 0.3
        val ratio = hi / lo
        return when {
            ratio <= 1.05 -> 1.0
            ratio <= 1.25 -> 0.85
            ratio <= 2.0 -> 0.45
            ratio <= 4.0 -> 0.25
            else -> 0.1
        }
    }

    fun describe(m: Measure?): String {
        if (m == null) return "规格未识别"
        val amount = when (m.baseUnit) {
            BaseUnit.GRAM -> if (m.totalAmount >= 1000) "${(m.totalAmount / 1000).roundToInt()}kg" else "${m.totalAmount.roundToInt()}g"
            BaseUnit.ML -> if (m.totalAmount >= 1000) "${m.totalAmount / 1000}L" else "${m.totalAmount.roundToInt()}ml"
            BaseUnit.PIECE -> "${m.totalAmount.roundToInt()}件"
            BaseUnit.UNKNOWN -> "未知"
        }
        return amount
    }
}
