package com.tongdian.bijia.ui

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.tongdian.bijia.BuildConfig
import com.tongdian.bijia.a11y.CartAccessibilityService

@Composable
fun SettingsScreen(vm: CompareViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var a11yOn by remember { mutableStateOf(CartAccessibilityService.isConnected()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                a11yOn = CartAccessibilityService.isConnected()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Header(title = "设置", subtitle = "全部功能都不联网", onBack = { vm.back() })

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CardBox {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("读取屏幕文字（实验性）", fontWeight = FontWeight.SemiBold)
                        Text(
                            "开启后，可以在 App 里一键读当前页面的商品文字，省掉截图。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = a11yOn,
                        onCheckedChange = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }.onFailure { vm.notify("打不开无障碍设置") }
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            "用之前请看清楚",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            "1. 这条通道默认关闭，只有你手动开启并在 App 里点按钮时才会读一次；不做后台监听、不自动点击、不把内容发出去。\n" +
                                "2. 这种用法不符合应用商店对无障碍权限的定位，只适合自己装着用，别上架。\n" +
                                "3. 美团/淘宝改版后大概率会失效，失效就用截图识别，那个更稳。\n" +
                                "4. 频繁自动读取可能触发平台风控，请自己把握频率。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .onFailure { vm.notify("打不开无障碍设置") }
                }) { Text("打开系统无障碍设置") }
            }

            CardBox {
                Text("关于", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "同店比价 v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "做的事：把两边截图里的商品认出来，拉平规格算单价，把打包费/配送费/满减算进到手价，最后告诉你哪边便宜、要不要拆单。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "隐私：图片只在本机识别，识别完就丢了；记录存在应用私有目录，卸载即清空；没有账号，没有统计。App 代码里没有任何联网调用（APK 里的 INTERNET 权限是 ML Kit 依赖自带的），开飞行模式功能照常。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "声明：本工具只是替你自己算账，不抓取平台数据、不绕过任何限制；价格以你截图那一刻为准。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(
                onClick = { vm.loadDemo() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("用示例数据试一次") }

            Spacer(Modifier.height(24.dp))
        }
    }
}
