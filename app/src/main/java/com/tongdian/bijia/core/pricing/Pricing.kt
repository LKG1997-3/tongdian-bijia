package com.tongdian.bijia.core.pricing

import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.DiscountTier
import com.tongdian.bijia.core.model.PriceBreakdown
import com.tongdian.bijia.core.model.round2

object Pricing {

    /** 满减只取“满足门槛里优惠最大的一档”，不叠加（和外卖平台实际规则一致） */
    fun tierOff(tiers: List<DiscountTier>, subtotal: Double): Double {
        return tiers.filter { subtotal + 1e-6 >= it.threshold }
            .maxOfOrNull { it.off } ?: 0.0
    }

    fun breakdown(
        items: List<CartItem>,
        packagingFee: Double,
        deliveryFee: Double,
        tiers: List<DiscountTier>,
        couponOff: Double,
    ): PriceBreakdown {
        val subtotal = round2(items.sumOf { it.lineTotal })
        val pkg = if (items.isEmpty()) 0.0 else packagingFee
        val dlv = if (items.isEmpty()) 0.0 else deliveryFee
        val tier = if (items.isEmpty()) 0.0 else tierOff(tiers, subtotal)
        val coupon = if (items.isEmpty()) 0.0 else couponOff
        val total = round2((subtotal + pkg + dlv - tier - coupon).coerceAtLeast(0.0))
        return PriceBreakdown(
            itemsSubtotal = subtotal,
            packagingFee = round2(pkg),
            deliveryFee = round2(dlv),
            tierOff = round2(tier),
            couponOff = round2(coupon),
            total = total,
        )
    }

    fun forBasket(basket: Basket, items: List<CartItem> = basket.items, couponOverride: Double? = null): PriceBreakdown =
        breakdown(
            items = items,
            packagingFee = basket.packagingFee,
            deliveryFee = basket.deliveryFee,
            tiers = basket.tiers,
            couponOff = couponOverride ?: basket.couponOff,
        )
}
