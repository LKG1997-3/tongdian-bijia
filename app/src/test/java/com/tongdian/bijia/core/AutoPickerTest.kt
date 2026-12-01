package com.tongdian.bijia.core

import com.tongdian.bijia.core.auto.AutoPicker
import com.tongdian.bijia.core.demo.DemoData
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.parse.RowGrouper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoPickerTest {

    private fun item(name: String, price: Double, qty: Int = 1) = CartItem(name = name, price = price, qty = qty)

    @Test
    fun `picks the same product among a page of products`() {
        val target = item("农夫山泉 饮用天然水 550ml", 2.0, qty = 2)
        val page = listOf(
            item("可口可乐 330ml", 3.0),
            item("农夫山泉 饮用水 550ml", 1.6),
            item("海飞丝 去屑洗发水 400ml", 28.0),
        )
        val match = AutoPicker.bestMatch(page, target)
        assertNotNull(match)
        assertEquals("农夫山泉 饮用水 550ml", match!!.first.name)
        assertTrue(match.second > 0.5)
    }

    @Test
    fun `does not force a match when nothing is close`() {
        val target = item("罗森 招牌牛肉饭 黑椒牛柳", 18.9)
        val page = listOf(
            item("海飞丝 去屑洗发水 400ml", 28.0),
            item("维达 抽纸 3层100抽", 9.9),
        )
        assertNull(AutoPicker.bestMatch(page, target))
    }

    @Test
    fun `usable drops zero price and promo slots`() {
        val page = listOf(
            item("农夫山泉 550ml", 0.0),
            item("猜你喜欢 康师傅 红烧牛肉面", 4.5),
            item("农夫山泉 550ml", 2.0),
            item("", 3.0),
        )
        val cleaned = AutoPicker.usable(page)
        assertEquals(1, cleaned.size)
        assertEquals(2.0, cleaned.first().price, 0.001)
    }

    @Test
    fun `reads a page of text straight into items`() {
        val rows = RowGrouper.group(DemoData.rowsOf(DemoData.TAOBAO_TEXT).flatten())
        val parsed = AutoPicker.readPage(rows, Platform.TAOBAO)
        assertEquals(5, parsed.items.size)
        assertEquals("罗森便利店(国贸店)", parsed.shopName)
    }

    @Test
    fun `correspond only takes the matching items`() {
        val targets = listOf(
            item("农夫山泉 饮用天然水 550ml", 2.0),
            item("维他 柠檬茶 250ml", 3.5),
        )
        val candidates = listOf(
            item("月售300+ 本店热销榜第1名 8.63折", 38.0),
            item("维他 柠檬茶 250ml", 3.2),
        )

        val corr = AutoPicker.correspond(targets, candidates)
        assertEquals(1, corr.pairs.size)
        assertEquals("维他 柠檬茶 250ml", corr.pairs.first().second.name)
        assertEquals(1, corr.missing.size)
        assertEquals("农夫山泉 饮用天然水 550ml", corr.missing.first().name)
    }

    @Test
    fun `correspond reports everything missing when the page is unrelated`() {
        val targets = listOf(item("罗森 招牌牛肉饭 黑椒牛柳", 18.9))
        val candidates = listOf(item("海飞丝 去屑洗发水 400ml", 28.0))
        val corr = AutoPicker.correspond(targets, candidates)
        assertTrue(corr.pairs.isEmpty())
        assertEquals(1, corr.missing.size)
    }
}
