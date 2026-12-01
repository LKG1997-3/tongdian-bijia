package com.tongdian.bijia.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.DiscountTier
import java.util.Locale

private fun priceText(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v)

@Composable
fun EditScreen(vm: CompareViewModel) {
    val p = vm.editingPlatform
    val items = vm.itemsFor(p)
    val fees = vm.feesFor(p)

    var editIndex by remember { mutableStateOf<Int?>(null) }
    var addMode by remember { mutableStateOf(false) }
    var showFees by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Header(
            title = "${p.cn} · 清单",
            subtitle = "核对识别结果，改完点底部按钮",
            onBack = { vm.back() },
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                CardBox {
                    OutlinedTextField(
                        value = vm.shopFor(p),
                        onValueChange = { vm.setShop(p, it) },
                        label = { Text("店铺名（两边要写成同一家）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (items.isEmpty()) {
                item {
                    CardBox {
                        Text("还没有商品", fontWeight = FontWeight.SemiBold)
                        Text(
                            "可以加一件，或者回首页用截图识别。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            itemsIndexed(items) { index, item ->
                ItemRow(
                    item = item,
                    onClick = { editIndex = index },
                    onDelete = { vm.deleteItem(p, index) },
                )
            }

            item {
                FeesCard(fees) { showFees = true }
            }

            item {
                OutlinedButton(
                    onClick = { addMode = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 3.dp))
                    Text("加一件商品")
                }
            }
        }

        Surface(shadowElevation = 8.dp) {
            Button(
                onClick = { vm.back() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp),
            ) {
                Text("用这个清单", fontWeight = FontWeight.Bold)
            }
        }
    }

    val initial = editIndex?.let { items.getOrNull(it) }
    if (addMode || initial != null) {
        ItemDialog(
            initial = initial,
            onDismiss = {
                addMode = false
                editIndex = null
            },
            onConfirm = { item ->
                vm.upsertItem(p, editIndex, item)
                addMode = false
                editIndex = null
            },
        )
    }

    if (showFees) {
        FeesDialog(
            initial = fees,
            onDismiss = { showFees = false },
            onConfirm = {
                vm.setFees(p, it)
                showFees = false
            },
        )
    }
}

@Composable
private fun ItemRow(item: CartItem, onClick: () -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${money(item.price)} × ${item.qty} = ${money(item.lineTotal)}" +
                        if (item.spec.isNotBlank()) "  ·  ${item.spec}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClick) {
                Icon(Icons.Filled.Edit, contentDescription = "编辑")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除")
            }
        }
    }
}

@Composable
private fun FeesCard(fees: Fees, onClick: () -> Unit) {
    CardBox(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("费用与满减", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "打包 ${money(fees.packaging)} · 配送 ${money(fees.delivery)} · 券 ${money(fees.coupon)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (fees.tiers.isNotEmpty()) {
                    Text(
                        "满减：" + fees.tiers.joinToString("，") { "满${priceText(it.threshold)}减${priceText(it.off)}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        "还没设置满减，点这里加",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Icon(Icons.Filled.Edit, contentDescription = null)
        }
    }
}

@Composable
private fun ItemDialog(
    initial: CartItem?,
    onDismiss: () -> Unit,
    onConfirm: (CartItem) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var price by remember { mutableStateOf(initial?.price?.let { priceText(it) } ?: "") }
    var qty by remember { mutableStateOf((initial?.qty ?: 1).toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "加一件商品" else "改商品") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("商品名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("单价（元）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it },
                    label = { Text("数量") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                val err = error
                if (err != null) {
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pv = price.toDoubleOrNull()
                val qv = qty.toIntOrNull()
                when {
                    name.isBlank() -> error = "商品名不能为空"
                    pv == null || pv < 0 -> error = "单价填数字，比如 2.5"
                    qv == null || qv < 1 -> error = "数量至少 1"
                    else -> {
                        error = null
                        onConfirm(
                            CartItem(
                                name = name.trim(),
                                spec = initial?.spec.orEmpty(),
                                price = pv,
                                qty = qv,
                            )
                        )
                    }
                }
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun FeesDialog(
    initial: Fees,
    onDismiss: () -> Unit,
    onConfirm: (Fees) -> Unit,
) {
    var pack by remember { mutableStateOf(priceText(initial.packaging)) }
    var delivery by remember { mutableStateOf(priceText(initial.delivery)) }
    var coupon by remember { mutableStateOf(priceText(initial.coupon)) }
    var tiers by remember {
        mutableStateOf(initial.tiers.joinToString("，") { "${priceText(it.threshold)}:${priceText(it.off)}" })
    }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("费用与满减") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pack,
                    onValueChange = { pack = it },
                    label = { Text("打包费") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = delivery,
                    onValueChange = { delivery = it },
                    label = { Text("配送费") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = coupon,
                    onValueChange = { coupon = it },
                    label = { Text("红包/店铺券（直接抵扣金额）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tiers,
                    onValueChange = { tiers = it },
                    label = { Text("满减，格式 30:3，80:12") },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                val err = error
                if (err != null) {
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pk = pack.toDoubleOrNull()
                val dl = delivery.toDoubleOrNull()
                val cp = coupon.toDoubleOrNull() ?: 0.0
                if (pk == null || pk < 0) {
                    error = "打包费填数字，没有就填 0"
                    return@TextButton
                }
                if (dl == null || dl < 0) {
                    error = "配送费填数字，没有就填 0"
                    return@TextButton
                }
                val parsed = parseTiers(tiers)
                if (parsed == null) {
                    error = "满减格式不对，示例：30:3，80:12"
                    return@TextButton
                }
                error = null
                onConfirm(Fees(packaging = pk, delivery = dl, coupon = cp, tiers = parsed))
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** "30:3，80:12" -> [DiscountTier(30,3), DiscountTier(80,12)]；格式不对返回 null */
private fun parseTiers(raw: String): List<DiscountTier>? {
    val text = raw.trim()
    if (text.isEmpty()) return emptyList()
    val parts = text.split(',', '，', ';', '；').map { it.trim() }.filter { it.isNotEmpty() }
    val out = ArrayList<DiscountTier>(parts.size)
    for (part in parts) {
        val nums = Regex("\\d+(?:\\.\\d+)?").findAll(part).mapNotNull { it.value.toDoubleOrNull() }.toList()
        if (nums.size < 2) return null
        val threshold = nums[0]
        val off = nums[1]
        if (threshold <= 0 || off <= 0) return null
        out.add(DiscountTier(threshold, off))
    }
    return out.sortedBy { it.threshold }
}
