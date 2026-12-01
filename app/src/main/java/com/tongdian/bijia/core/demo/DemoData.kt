package com.tongdian.bijia.core.demo

import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.ShopInfo
import com.tongdian.bijia.core.parse.ParsedCart
import com.tongdian.bijia.core.parse.ShopParser
import com.tongdian.bijia.core.parse.TextLine

/**
 * 内置示例：同一家「罗森便利店（国贸店）」在两个平台上的购物车/商品列表。
 * 数字是编的，但结构和真实界面一致，用来演示和自测整条链路。
 */
object DemoData {

    val MEITUAN_TEXT = """
        罗森便利店(国贸店)
        购物车
        罗森 招牌牛肉饭 黑椒牛柳
        1份
        ¥18.9
        - 1 +
        农夫山泉 饮用天然水
        550ml
        ¥2.0
        - 2 +
        蒙牛 纯牛奶 250ml×24盒
        ¥35.0
        - 1 +
        维他 柠檬茶 250ml
        ¥3.5
        - 2 +
        海飞丝 去屑洗发水 400ml
        ¥45.0
        - 1 +
        打包费 ¥2.0
        配送费 ¥3.0
        满30减3 满80减12
        去结算 ¥102.9
    """.trimIndent()

    val TAOBAO_TEXT = """
        罗森便利店(国贸店)
        罗森 招牌牛肉饭 黑椒牛柳饭
        ¥19.5
        已售 2000+
        农夫山泉 饮用天然水 550ml
        ¥1.6
        已售 9000+
        蒙牛 纯牛奶 250ml×24盒
        ¥55.0
        已售 300+
        维他 柠檬茶 250ml
        ¥3.8
        已售 5000+
        海飞丝 去屑洗发水 400ml
        ¥28.0
        已售 800+
        打包费 ¥1.5
        配送费 ¥2.5
        满30减5 满80减10
    """.trimIndent()

    /** 把纯文本伪造成「OCR 行」，一行一个 TextLine，y 值递增 */
    fun rowsOf(text: String, lineHeight: Float = 44f): List<List<TextLine>> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return lines.mapIndexed { i, s ->
            listOf(
                TextLine(
                    text = s,
                    left = 24f,
                    top = i * lineHeight,
                    right = 720f,
                    bottom = (i + 1) * lineHeight - 6f,
                )
            )
        }
    }

    fun parsedMeituan(): ParsedCart = ShopParser.parse(rowsOf(MEITUAN_TEXT), Platform.MEITUAN)

    fun parsedTaobao(): ParsedCart = ShopParser.parse(rowsOf(TAOBAO_TEXT), Platform.TAOBAO)

    fun meituanBasket(): Basket = parsedMeituan().toBasket(Platform.MEITUAN)

    fun taobaoBasket(): Basket = parsedTaobao().toBasket(Platform.TAOBAO)
}

fun ParsedCart.toBasket(platform: Platform): Basket = Basket(
    shop = ShopInfo(platform = platform, name = shopName),
    items = items,
    packagingFee = packagingFee,
    deliveryFee = deliveryFee,
    tiers = tiers,
)
