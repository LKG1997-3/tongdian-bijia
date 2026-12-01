package com.tongdian.bijia.core

import com.tongdian.bijia.core.auto.AutoPicker
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.parse.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 用真机 OCR 的原文回归（淘宝闪购「BossLi·高压锅盖码饭」店铺页）。
 *
 * 现场：OCR 把「牛肉」认成「牛内」、商品名被截断，价格行和「预估到手」行分家。
 */
class OcrPageMatchTest {

    private fun line(text: String, y: Float) = TextLine(
        text = text,
        left = 100f,
        top = y,
        right = 900f,
        bottom = y + 40f,
    )

    private val page = listOf(
        line("点餐", 60f),
        line("刚刚", 100f),
        line("搜过", 140f),
        line("卡券", 180f),
        line("优惠", 220f),
        line("野山椒香菜牛内+高压锅盖", 400f),
        line("月售300+ 本店热銷榜第1名", 440f),
        line("8.63折", 480f),
        line("¥32.8 米3", 520f),
        line("¥22.8 预估到手)", 560f),
        line("烟笋腊内+高压锅盖码饭", 700f),
        line("月售 57 本店回头客榜第5名", 740f),
        line("¥28.8 ¥32", 780f),
        line("¥18.8 预估到手", 820f),
    )

    @Test
    fun `finds the crooked OCR name and prefers the estimated price`() {
        val target = CartItem(name = "野山椒香菜牛肉+高压锅盖码饭 1人份", price = 21.8)
        val (hits, missing) = AutoPicker.matchByText(page, listOf(target))

        assertEquals(1, hits.size)
        assertTrue(missing.isEmpty())
        assertEquals(22.8, hits.first().price, 0.01)
        assertTrue(hits.first().pageText.contains("野山椒香菜"))
    }

    @Test
    fun `does not invent a match for a product that is not on the page`() {
        val target = CartItem(name = "蒙牛 纯牛奶 250ml×24盒", price = 35.0)
        val (hits, _) = AutoPicker.matchByText(page, listOf(target))
        assertTrue("不该硬配: ${hits.map { it.pageText }}", hits.isEmpty())
    }

    @Test
    fun `two products on the same page each get their own price`() {
        val targets = listOf(
            CartItem(name = "野山椒香菜牛肉+高压锅盖码饭", price = 21.8),
            CartItem(name = "烟笋腊肉+高压锅盖码饭", price = 28.8),
        )
        val (hits, _) = AutoPicker.matchByText(page, targets)
        assertEquals(2, hits.size)
        val first = hits.first { it.target.name.contains("野山椒") }
        val second = hits.first { it.target.name.contains("烟笋") }
        assertEquals(22.8, first.price, 0.01)
        assertEquals(18.8, second.price, 0.01)
    }
}
