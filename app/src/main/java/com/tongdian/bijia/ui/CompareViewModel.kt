package com.tongdian.bijia.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tongdian.bijia.a11y.CartAccessibilityService
import com.tongdian.bijia.core.demo.DemoData
import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.DiscountTier
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.ShopInfo
import com.tongdian.bijia.core.model.round2
import com.tongdian.bijia.core.parse.ParsedCart
import com.tongdian.bijia.core.parse.RowGrouper
import com.tongdian.bijia.core.parse.ShopParser
import com.tongdian.bijia.core.pricing.Comparer
import com.tongdian.bijia.core.report.ReportText
import com.tongdian.bijia.data.DraftRepo
import com.tongdian.bijia.data.FeesData
import com.tongdian.bijia.data.HistoryEntry
import com.tongdian.bijia.data.HistoryStore
import com.tongdian.bijia.ocr.OcrEngine
import kotlinx.coroutines.launch
import java.util.UUID

enum class Route { HOME, EDIT, RESULT, HISTORY, SETTINGS }

data class Fees(
    val packaging: Double = 0.0,
    val delivery: Double = 0.0,
    val coupon: Double = 0.0,
    val tiers: List<DiscountTier> = emptyList(),
)

class CompareViewModel(app: Application) : AndroidViewModel(app) {

    private val ocr = OcrEngine(app)
    private val store = HistoryStore(app)

    var route by mutableStateOf(Route.HOME)
        private set

    var editingPlatform by mutableStateOf(Platform.MEITUAN)
        private set

    var busy by mutableStateOf(false)
        private set

    var toast by mutableStateOf<String?>(null)
        private set

    var meituanShop by mutableStateOf("")
    var taobaoShop by mutableStateOf("")

    var meituanItems by mutableStateOf<List<CartItem>>(emptyList())
        private set
    var taobaoItems by mutableStateOf<List<CartItem>>(emptyList())
        private set

    var meituanFees by mutableStateOf(Fees())
        private set
    var taobaoFees by mutableStateOf(Fees())
        private set

    var warnings by mutableStateOf<List<String>>(emptyList())
        private set

    var result by mutableStateOf<ComparisonResult?>(null)
        private set

    var history by mutableStateOf<List<HistoryEntry>>(emptyList())
        private set

    init {
        history = store.load()
    }

    // ---------- 落盘同步 ----------

    /** 从 DraftRepo 拉回清单（悬浮按钮在别的进程态里改过它） */
    fun refreshFromDraft() = pullFromRepo()

    private fun pullFromRepo() {
        val d = DraftRepo.get()
        meituanShop = d.meituanShop
        taobaoShop = d.taobaoShop
        meituanItems = d.meituanItems
        taobaoItems = d.taobaoItems
        meituanFees = d.meituanFees.toFees()
        taobaoFees = d.taobaoFees.toFees()
    }

    private fun pushToRepo() {
        DraftRepo.update {
            it.copy(
                meituanShop = meituanShop,
                taobaoShop = taobaoShop,
                meituanItems = meituanItems,
                taobaoItems = taobaoItems,
                meituanFees = meituanFees.toData(),
                taobaoFees = taobaoFees.toData(),
            )
        }
    }

    // ---------- 导航 ----------

    fun go(target: Route) {
        route = target
    }

    fun back() {
        route = when (route) {
            Route.EDIT -> Route.HOME
            Route.RESULT -> Route.HOME
            else -> Route.HOME
        }
    }

    fun openEdit(platform: Platform) {
        editingPlatform = platform
        route = Route.EDIT
    }

    fun consumeToast() {
        toast = null
    }

    fun notify(msg: String) {
        toast = msg
    }

    // ---------- 数据读取 ----------

    fun itemsFor(p: Platform): List<CartItem> =
        if (p == Platform.MEITUAN) meituanItems else taobaoItems

    fun feesFor(p: Platform): Fees =
        if (p == Platform.MEITUAN) meituanFees else taobaoFees

    fun shopFor(p: Platform): String =
        if (p == Platform.MEITUAN) meituanShop else taobaoShop

    fun basketFor(p: Platform): Basket = Basket(
        shop = ShopInfo(platform = p, name = shopFor(p)),
        items = itemsFor(p),
        packagingFee = feesFor(p).packaging,
        deliveryFee = feesFor(p).delivery,
        tiers = feesFor(p).tiers,
        couponOff = feesFor(p).coupon,
    )

    val canCompare: Boolean get() = meituanItems.isNotEmpty() && taobaoItems.isNotEmpty()

    val shareText: String get() = result?.let { ReportText.of(it) }.orEmpty()

    // ---------- 识别 ----------

    fun recognize(uri: Uri, platform: Platform) {
        if (busy) return
        viewModelScope.launch {
            busy = true
            try {
                val res = ocr.recognize(uri)
                val parsed = ShopParser.parse(res.rows(), platform)
                applyParsed(parsed, platform)
                toast = if (parsed.items.isEmpty()) {
                    "没认出商品，可以换张图或手动录入"
                } else {
                    "识别到 ${parsed.items.size} 件商品，记得核对一下"
                }
                editingPlatform = platform
                route = Route.EDIT
            } catch (e: Exception) {
                toast = "识别失败：${e.message ?: "图片可能打不开"}"
            } finally {
                busy = false
            }
        }
    }

