package com.tongdian.bijia.core.parse

import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.DiscountTier
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.round2

data class ParsedCart(
    val shopName: String = "",
    val items: List<CartItem> = emptyList(),
    val packagingFee: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val tiers: List<DiscountTier> = emptyList(),
    /** 这一页上识别到的所有店铺（美团购物车可以一车多店） */
    val stores: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val hasItems: Boolean get() = items.isNotEmpty()
}

/**
 * 把屏幕/OCR 出来的「行组」解析成购物车或商品列表。
 *
 * 真实结构（实测美团 12.x on HyperOS）：
 *   BossLi·高压锅盖码饭（高新万达店）   27分钟   4km     ← 店铺标题行，一车可以有多家
 *   野山椒香菜牛肉+高压锅盖码饭
 *   规格:1人份
 *   ¥ | 21. | 8 | 优惠价 | ¥32.8 | 1                    ← 价格被拆成多个控件
 *
 * 所以这里做三件事：拼回被拆碎的价格、认出店铺标题行并按店分组、把促销/数量碎片从商品名里剔掉。
 */
object ShopParser {

    private const val MAX_ITEMS = 200

    private val RE_FEE = Regex(
        "(打包费|包装费|配送费)\\s*[:：]?\\s*(?:¥|￥)?\\s*(\\d{1,4}(?:\\.\\d{1,2})?)"
    )

    private val RE_TIER = Regex(
        "满\\s*(\\d{1,4}(?:\\.\\d{1,2})?)\\s*元?\\s*减\\s*(\\d{1,4}(?:\\.\\d{1,2})?)"
    )

    /** 店铺标题行：「店名 + 27分钟 + 4km」 */
    private val RE_STORE_HEADER = Regex("\\d{1,3}\\s*分钟\\s*[\\d.]+\\s*km", RegexOption.IGNORE_CASE)

    private val NOISE = Regex(
        "(去结算|立即结算|立即购买|加入购物车|选择规格|合计|总计|小计|已选|继续选购|再逛逛|清空|购物车|" +
            "猜你喜欢|为你推荐|已售|月销|好评|评分|起送|预计送达|红包|优惠券|满减|共\\s*\\d+\\s*件|" +
            "以下商品|进店|关注|分享|客服|门店|全选)"
    )

    private val SHOP_HINT = Regex("(店|超市|便利店|仓储|旗舰|商户|餐厅|面馆|咖啡|药房|水果|生鲜)")

    private val RE_QTY_STEPPER = Regex("[-−]\\s*(\\d{1,3})\\s*\\+")
    private val RE_QTY_TOTAL = Regex("共\\s*(\\d{1,3})\\s*件")
    private val RE_ONLY_QTY = Regex("^\\d{1,3}\\s*(?:份|件|个)$")

    private val RE_SPEC = Regex(
        "\\d+(?:\\.\\d+)?\\s*(?:kg|g|ml|l|升|毫升|克|千克|斤|两)" +
            "(?:\\s*[*x×]\\s*\\d+)?" +
            "(?:\\s*(?:瓶|袋|包|罐|盒|支|片|个|件|枚|条|块|只|听|桶|杯|份|卷|抽|根|颗|粒|套|把|提))?",
        RegexOption.IGNORE_CASE
    )

    private val RE_SPEC_PREFIX = Regex("规\\s*格\\s*[:：]\\s*")

    /** 这一行里属于「价格行附属信息」的词，不能进商品名 */
    private val IGNORE_TOKENS = setOf(
        "优惠价", "原价", "现价", "特价", "折起", "起", "元", "份", "件", "个",
        "已优惠", "买贵必赔", "不参与其他优惠", "加入购物车", "选规格", "预估到手", "预估",
    )

    private val RE_PURE_NUMBER = Regex("^\\d{1,4}$")

