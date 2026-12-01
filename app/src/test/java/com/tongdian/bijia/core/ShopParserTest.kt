package com.tongdian.bijia.core

import com.tongdian.bijia.core.demo.DemoData
import com.tongdian.bijia.core.parse.MoneyParser
import com.tongdian.bijia.core.parse.RowGrouper
import com.tongdian.bijia.core.parse.ShopParser
import com.tongdian.bijia.core.parse.TextLine
import com.tongdian.bijia.core.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopParserTest {

    @Test
    fun `parses the meituan demo cart`() {
        val p = DemoData.parsedMeituan()
        assertEquals("罗森便利店(国贸店)", p.shopName)
        assertEquals(5, p.items.size)
        assertEquals(listOf(1, 2, 1, 2, 1), p.items.map { it.qty })
        assertEquals(109.9, p.items.sumOf { it.lineTotal }, 0.01)
        assertEquals(2.0, p.packagingFee, 0.001)
        assertEquals(3.0, p.deliveryFee, 0.001)
        assertEquals(2, p.tiers.size)
        assertTrue(p.tiers.any { it.threshold == 80.0 && it.off == 12.0 })
        assertEquals("罗森 招牌牛肉饭 黑椒牛柳", p.items.first().name)
    }

    @Test
    fun `parses the taobao demo listing`() {
        val p = DemoData.parsedTaobao()
        assertEquals(5, p.items.size)
        // 商品卡只给单价，数量由比价时统一，所以这里是「一件」的小计
        assertEquals(107.9, p.items.sumOf { it.lineTotal }, 0.01)
        assertEquals(1.5, p.packagingFee, 0.001)
        assertEquals(2.5, p.deliveryFee, 0.001)
        assertEquals(listOf(1, 1, 1, 1, 1), p.items.map { it.qty })
    }

    @Test
    fun `money parser reads sign and unit forms`() {
        assertEquals(listOf(12.5), MoneyParser.amounts("¥12.5"))
        assertEquals(listOf(3.0), MoneyParser.amounts("3元"))
        assertEquals(12.5, MoneyParser.wholeRowAmount("12.5")!!, 0.001)
        assertNull(MoneyParser.wholeRowAmount("550ml"))
        assertNull(MoneyParser.wholeRowAmount("1.5L"))
    }

    @Test
    fun `spec is extracted from the name`() {
        val p = DemoData.parsedMeituan()
        val milk = p.items.first { it.name.contains("蒙牛") }
        assertEquals("250ml×24盒", milk.spec)
    }

    @Test
    fun `row grouper merges fragments on the same line`() {
        val lines = listOf(
            TextLine("农夫山泉 饮用天然水", 20f, 10f, 300f, 50f),
            TextLine("¥2.0", 600f, 12f, 680f, 48f),
            TextLine("海飞丝 洗发水", 20f, 60f, 300f, 100f),
            TextLine("¥45.0", 600f, 62f, 690f, 98f),
        )
        val rows = RowGrouper.group(lines)
        assertEquals(2, rows.size)
        assertEquals("农夫山泉 饮用天然水", rows[0].first().text)
        assertEquals("¥2.0", rows[0].last().text)
    }

    @Test
    fun `parser tolerates a bare decimal price row`() {
        val text = """
            罗森便利店
            可乐 330ml
            3.5
            - 2 +
        """.trimIndent()
        val p = ShopParser.parse(DemoData.rowsOf(text), Platform.MEITUAN)
        assertEquals(1, p.items.size)
        assertEquals(3.5, p.items.first().price, 0.001)
        assertEquals(2, p.items.first().qty)
    }

    @Test
    fun `empty input produces a warning instead of crashing`() {
        val p = ShopParser.parse(emptyList(), Platform.TAOBAO)
        assertTrue(p.items.isEmpty())
        assertTrue(p.warnings.isNotEmpty())
    }
}
