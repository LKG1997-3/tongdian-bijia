package com.tongdian.bijia.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.PriceBreakdown
import com.tongdian.bijia.core.model.SplitPlan
import kotlin.math.abs

@Composable
fun ResultScreen(vm: CompareViewModel) {
    val r = vm.result
    if (r == null) {
        Column(Modifier.fillMaxSize()) {
            Header(title = "比价结果", onBack = { vm.back() })
            Text("还没有结果", modifier = Modifier.padding(16.dp))
        }
        return
    }

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Header(title = "比价结果", subtitle = r.meituanShop, onBack = { vm.back() }) {
            IconButton(onClick = { vm.saveCurrent() }) {
                Icon(Icons.Filled.Save, contentDescription = "保存")
            }
            IconButton(onClick = {
                val text = vm.shareText
                if (text.isBlank()) {
                    vm.notify("没有可分享的内容")
                } else {
                    runCatching {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "分享比价结果"))
                    }.onFailure { vm.notify("分享失败：${it.message}") }
                }
            }) {
                Icon(Icons.Filled.Share, contentDescription = "分享")
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WinnerCard(r)
            BreakdownCard("美团外卖", r.meituan, Color(0xFFFFF3E0))
            BreakdownCard("淘宝闪购", r.taobao, Color(0xFFFFEBEE))

            if (r.verdicts.isNotEmpty()) VerdictCard(r)
            r.split?.let { SplitCard(it) }
            if (r.unmatchedMeituan.isNotEmpty() || r.unmatchedTaobao.isNotEmpty()) UnmatchedCard(r)

            if (r.note.isNotBlank()) {
                CardBox {
                    Text("说明", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        r.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.saveCurrent() }, modifier = Modifier.weight(1f)) { Text("保存记录") }
                OutlinedButton(onClick = { vm.go(Route.HOME) }, modifier = Modifier.weight(1f)) { Text("再比一次") }
            }

            Text(
                "识别和计算都在本机完成，价格以你截图那一刻为准，下单前请再核对。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun WinnerCard(r: ComparisonResult) {
    val split = r.split
    val singleBest = minOf(r.meituan.total, r.taobao.total)
    val splitWins = split != null && split.total < singleBest - 0.004
    val headline: String
    val sub: String
    if (splitWins && split != null) {
        headline = "拆单最省 ${money(split.total)}"
        sub = "比全在 ${if (r.meituan.total <= r.taobao.total) "美团" else "闪购"} 少花 ${money(singleBest - split.total)}"
    } else {
        when (r.winner) {
            Platform.MEITUAN -> {
                headline = "美团外卖更省 ${money(r.gap)}"
                sub = "同样的东西，在闪购要多花一点"
            }

            Platform.TAOBAO -> {
                headline = "淘宝闪购更省 ${money(r.gap)}"
                sub = "同样的东西，在美团要多花一点"
            }

            null -> {
                headline = "两边到手价一样"
                sub = "差 ${money(r.gap)}，可以看哪边配送快"
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                headline,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TotalChip("美团外卖", r.meituan.total, r.winner == Platform.MEITUAN, Modifier.weight(1f))
                TotalChip("淘宝闪购", r.taobao.total, r.winner == Platform.TAOBAO, Modifier.weight(1f))
                if (split != null) {
                    TotalChip("拆单", split.total, splitWins, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TotalChip(label: String, value: Double, best: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (best) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
        Column(Modifier.padding(vertical = 8.dp, horizontal = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(money(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (best) Text("最低", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BreakdownCard(title: String, b: PriceBreakdown, tint: Color) {
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = tint) {
                Text(
                    title,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LabelValue("商品小计", money(b.itemsSubtotal))
        LabelValue("打包费", "+ " + money(b.packagingFee))
        LabelValue("配送费", "+ " + money(b.deliveryFee))
        LabelValue("满减", "- " + money(b.tierOff))
        if (b.couponOff > 0) LabelValue("红包/券", "- " + money(b.couponOff))
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        LabelValue("到手价", money(b.total), bold = true)
    }
}

@Composable
private fun VerdictCard(r: ComparisonResult) {
    CardBox {
        Text("逐件对比", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        for (v in r.verdicts) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(v.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "美团 ${money(v.meituanUnit ?: 0.0)}/${v.meituanBasis}  ·  闪购 ${money(v.taobaoUnit ?: 0.0)}/${v.taobaoBasis}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    v.note?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
                val (label, color) = when (v.cheaper) {
                    Platform.MEITUAN -> "美团 -${percent(abs(v.deltaPct))}" to MaterialTheme.colorScheme.tertiary
                    Platform.TAOBAO -> "闪购 -${percent(abs(v.deltaPct))}" to MaterialTheme.colorScheme.primary
                    null -> "持平" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(shape = RoundedCornerShape(8.dp), color = color.copy(alpha = 0.12f)) {
                    Text(
                        label,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            HorizontalDivider()
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "「每100g / 每100ml / 每件」是把规格拉平后的单价，包装大小不同也能比。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SplitCard(split: SplitPlan) {
    val wins = split.savesVsBestSingle > 0.004
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("拆单建议", fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(
                if (wins) "能省 ${money(split.savesVsBestSingle)}" else "不划算",
                style = MaterialTheme.typography.labelLarge,
                color = if (wins) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (wins) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        SplitLine("美团下单", split.meituanItems, split.meituan.total)
        SplitLine("闪购下单", split.taobaoItems, split.taobao.total)
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        LabelValue("两单合计", money(split.total), bold = true)
        Spacer(Modifier.height(4.dp))
        Text(
            split.note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "注意：拆成两单要付两次配送/打包费，满减也会按各单重新算，上面已经把这两笔算进去了。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SplitLine(title: String, items: List<String>, total: Double) {
    if (items.isEmpty()) return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text("$title（${money(total)}）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                items.joinToString("、"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun UnmatchedCard(r: ComparisonResult) {
    CardBox {
        Text("没配上对的商品", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        if (r.unmatchedMeituan.isNotEmpty()) {
            Text("只在美团有：", style = MaterialTheme.typography.bodySmall)
            r.unmatchedMeituan.forEach {
                Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (r.unmatchedTaobao.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("只在闪购有：", style = MaterialTheme.typography.bodySmall)
            r.unmatchedTaobao.forEach {
                Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "可能是名字写法差太多，或者对面确实没这个商品。这些没参与单价对比，但算总价时还留在原来那家。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
