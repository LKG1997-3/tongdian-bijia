package com.tongdian.bijia.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tongdian.bijia.a11y.CartAccessibilityService
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.pricing.Pricing
import com.tongdian.bijia.data.Prefs

@Composable
fun HomeScreen(vm: CompareViewModel) {
    var pending by remember { mutableStateOf(Platform.MEITUAN) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.recognize(uri, pending)
    }

    fun pick(p: Platform) {
        pending = p
        runCatching {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure { vm.notify("打不开相册：${it.message}") }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Header(title = "同店比价", subtitle = "同一家店，两边到手价谁更低") {
            IconButton(onClick = { vm.go(Route.HISTORY) }) {
                Icon(Icons.Filled.History, contentDescription = "历史记录")
            }
            IconButton(onClick = { vm.go(Route.SETTINGS) }) {
                Icon(Icons.Filled.Settings, contentDescription = "设置")
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HowItWorksCard()

            OneTapCard(vm)

            PlatformCard(Platform.MEITUAN, vm) { pick(Platform.MEITUAN) }
            PlatformCard(Platform.TAOBAO, vm) { pick(Platform.TAOBAO) }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = { vm.compare() },
                enabled = vm.canCompare,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    text = if (vm.canCompare) "开始比价" else "两边都有商品才能比",
                    fontWeight = FontWeight.Bold,
                )
            }

            OutlinedButton(onClick = { vm.loadDemo() }, modifier = Modifier.fillMaxWidth()) {
                Text("用示例数据看效果")
            }

            if (vm.warnings.isNotEmpty()) {
                CardBox {
                    Text(
                        "识别提示",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.height(6.dp))
                    vm.warnings.forEach { w ->
                        Text(
                            "· $w",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun HowItWorksCard() {
    CardBox {
        Text("怎么用", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        StepRow("1", "在美团外卖购物车截一张图，导入 → 自动认出商品、单价、数量")
        StepRow("2", "在淘宝闪购同一家店截一张商品列表图，导入")
        StepRow("3", "点「开始比价」：逐件比单价、算到手总价、给拆单建议")
        Spacer(Modifier.height(6.dp))
        Text(
            "全程离线识别，不登录、不上传。截图从系统相册选，不用给存储权限。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StepRow(n: String, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                n,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.padding(horizontal = 4.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun PlatformCard(p: Platform, vm: CompareViewModel, onPick: () -> Unit) {
    val items = vm.itemsFor(p)
    val fees = vm.feesFor(p)
    val total = Pricing.forBasket(vm.basketFor(p)).total
    val tint = if (p == Platform.MEITUAN) Color(0xFFFFE2B8) else Color(0xFFFFD5CF)

    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = tint) {
                Text(
                    p.cn,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.weight(1f))
            Text("${items.size} 件商品", style = MaterialTheme.typography.labelLarge)
        }

        Spacer(Modifier.height(10.dp))

        Text(
            vm.shopFor(p).ifBlank { "店名还没填" },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "打包 ${money(fees.packaging)} · 配送 ${money(fees.delivery)} · 预计到手 ${money(total)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPick) { Text("截图识别") }
            OutlinedButton(onClick = { vm.openEdit(p) }) {
                Text(if (items.isEmpty()) "手动录入" else "编辑清单")
            }
            if (items.isNotEmpty()) {
                TextButton(onClick = { vm.clearSide(p) }) { Text("清空") }
            }
        }
    }
}

@Composable
private fun OneTapCard(vm: CompareViewModel) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.floating(ctx)) }
    val connected = CartAccessibilityService.isConnected()

    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "一键采集（悬浮按钮）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "开启后屏幕上会多一个「比」按钮：在美团购物车点一下收下商品，切到淘宝闪购同店再点一下，直接出比价。全程不截图。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = on,
                onCheckedChange = { v ->
                    on = v
                    CartAccessibilityService.setFloating(ctx, v)
                    if (v && !CartAccessibilityService.isConnected()) {
                        vm.notify("去系统设置里打开「同店比价」的无障碍权限，按钮就会出现")
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }.onFailure { vm.notify("打不开无障碍设置") }
                    }
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (connected) "无障碍：已开启，切到美团或淘宝就能点按钮"
            else "无障碍：未开启，需要你手动开一次",
            style = MaterialTheme.typography.labelSmall,
            color = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
    }
}