    /** 实验性：从无障碍服务抓当前屏幕文字 */
    fun captureFromScreen(platform: Platform) {
        if (!CartAccessibilityService.isConnected()) {
            toast = "还没开启无障碍权限。去「设置 → 无障碍 → 同店比价」打开后再试。"
            return
        }
        val lines = CartAccessibilityService.capture()
        if (lines.isEmpty()) {
            toast = "这个页面上没读到文字（部分页面用了自绘控件，读不到）"
            return
        }
        val parsed = ShopParser.parse(RowGrouper.group(lines), platform)
        applyParsed(parsed, platform)
        editingPlatform = platform
        route = Route.EDIT
        toast = "从屏幕读到 ${parsed.items.size} 件商品"
    }

    private fun applyParsed(parsed: ParsedCart, platform: Platform) {
        when (platform) {
            Platform.MEITUAN -> {
                meituanShop = parsed.shopName
                meituanItems = parsed.items
                meituanFees = meituanFees.copy(
                    packaging = parsed.packagingFee,
                    delivery = parsed.deliveryFee,
                    tiers = parsed.tiers,
                )
            }

            Platform.TAOBAO -> {
                taobaoShop = parsed.shopName
                taobaoItems = parsed.items
                taobaoFees = taobaoFees.copy(
                    packaging = parsed.packagingFee,
                    delivery = parsed.deliveryFee,
                    tiers = parsed.tiers,
                )
            }
        }
        warnings = parsed.warnings
        pushToRepo()
    }

    fun loadDemo() {
        val m = DemoData.parsedMeituan()
        val t = DemoData.parsedTaobao()
        applyParsed(m, Platform.MEITUAN)
        applyParsed(t, Platform.TAOBAO)
        toast = "已填入示例数据，直接点「开始比价」看效果"
    }

    // ---------- 编辑 ----------

    fun setShop(platform: Platform, name: String) {
        if (platform == Platform.MEITUAN) meituanShop = name else taobaoShop = name
        pushToRepo()
    }

    fun setFees(platform: Platform, fees: Fees) {
        if (platform == Platform.MEITUAN) meituanFees = fees else taobaoFees = fees
        pushToRepo()
    }

    fun upsertItem(platform: Platform, index: Int?, item: CartItem) {
        val list = itemsFor(platform).toMutableList()
        if (index == null) list.add(item) else if (index in list.indices) list[index] = item
        if (platform == Platform.MEITUAN) meituanItems = list else taobaoItems = list
        pushToRepo()
    }

    fun deleteItem(platform: Platform, index: Int) {
        val list = itemsFor(platform).toMutableList()
        if (index in list.indices) list.removeAt(index)
        if (platform == Platform.MEITUAN) meituanItems = list else taobaoItems = list
        pushToRepo()
    }

    fun clearSide(platform: Platform) {
        if (platform == Platform.MEITUAN) meituanItems = emptyList() else taobaoItems = emptyList()
        pushToRepo()
    }

    /** 悬浮按钮读到的商品：去重后并入对应清单 */
    fun autoAdd(platform: Platform, item: CartItem, shopName: String) {
        val cur = itemsFor(platform).toMutableList()
        val dup = cur.any { it.name == item.name && it.price == item.price }
        if (!dup) cur.add(item)
        if (platform == Platform.MEITUAN) meituanItems = cur else taobaoItems = cur
        if (shopName.isNotBlank() && shopFor(platform).isBlank()) setShop(platform, shopName)
        pushToRepo()
    }

    /** 整边替换：闪购侧是用美团清单逐件对出来的，不该和上一次的残留混在一起 */
    fun setItems(platform: Platform, items: List<CartItem>, shopName: String) {
        if (platform == Platform.MEITUAN) meituanItems = items else taobaoItems = items
        if (shopName.isNotBlank()) setShop(platform, shopName)
        pushToRepo()
    }

    // ---------- 比价 ----------

    fun compare() {
        if (!canCompare) {
            toast = "两边都要有商品才能比价"
            return
        }
        result = Comparer.compare(basketFor(Platform.MEITUAN), basketFor(Platform.TAOBAO))
        route = Route.RESULT
    }

    fun saveCurrent() {
        val r = result ?: return
        val entry = HistoryEntry(
            id = UUID.randomUUID().toString(),
            title = r.meituanShop.ifBlank { "比价" },
            createdAt = r.createdAt,
            winner = r.winner,
            meituanTotal = r.meituan.total,
            taobaoTotal = r.taobao.total,
            saved = round2(kotlin.math.abs(r.meituan.total - r.taobao.total)),
            result = r,
        )
        history = store.add(entry)
        toast = "已保存到记录"
    }

    fun deleteHistory(id: String) {
        history = store.remove(id)
    }

    fun clearHistory() {
        history = store.clear()
    }

    fun openHistory(entry: HistoryEntry) {
        result = entry.result
        route = Route.RESULT
    }

    override fun onCleared() {
        ocr.close()
        super.onCleared()
    }
}
private fun Fees.toData(): FeesData = FeesData(
    packaging = packaging,
    delivery = delivery,
    coupon = coupon,
    tiers = tiers,
)

private fun FeesData.toFees(): Fees = Fees(
    packaging = packaging,
    delivery = delivery,
    coupon = coupon,
    tiers = tiers,
)