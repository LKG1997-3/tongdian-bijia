package com.tongdian.bijia.core

import com.tongdian.bijia.core.match.Matcher
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatcherTest {

    private fun item(name: String, price: Double, qty: Int = 1) = CartItem(name = name, price = price, qty = qty)

    @Test
    fun `identical names score near one`() {
        val s = Matcher.score(item("农夫山泉 饮用天然水 550ml", 2.0), item("农夫山泉 饮用天然水 550ml", 1.6))
        assertTrue(s.score > 0.9)
    }

    @Test
    fun `same product different wording still matches`() {
        val s = Matcher.score(item("蒙牛 纯牛奶 250ml×24盒", 35.0), item("蒙牛纯牛奶 250ml*24盒 整箱", 55.0))
        assertTrue("score=${s.score}", s.score > 0.5)
    }

    @Test
    fun `unrelated products do not match`() {
        val s = Matcher.score(item("可口可乐 330ml", 3.0), item("海飞丝 去屑洗发水 400ml", 28.0))
        assertTrue("score=${s.score}", s.score < 0.42)
    }

    @Test
    fun `different pack size is flagged`() {
        val s = Matcher.score(item("农夫山泉 550ml", 2.0), item("农夫山泉 1.5L", 4.0))
        assertNotNull(s.note)
        assertTrue(s.score < 0.6)
    }

    @Test
    fun `match pairs one to one and leaves singles`() {
        val m = listOf(
            item("罗森 招牌牛肉饭", 18.9),
            item("农夫山泉 550ml", 2.0, qty = 2),
        )
        val t = listOf(
            item("农夫山泉 550ml", 1.6),
            item("罗森 招牌牛肉饭 黑椒牛柳", 19.5),
            item("海飞丝 洗发水 400ml", 28.0),
        )
        val res = Matcher.match(m, t)
        assertEquals(3, res.size)
        val beef = res.first { it.meituan?.name?.contains("牛肉饭") == true }
        assertEquals("罗森 招牌牛肉饭 黑椒牛柳", beef.taobao?.name)

        val water = res.first { it.meituan?.name?.contains("农夫山泉") == true }
        assertEquals(2, water.refQty)
        assertEquals("农夫山泉 550ml", water.taobao?.name)

        val singles = res.filter { !it.both }
        assertEquals(1, singles.size)
        assertEquals("海飞丝 洗发水 400ml", singles.first().taobao?.name)
    }

    @Test
    fun `unit compare prefers 100g basis`() {
        val r = Matcher.compareUnit(item("沙琪玛 160g", 6.5), item("沙琪玛 160g", 6.2))
        assertEquals(Platform.TAOBAO, r.cheaper)
        assertTrue(r.deltaPct > 0)
    }

    @Test
    fun `unit compare falls back when specs unknown`() {
        val r = Matcher.compareUnit(item("手工三明治", 12.0), item("手工三明治", 9.0))
        assertEquals(Platform.TAOBAO, r.cheaper)
        assertNotNull(r.note)
    }

    @Test
    fun `equal price has no winner`() {
        val r = Matcher.compareUnit(item("矿泉水 550ml", 2.0), item("矿泉水 550ml", 2.0))
        assertNull(r.cheaper)
    }
}
