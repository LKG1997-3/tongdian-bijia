package com.tongdian.bijia.core

import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.parse.RowTokens
import com.tongdian.bijia.core.parse.ShopParser
import com.tongdian.bijia.core.parse.TextCleaner
import com.tongdian.bijia.core.parse.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 用真机 dump 出来的节点原样回归（Redmi K60 Ultra / 美团外卖购物车）。
 *
 * 关键现场：价格被拆成 "¥" | "21." | "8" 三个控件，且购物车一车多店，
 * 店名后面还跟着 "27分钟 4km"。
 */
class RealCartParseTest {

    // 解析会做全角→半角归一，断言也走同一套归一
    private fun norm(s: String) = TextCleaner.clean(s)

    private fun row(vararg texts: String): List<TextLine> =
        texts.mapIndexed { i, t ->
            TextLine(
                text = t,
                left = 100f + i * 60f,
                top = 0f,
                right = 150f + i * 60f,
                bottom = 40f,
            )
        }

    private val meituanCart = listOf(
        row("购物车"),
        row("BossLi·高压锅盖码饭（高新万达店）", "27分钟", "4km"),
        row("野山椒香菜牛肉+高压锅盖码饭"),
        row("规格:1人份"),
        row("¥", "21.", "8", "优惠价", "¥32.8", "1"),
        row("打杂陈·爆香牛杂拌面（高新万达店）", "25分钟", "3.9km"),
        row("牛杂拌面+爆肚拌面+香酥耦合 2 块（双人省心套餐）"),
        row("规格:2人份、微辣"),
        row("¥", "49.", "8", "1"),
    )

    @Test
    fun `price split into three controls is stitched back`() {
        val pieces = RowTokens.split(row("¥", "21.", "8", "优惠价", "¥32.8", "1"))
        assertEquals(listOf("¥21.8", "优惠价", "¥32.8", "1"), pieces.map { it.text })
        assertEquals(listOf(21.8, 32.8), RowTokens.amounts(pieces))
    }

    @Test
    fun `first store is parsed with correct price and clean name`() {
        val p = ShopParser.parse(meituanCart, Platform.MEITUAN)
        assertEquals(norm("BossLi·高压锅盖码饭（高新万达店）"), p.shopName)
        assertEquals(1, p.items.size)

        val item = p.items.first()
        assertEquals(21.8, item.price, 0.001)
        assertEquals(32.8, item.originalPrice ?: 0.0, 0.001)
        assertTrue(item.name.contains("野山椒香菜牛肉"))
        assertFalse("店名混进商品名: ${item.name}", item.name.contains("27分钟"))
        assertFalse("促销词混进商品名: ${item.name}", item.name.contains("优惠价"))
        assertFalse("数量碎片混进商品名: ${item.name}", item.name.endsWith(" 1"))
    }

    @Test
    fun `multiple stores are reported and only the first is taken`() {
        val p = ShopParser.parse(meituanCart, Platform.MEITUAN)
        assertEquals(2, p.stores.size)
        assertEquals(norm("BossLi·高压锅盖码饭（高新万达店）"), p.stores[0])
        assertEquals(norm("打杂陈·爆香牛杂拌面（高新万达店）"), p.stores[1])
        assertTrue(p.warnings.any { it.contains("2 家店") })
    }

    @Test
    fun `second store price also comes out right`() {
        val onlySecond = meituanCart.filterIndexed { i, _ -> i == 0 || i >= 5 }
        val p = ShopParser.parse(onlySecond, Platform.MEITUAN)
        assertEquals(norm("打杂陈·爆香牛杂拌面（高新万达店）"), p.shopName)
        assertEquals(49.8, p.items.first().price, 0.001)
    }

    @Test
    fun `promo tail is cut from taobao card name`() {
        val page = listOf(
            row("时令青菜 肉沫茄子+高压锅盖码饭 月售35 6.94折 加码福和"),
            row("¥", "25.", "0", "预估到手"),
        )
        val p = ShopParser.parse(page, Platform.TAOBAO)
        assertEquals(1, p.items.size)
        assertEquals("时令青菜 肉沫茄子+高压锅盖码饭", p.items.first().name)
        assertEquals(25.0, p.items.first().price, 0.01)
    }

    @Test
    fun `promo rows never become item names`() {
        val page = listOf(
            row("月售300+ 本店热销榜第1名 本店回头客榜第1名 卡券 优惠 8.63折"),
            row("¥", "38.", "0"),
        )
        val p = ShopParser.parse(page, Platform.TAOBAO)
        assertTrue("促销行不该变成商品: ${p.items.map { it.name }}", p.items.isEmpty())
    }
    @Test
    fun `estimated price overrides the list price`() {
        val page = listOf(
            row("野山椒香菜牛肉+高压锅盖码饭"),
            row("月售 300+ 本店热销榜第1名"),
            row("¥", "32.", "8", "¥38"),
            row("¥", "22.", "8", "预估到手"),
        )
        val p = ShopParser.parse(page, Platform.TAOBAO)
        assertEquals(1, p.items.size)
        assertEquals("野山椒香菜牛肉+高压锅盖码饭", p.items.first().name)
        assertEquals(22.8, p.items.first().price, 0.01)
        assertEquals(32.8, p.items.first().originalPrice ?: 0.0, 0.01)
    }
}