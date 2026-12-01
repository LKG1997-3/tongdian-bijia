package com.tongdian.bijia.core

import com.tongdian.bijia.core.demo.DemoData
import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.ShopInfo
import com.tongdian.bijia.core.pricing.Comparer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparerTest {

    @Test
    fun `demo totals and winner`() {
        val r = Comparer.compare(DemoData.meituanBasket(), DemoData.taobaoBasket())
        assertEquals(102.9, r.meituan.total, 0.01)
        assertEquals(107.3, r.taobao.total, 0.01)
        assertEquals(Platform.MEITUAN, r.winner)
        assertEquals(4.4, r.gap, 0.01)
        assertEquals(5, r.verdicts.size)
    }

    @Test
    fun `split recommendation beats both single baskets`() {
        val r = Comparer.compare(DemoData.meituanBasket(), DemoData.taobaoBasket())
        val split = r.split
        assertNotNull(split)
        val plan = requireNotNull(split)
        assertTrue("split total=${plan.total}", plan.total < 100.0)
        assertTrue(plan.savesVsBestSingle > 5.0)
        assertEquals(3, plan.meituanItems.size)
        assertEquals(2, plan.taobaoItems.size)
        assertTrue(plan.meituanItems.any { it.contains("牛肉饭") })
        assertTrue(plan.taobaoItems.any { it.contains("洗发水") })
    }

    @Test
    fun `each item chooses its cheaper platform`() {
        val r = Comparer.compare(DemoData.meituanBasket(), DemoData.taobaoBasket())
        val beef = r.verdicts.first { it.label.contains("牛肉饭") }
        assertEquals(Platform.MEITUAN, beef.cheaper)
        val shampoo = r.verdicts.first { it.label.contains("洗发水") }
        assertEquals(Platform.TAOBAO, shampoo.cheaper)
        val milk = r.verdicts.first { it.label.contains("牛奶") }
        assertEquals(Platform.MEITUAN, milk.cheaper)
    }

    @Test
    fun `one empty side yields no verdict`() {
        val empty = Basket(ShopInfo(Platform.TAOBAO, "空店"), emptyList())
        val r = Comparer.compare(DemoData.meituanBasket(), empty)
        assertNull(r.winner)
        assertEquals(0.0, r.taobao.total, 0.001)
        assertNull(r.split)
    }

    @Test
    fun `tier discount picks the biggest reached tier`() {
        val b = DemoData.meituanBasket()
        assertEquals(12.0, com.tongdian.bijia.core.pricing.Pricing.tierOff(b.tiers, 109.9), 0.001)
        assertEquals(3.0, com.tongdian.bijia.core.pricing.Pricing.tierOff(b.tiers, 50.0), 0.001)
        assertEquals(0.0, com.tongdian.bijia.core.pricing.Pricing.tierOff(b.tiers, 10.0), 0.001)
    }

    @Test
    fun `quantity difference is normalised to the larger count`() {
        val m = Basket(
            ShopInfo(Platform.MEITUAN, "A"),
            listOf(CartItem("矿泉水 550ml", price = 2.0, qty = 2)),
        )
        val t = Basket(
            ShopInfo(Platform.TAOBAO, "A"),
            listOf(CartItem("矿泉水 550ml", price = 1.5, qty = 1)),
        )
        val r = Comparer.compare(m, t)
        assertEquals(4.0, r.meituan.itemsSubtotal, 0.001)
        assertEquals(3.0, r.taobao.itemsSubtotal, 0.001)
        assertEquals(Platform.TAOBAO, r.winner)
    }
}
