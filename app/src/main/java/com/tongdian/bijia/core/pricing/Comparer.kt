package com.tongdian.bijia.core.pricing

import com.tongdian.bijia.core.match.ItemMatch
import com.tongdian.bijia.core.match.Matcher
import com.tongdian.bijia.core.model.Basket
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.model.ComparisonResult
import com.tongdian.bijia.core.model.ItemVerdict
import com.tongdian.bijia.core.model.Platform
import com.tongdian.bijia.core.model.PriceBreakdown
import com.tongdian.bijia.core.model.SplitPlan
import com.tongdian.bijia.core.model.round2
import kotlin.math.abs

object Comparer {

    fun compare(
        meituan: Basket,
        taobao: Basket,
        now: Long = System.currentTimeMillis(),
    ): ComparisonResult {
        val matches = Matcher.match(meituan.items, taobao.items)
        val verdicts = matches.filter { it.both }.map { toVerdict(it) }
        val unmatchedM = matches.filter { it.meituan != null && it.taobao == null }
            .mapNotNull { it.meituan?.name }
        val unmatchedT = matches.filter { it.taobao != null && it.meituan == null }
            .mapNotNull { it.taobao?.name }

        // 关键：两边都按「同一份购物清单」算钱。
        // 美团购物车写的是 2 瓶，闪购商品卡只写单价 —— 不统一数量就会拿 2 瓶比 1 瓶。
        val mNorm = normalizedBasket(meituan, matches, Platform.MEITUAN)
        val tNorm = normalizedBasket(taobao, matches, Platform.TAOBAO)

        val mBreak = Pricing.forBasket(mNorm)
        val tBreak = Pricing.forBasket(tNorm)

        val anyEmpty = meituan.items.isEmpty() || taobao.items.isEmpty()
        val winner = when {
            anyEmpty -> null
            mBreak.total < tBreak.total - 0.005 -> Platform.MEITUAN
            tBreak.total < mBreak.total - 0.005 -> Platform.TAOBAO
            else -> null
        }
        val gap = round2(abs(mBreak.total - tBreak.total))
        val split = if (anyEmpty) null else bestSplit(meituan, taobao, matches, mBreak, tBreak)

        val note = buildString {
            if (anyEmpty) {
                append("有一边还没录入商品，这次不算结论，只能看单边小计。")
            }
            val miss = unmatchedM.size + unmatchedT.size
            if (miss > 0) {
                if (isNotEmpty()) append(" ")
                append("有 $miss 件没配上对，拆单建议里已把它们算在原平台。")
            }
            if (matches.any { it.both && it.specNote != null }) {
                if (isNotEmpty()) append(" ")
                append("部分商品规格口径不同，已按单价比较，下单前请核对。")
            }
        }

        return ComparisonResult(
            meituanShop = meituan.shop.name.ifBlank { Platform.MEITUAN.cn },
            taobaoShop = taobao.shop.name.ifBlank { Platform.TAOBAO.cn },
            meituan = mBreak,
            taobao = tBreak,
            verdicts = verdicts,
            unmatchedMeituan = unmatchedM,
            unmatchedTaobao = unmatchedT,
            winner = winner,
            gap = gap,
            split = split,
            createdAt = now,
            note = note,
        )
    }

    /** 把两边都换算成「同一份清单」：配对上的商品统一用两边较大的数量 */
    private fun normalizedBasket(basket: Basket, matches: List<ItemMatch>, side: Platform): Basket {
        val items = ArrayList<CartItem>(matches.size)
        for (mt in matches) {
            val src = if (side == Platform.MEITUAN) mt.meituan else mt.taobao
            if (src == null) continue
            items.add(if (mt.both) src.copy(qty = mt.refQty) else src)
        }
        return basket.copy(items = items)
    }

    private fun toVerdict(mt: ItemMatch): ItemVerdict {
        val m = mt.meituan!!
        val t = mt.taobao!!
        val q = mt.refQty
        val uc = Matcher.compareUnit(m, t)
        val label = if (m.name.length >= t.name.length) m.name else t.name
        return ItemVerdict(
            label = label,
            meituanUnit = round2(uc.meituanUnit),
            taobaoUnit = round2(uc.taobaoUnit),
            meituanBasis = uc.meituanBasis,
            taobaoBasis = uc.taobaoBasis,
            meituanLine = round2(m.price * q),
            taobaoLine = round2(t.price * q),
            cheaper = uc.cheaper,
            deltaPct = round2(uc.deltaPct),
            note = uc.note ?: mt.specNote,
        )
    }

