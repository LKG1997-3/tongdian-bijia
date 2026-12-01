package com.tongdian.bijia.data

import android.content.Context
import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.DiscountTier
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.ShopInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class FeesData(
    val packaging: Double = 0.0,
    val delivery: Double = 0.0,
    val coupon: Double = 0.0,
    val tiers: List<DiscountTier> = emptyList(),
)

@Serializable
data class Draft(
    val meituanShop: String = "",
    val taobaoShop: String = "",
    val meituanItems: List<CartItem> = emptyList(),
    val taobaoItems: List<CartItem> = emptyList(),
    val meituanFees: FeesData = FeesData(),
    val taobaoFees: FeesData = FeesData(),
) {
    fun items(platform: Platform) = if (platform == Platform.MEITUAN) meituanItems else taobaoItems

    fun fees(platform: Platform) = if (platform == Platform.MEITUAN) meituanFees else taobaoFees

    fun shop(platform: Platform) = if (platform == Platform.MEITUAN) meituanShop else taobaoShop

    fun basket(platform: Platform): Basket = Basket(
        shop = ShopInfo(platform = platform, name = shop(platform)),
        items = items(platform),
        packagingFee = fees(platform).packaging,
        deliveryFee = fees(platform).delivery,
        tiers = fees(platform).tiers,
        couponOff = fees(platform).coupon,
    )

    fun withItems(platform: Platform, items: List<CartItem>): Draft =
        if (platform == Platform.MEITUAN) copy(meituanItems = items) else copy(taobaoItems = items)

    fun withShop(platform: Platform, name: String): Draft =
        if (platform == Platform.MEITUAN) copy(meituanShop = name) else copy(taobaoShop = name)

    fun withFees(platform: Platform, fees: FeesData): Draft =
        if (platform == Platform.MEITUAN) copy(meituanFees = fees) else copy(taobaoFees = fees)
}

/**
 * 采集清单的落盘存储。
 *
 * 悬浮按钮运行在无障碍服务里，随时可能在 App 进程被回收之后被调用；
 * 清单只放内存的话，切一次后台就可能全没了（实测过：重装/切应用后点按钮提示「先去美团点一次」）。
 */
object DraftRepo {

    private const val FILE_NAME = "draft.json"

    private var appContext: Context? = null
    private var cache: Draft? = null
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun init(ctx: Context) {
        if (appContext == null) {
            appContext = ctx.applicationContext
            cache = read()
        }
    }

    @Synchronized
    fun get(): Draft {
        cache?.let { return it }
        val loaded = read()
        cache = loaded
        return loaded
    }

    @Synchronized
    fun update(block: (Draft) -> Draft): Draft {
        val next = block(get())
        cache = next
        write(next)
        return next
    }

    fun clear() {
        update { Draft() }
    }

    private fun file(): File? = appContext?.let { File(it.filesDir, FILE_NAME) }

    private fun read(): Draft {
        val f = file() ?: return Draft()
        return runCatching {
            if (f.exists()) json.decodeFromString<Draft>(f.readText()) else Draft()
        }.getOrDefault(Draft())
    }

    private fun write(draft: Draft) {
        val f = file() ?: return
        runCatching { f.writeText(json.encodeToString(draft)) }
    }
}
