package com.tongdian.bijia.core.report

import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.Platform
import java.util.Locale
import kotlin.math.abs

/** 把结果拼成可以直接发微信的纯文本 */
object ReportText {

    private fun yuan(v: Double): String = String.format(Locale.US, "¥%.2f", v)

    fun of(r: ComparisonResult): String {
        val sb = StringBuilder()
        val shop = r.meituanShop.ifBlank { "这家店" }
        sb.appendLine("【同店比价】$shop")
        sb.appendLine()
        sb.appendLine("美团外卖：${yuan(r.meituan.total)}（含打包${yuan(r.meituan.packagingFee)} + 配送${yuan(r.meituan.deliveryFee)} - 满减${yuan(r.meituan.tierOff)}）")
        sb.appendLine("淘宝闪购：${yuan(r.taobao.total)}（含打包${yuan(r.taobao.packagingFee)} + 配送${yuan(r.taobao.deliveryFee)} - 满减${yuan(r.taobao.tierOff)}）")
        sb.appendLine()
        when (r.winner) {
            Platform.MEITUAN -> sb.appendLine("结论：美团便宜 ${yuan(r.gap)}")
            Platform.TAOBAO -> sb.appendLine("结论：淘宝闪购便宜 ${yuan(r.gap)}")
            null -> sb.appendLine("结论：两边到手价基本一样")
        }
        if (r.verdicts.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("单件差价：")
            for (v in r.verdicts) {
                val tag = when (v.cheaper) {
                    Platform.MEITUAN -> "美团 -${String.format(Locale.US, "%.0f", abs(v.deltaPct))}%"
                    Platform.TAOBAO -> "闪购 -${String.format(Locale.US, "%.0f", abs(v.deltaPct))}%"
                    null -> "持平"
                }
                sb.appendLine("· ${v.label}：$tag")
            }
        }
        val split = r.split
        if (split != null && split.savesVsBestSingle > 0.01) {
            sb.appendLine()
            sb.appendLine("拆单更省 ${yuan(split.savesVsBestSingle)}：")
            if (split.meituanItems.isNotEmpty()) sb.appendLine("  美团买：" + split.meituanItems.joinToString("、"))
            if (split.taobaoItems.isNotEmpty()) sb.appendLine("  闪购买：" + split.taobaoItems.joinToString("、"))
        }
        if (r.note.isNotBlank()) {
            sb.appendLine()
            sb.appendLine(r.note)
        }
        sb.appendLine()
        sb.append("（本地识别，仅供参考，下单前请核对价格）")
        return sb.toString()
    }
}
