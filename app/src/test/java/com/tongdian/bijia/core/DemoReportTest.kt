package com.tongdian.bijia.core

import com.tongdian.bijia.core.demo.DemoData
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.pricing.Comparer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * 端到端跑一遍演示数据，并把人类可读的报告写到 app/build/demo-report.txt。
 * 这个测试同时充当「整条链路没坏」的冒烟测试。
 */
class DemoReportTest {

    @Test
    fun `write demo report`() {
        val m = DemoData.meituanBasket()
        val t = DemoData.taobaoBasket()
        val r = Comparer.compare(m, t, now = 0L)

        val f = fun(v: Double) = String.format(Locale.US, "%.2f", v)

        val sb = StringBuilder()
        sb.appendLine("=== 同店比价 · 端到端演示 ===")
        sb.appendLine("店铺: ${m.shop.name}")
        sb.appendLine()
        sb.appendLine("美团外卖  商品 ${f(r.meituan.itemsSubtotal)}  打包 ${f(r.meituan.packagingFee)}  配送 ${f(r.meituan.deliveryFee)}  满减 -${f(r.meituan.tierOff)}  合计 ${f(r.meituan.total)}")
        sb.appendLine("淘宝闪购  商品 ${f(r.taobao.itemsSubtotal)}  打包 ${f(r.taobao.packagingFee)}  配送 ${f(r.taobao.deliveryFee)}  满减 -${f(r.taobao.tierOff)}  合计 ${f(r.taobao.total)}")
        sb.appendLine()
        sb.appendLine("单件对比:")
        for (v in r.verdicts) {
            val who = when (v.cheaper) {
                Platform.MEITUAN -> "美团更便宜"
                Platform.TAOBAO -> "闪购更便宜"
                null -> "持平"
            }
            val note = v.note?.let { "  [$it]" } ?: ""
            sb.appendLine(
                "  - ${v.label}\n" +
                    "      美团 ${f(v.meituanUnit ?: 0.0)}/${v.meituanBasis}   闪购 ${f(v.taobaoUnit ?: 0.0)}/${v.taobaoBasis}   -> $who ${f(Math.abs(v.deltaPct))}%$note"
            )
        }
        sb.appendLine()
        if (r.unmatchedMeituan.isNotEmpty() || r.unmatchedTaobao.isNotEmpty()) {
            sb.appendLine("没配上对: 美团=${r.unmatchedMeituan} 闪购=${r.unmatchedTaobao}")
        }
        val split = r.split
        sb.appendLine("结论: " + when (r.winner) {
            Platform.MEITUAN -> "全在美团下单，比闪购省 ${f(r.gap)}"
            Platform.TAOBAO -> "全在闪购下单，比美团省 ${f(r.gap)}"
            null -> "两边差不多"
        })
        if (split != null) {
            sb.appendLine("拆单: 美团 ${f(split.meituan.total)} + 闪购 ${f(split.taobao.total)} = ${f(split.total)}")
            sb.appendLine("      美团买: ${split.meituanItems}")
            sb.appendLine("      闪购买: ${split.taobaoItems}")
            sb.appendLine("      相对最优单平台可省: ${f(split.savesVsBestSingle)}  (${split.note})")
        }
        if (r.note.isNotBlank()) sb.appendLine("备注: ${r.note}")

        val text = sb.toString()
        println(text)
        val out = File("build/demo-report.txt")
        out.parentFile.mkdirs()
        out.writeText(text, Charsets.UTF_8)

        assertEquals(5, r.verdicts.size)
        assertEquals(true, out.exists())
    }
}