    /** 外卖/闪购商品卡上的促销文案：商品名遇到这些词就截断，别把「月售300+ 8.63折」当成菜名 */
    private val NAME_CUT = Regex(
        "(月售|已售|本店|回头客|热销|销量|榜第|榜单|好评|评分|评价|预估|到手|起送|配送|折|券|抢|购|秒杀|限时|特价|满\\d|减\\d)"
    )

    /** 整行都是促销/统计信息，不该进商品名 */
    private val PROMO_START = Regex(
        "^(月售|已售|本店|预估|好评|评分|评价|起送|配送|券|抢|限时|特价|会员|新客|首单|收藏|领券|返|包邮)"
    )

    private val PROMO_ANY = Regex("(月售|已售|好评|评分|评价|榜第|回头客|预估到手)")

    private class Block(val name: String) {
        val items = ArrayList<CartItem>()
    }

    fun parse(
        rows: List<List<TextLine>>,
        platform: Platform,
        shopFallback: String = "",
    ): ParsedCart {
        val blocks = ArrayList<Block>()
        var current: Block? = null
        var packaging = 0.0
        var delivery = 0.0
        val tiers = ArrayList<DiscountTier>()
        val pending = ArrayList<String>()
        var looseShop = ""
        var lastQtySet = true
        val warnings = ArrayList<String>()

        fun currentBlock(): Block {
            current?.let { return it }
            val b = Block("")
            blocks.add(b)
            current = b
            return b
        }

        for (row in rows) {
            val pieces = RowTokens.split(row)
            if (pieces.isEmpty()) continue
            val clean = TextCleaner.clean(pieces.joinToString(" ") { it.text })
            if (clean.isBlank()) continue

            val fee = RE_FEE.find(clean)
            if (fee != null) {
                val value = fee.groupValues[2].toDoubleOrNull() ?: 0.0
                val kind = fee.groupValues[1]
                if (kind.startsWith("打包") || kind.startsWith("包装")) {
                    if (packaging == 0.0) packaging = round2(value)
                } else {
                    if (delivery == 0.0) delivery = round2(value)
                }
                continue
            }

            val tierMatches = RE_TIER.findAll(clean).toList()
            if (tierMatches.isNotEmpty()) {
                for (m in tierMatches) {
                    val threshold = m.groupValues[1].toDoubleOrNull() ?: 0.0
                    val off = m.groupValues[2].toDoubleOrNull() ?: 0.0
                    if (threshold > 0 && off > 0) tiers.add(DiscountTier(threshold, off))
                }
                continue
            }

            val header = RE_STORE_HEADER.find(clean)
            if (header != null) {
                val name = clean.substring(0, header.range.first).trim().trim('·', '-', ' ')
                pending.clear()
                lastQtySet = true
                if (name.length >= 2) {
                    current = Block(name)
                    blocks.add(current!!)
                }
                continue
            }

            if (NOISE.containsMatchIn(clean)) {
                pending.clear()
                continue
            }

            if (looseShop.isBlank() && blocks.sumOf { it.items.size } == 0 && clean.length in 2..25 &&
                SHOP_HINT.containsMatchIn(clean) && RowTokens.amounts(pieces).isEmpty() &&
                !PROMO_ANY.containsMatchIn(clean)
            ) {
                looseShop = clean
                pending.clear()
                continue
            }

            val amounts = RowTokens.amounts(pieces)
            val bare = if (amounts.isEmpty() && pieces.size == 1) {
                MoneyParser.wholeRowAmount(pieces[0].text)
            } else {
                null
            }
            val price = amounts.firstOrNull() ?: bare

            // 闪购商品卡：大字 ¥32.8 是标价，下面那行「¥22.8 预估到手」才是实际到手价。
            // 这一行没有商品名，直接改写上一件商品的价格，别当成新商品。
            if (price != null && pending.isEmpty() && clean.contains("预估到手")) {
                val block = current
                val last = block?.items?.lastOrNull()
                if (last != null) {
                    block.items[block.items.lastIndex] = last.copy(
                        price = round2(price),
                        originalPrice = last.price,
                    )
                    continue
                }
            }

            if (price != null) {
                val original = amounts.drop(1).firstOrNull { it > price + 0.001 }
                val rowTokens = RowTokens.nameTokens(pieces)
                    .filterNot { RE_PURE_NUMBER.matches(it) || IGNORE_TOKENS.contains(it) }
                val fullName = (pending + rowTokens).joinToString(" ")
                    .replace(RE_SPEC_PREFIX, " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                pending.clear()

                val itemName = cutPromo(fullName)
                if (itemName.length >= 2) {
                    val qty = detectQty(clean) ?: 1
                    val spec = RE_SPEC.find(itemName)?.value?.trim() ?: ""
                    val item = CartItem(
                        name = itemName,
                        spec = spec,
                        price = round2(price),
                        qty = qty.coerceIn(1, 99),
                        originalPrice = original?.let { round2(it) },
                    )
                    val block = currentBlock()
                    val last = block.items.lastOrNull()
                    if (last != null && last.name == item.name && last.price == item.price) {
                        block.items[block.items.lastIndex] = last.copy(qty = (last.qty + item.qty).coerceAtMost(99))
                    } else if (block.items.size < MAX_ITEMS) {
                        block.items.add(item)
                    }
                    lastQtySet = item.qty != 1
                }
                continue
            }

            // 数量步进器单独成行：补到上一件商品上
            val stepper = RE_QTY_STEPPER.find(clean)
            if (stepper != null) {
                val n = stepper.groupValues[1].toIntOrNull()
                val block = current
                if (n != null && block != null && block.items.isNotEmpty() && !lastQtySet) {
                    block.items[block.items.lastIndex] =
                        block.items.last().copy(qty = n.coerceIn(1, 99))
                    lastQtySet = true
                }
                continue
            }

            if (clean.matches(Regex("^\\d{1,3}$"))) continue
            if (RE_ONLY_QTY.matches(clean)) continue

            // 促销行不进候选名，否则「月售300+ 本店热销榜第1名」会被当下一个商品的标题
            if (!PROMO_START.containsMatchIn(clean)) {
                val cut = cutPromo(clean)
                if (cut.length >= 2) pending.add(cut)
            }
            if (pending.size > 4) pending.removeAt(0)
        }

        val filled = blocks.filter { it.items.isNotEmpty() }
        val chosen = filled.firstOrNull()
        val stores = filled.map { it.name.ifBlank { "未命名店铺" } }

        if (filled.size > 1) {
            warnings.add(
                "购物车里有 ${filled.size} 家店，这次只采了第一家「${stores.first()}」。要采别家就切到那家再点一次。"
            )
        }
        if (chosen == null) {
            warnings.add("没识别到商品。可换一张更清晰的截图，或直接手动录入。")
        }
        if (packaging == 0.0 && delivery == 0.0) {
            warnings.add("没识别到打包费/配送费，记得到编辑页补上，不然总价会偏低。")
        }
        val shopName = chosen?.name.orEmpty().ifBlank { looseShop }.ifBlank { shopFallback }
        if (shopName.isBlank()) {
            warnings.add("没识别到店铺名，请手动填一下，方便和另一家对齐。")
        }

        return ParsedCart(
            shopName = shopName,
            items = chosen?.items.orEmpty(),
            packagingFee = packaging,
            deliveryFee = delivery,
            tiers = tiers.distinctBy { it.threshold to it.off }.sortedBy { it.threshold },
            stores = stores,
            warnings = warnings,
        )
    }

    private fun detectQty(text: String): Int? {
        RE_QTY_STEPPER.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        RE_QTY_TOTAL.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        return null
    }

    /** 把「商品名 + 促销尾巴」切成纯商品名 */
    private fun cutPromo(name: String): String {
        val m = NAME_CUT.find(name) ?: return name.trim()
        if (m.range.first < 2) return name.trim()
        return name.substring(0, m.range.first).trim().trimEnd('+', '·', '-', '|', '/', ' ', '，', ',')
    }
}