    private fun cheaperSide(mt: ItemMatch): Platform? {
        val m = mt.meituan ?: return Platform.TAOBAO
        val t = mt.taobao ?: return Platform.MEITUAN
        return Matcher.compareUnit(m, t).cheaper
    }

    private fun basketsFor(
        matches: List<ItemMatch>,
        assign: BooleanArray,
    ): Pair<List<CartItem>, List<CartItem>> {
        val mItems = ArrayList<CartItem>()
        val tItems = ArrayList<CartItem>()
        matches.forEachIndexed { idx, mt ->
            if (mt.both) {
                val q = mt.refQty
                if (assign[idx]) tItems.add(mt.taobao!!.copy(qty = q))
                else mItems.add(mt.meituan!!.copy(qty = q))
            } else {
                mt.meituan?.let { mItems.add(it) }
                mt.taobao?.let { tItems.add(it) }
            }
        }
        return mItems to tItems
    }

    /**
     * 拆单建议：从「每件都去更便宜那家」出发，做单件翻转的爬山搜索（最多 8 轮），
     * 每步都重算两单的打包费、配送费、满减，挑总花费最低的方案。
     *
     * 每个平台一次下单只付一次打包/配送费，所以拆成两单通常要多付一份；
     * 只有省下的差价能盖住这笔费用时，拆单才划算 —— 这个判断是算出来的，不是猜的。
     */
    private fun bestSplit(
        mb: Basket,
        tb: Basket,
        matches: List<ItemMatch>,
        mBreak: PriceBreakdown,
        tBreak: PriceBreakdown,
    ): SplitPlan? {
        val assignable = matches.indices.filter { matches[it].both }
        if (assignable.isEmpty()) return null

        val assign = BooleanArray(matches.size) { false }
        for (i in assignable) assign[i] = cheaperSide(matches[i]) == Platform.TAOBAO

        fun cost(): Triple<Double, PriceBreakdown, PriceBreakdown> {
            val (mItems, tItems) = basketsFor(matches, assign)
            val mSub = mItems.sumOf { it.lineTotal }
            val tSub = tItems.sumOf { it.lineTotal }
            val mCoupon = when {
                mItems.isEmpty() -> 0.0
                tItems.isEmpty() -> mb.couponOff
                mSub >= tSub -> mb.couponOff
                else -> 0.0
            }
            val tCoupon = when {
                tItems.isEmpty() -> 0.0
                mItems.isEmpty() -> tb.couponOff
                tSub > mSub -> tb.couponOff
                else -> 0.0
            }
            val mB = Pricing.forBasket(mb, mItems, mCoupon)
            val tB = Pricing.forBasket(tb, tItems, tCoupon)
            return Triple(round2(mB.total + tB.total), mB, tB)
        }

        var current = cost()
        var improved = true
        var rounds = 0
        while (improved && rounds < 8) {
            improved = false
            rounds++
            for (i in assignable) {
                assign[i] = !assign[i]
                val cand = cost()
                if (cand.first < current.first - 0.005) {
                    current = cand
                    improved = true
                } else {
                    assign[i] = !assign[i]
                }
            }
        }

        val (mItems, tItems) = basketsFor(matches, assign)
        val bestSingle = minOf(mBreak.total, tBreak.total)
        val saves = round2(bestSingle - current.first)

        return SplitPlan(
            meituanItems = mItems.map { it.name },
            taobaoItems = tItems.map { it.name },
            meituan = current.second,
            taobao = current.third,
            total = current.first,
            savesVsBestSingle = if (saves > 0.004) saves else 0.0,
            note = when {
                mItems.isEmpty() || tItems.isEmpty() -> "拆单没有收益，全部在一家更划算。"
                saves > 0.004 -> "拆成两单（各付一次配送/打包费）更省。"
                else -> "拆成两单后并没有更便宜，别为了拆单多付配送费。"
            },
        )
    }
}
