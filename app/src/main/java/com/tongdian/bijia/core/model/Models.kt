package com.tongdian.bijia.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0

enum class Platform(val cn: String, val short: String) {
    MEITUAN("美团外卖", "美团"),
    TAOBAO("淘宝闪购", "闪购"),
}

@Serializable
data class ShopInfo(
    val platform: Platform,
    val name: String = "",
    val address: String = "",
)

@Serializable
data class CartItem(
    val name: String,
    val spec: String = "",
    val price: Double,
    val qty: Int = 1,
    val originalPrice: Double? = null,
    /** 识别置信度/需人工确认：OCR 没抓到价格时为 false */
    val confident: Boolean = true,
) {
    val lineTotal: Double get() = round2(price * qty)
}

@Serializable
data class DiscountTier(val threshold: Double, val off: Double)

@Serializable
data class Basket(
    val shop: ShopInfo,
    val items: List<CartItem> = emptyList(),
    val packagingFee: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val tiers: List<DiscountTier> = emptyList(),
    val couponOff: Double = 0.0,
)

@Serializable
data class PriceBreakdown(
    val itemsSubtotal: Double = 0.0,
    val packagingFee: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val tierOff: Double = 0.0,
    val couponOff: Double = 0.0,
    val total: Double = 0.0,
)

@Serializable
data class ItemVerdict(
    val label: String,
    val meituanUnit: Double? = null,
    val taobaoUnit: Double? = null,
    val meituanBasis: String = "",
    val taobaoBasis: String = "",
    val meituanLine: Double = 0.0,
    val taobaoLine: Double = 0.0,
    /** 单件更便宜的一方；null 表示持平或无法比较 */
    val cheaper: Platform? = null,
    /** 相对美团单价的差价百分比：正数 = 淘宝更便宜 */
    val deltaPct: Double = 0.0,
    val note: String? = null,
)

@Serializable
data class SplitPlan(
    val meituanItems: List<String> = emptyList(),
    val taobaoItems: List<String> = emptyList(),
    val meituan: PriceBreakdown = PriceBreakdown(),
    val taobao: PriceBreakdown = PriceBreakdown(),
    val total: Double = 0.0,
    val savesVsBestSingle: Double = 0.0,
    val note: String = "",
)

@Serializable
data class ComparisonResult(
    val meituanShop: String = "",
    val taobaoShop: String = "",
    val meituan: PriceBreakdown = PriceBreakdown(),
    val taobao: PriceBreakdown = PriceBreakdown(),
    val verdicts: List<ItemVerdict> = emptyList(),
    val unmatchedMeituan: List<String> = emptyList(),
    val unmatchedTaobao: List<String> = emptyList(),
    val winner: Platform? = null,
    /** 选贵的那家会多花多少钱（绝对差） */
    val gap: Double = 0.0,
    val split: SplitPlan? = null,
    val createdAt: Long = 0L,
    val note: String = "",
)
