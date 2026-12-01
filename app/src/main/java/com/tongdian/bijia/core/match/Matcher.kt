package com.tongdian.bijia.core.match

import com.tongdian.bijia.core.model.CartItem
import kotlin.math.abs

data class ItemMatch(
    val meituan: CartItem?,
    val taobao: CartItem?,
    val score: Double,
    val specNote: String? = null,
) {
    val both: Boolean get() = meituan != null && taobao != null
    val label: String get() = meituan?.name ?: taobao?.name ?: ""
    val refQty: Int get() = maxOf(meituan?.qty ?: 1, taobao?.qty ?: 1)
}

object Matcher {

    data class Scored(val score: Double, val note: String?)

    /** 商品名 + 规格的综合相似度 0..1 */
    fun score(a: CartItem, b: CartItem): Scored {
        val name = Similarity.nameScore(
            "${a.name} ${a.spec}",
            "${b.name} ${b.spec}",
        )
        val ma = UnitNormalizer.measure(a.name, a.spec)
        val mb = UnitNormalizer.measure(b.name, b.spec)
        val compat = UnitNormalizer.compat(ma, mb)

        var s = 0.78 * name + 0.22 * compat
        var note: String? = null

        if (ma != null && mb != null && ma.baseUnit == mb.baseUnit && ma.baseUnit != BaseUnit.UNKNOWN) {
            val hi = maxOf(ma.totalAmount, mb.totalAmount)
            val lo = minOf(ma.totalAmount, mb.totalAmount).coerceAtLeast(0.0001)
            val ratio = hi / lo
            when {
                ratio > 1.6 -> {
                    s *= 0.55
                    note = "规格不同：${UnitNormalizer.describe(ma)} / ${UnitNormalizer.describe(mb)}"
                }
                ratio > 1.05 -> {
                    note = "规格略不同：${UnitNormalizer.describe(ma)} / ${UnitNormalizer.describe(mb)}"
                }
            }
        }

        return Scored(s.coerceIn(0.0, 1.0), note)
    }

    /**
     * 贪心一对一匹配：分数从高到低取，已被占用的跳过。
     * 未配对上的商品会作为单边条目返回，UI 里可以手动指定。
     */
    fun match(
        meituan: List<CartItem>,
        taobao: List<CartItem>,
        threshold: Double = 0.42,
    ): List<ItemMatch> {
        if (meituan.isEmpty() && taobao.isEmpty()) return emptyList()

        data class Cand(val i: Int, val j: Int, val score: Double, val note: String?)

        val cands = ArrayList<Cand>(meituan.size * taobao.size)
        for (i in meituan.indices) {
            for (j in taobao.indices) {
                val sc = score(meituan[i], taobao[j])
                cands.add(Cand(i, j, sc.score, sc.note))
            }
        }
        cands.sortWith(
            compareByDescending<Cand> { it.score }
                .thenBy { it.i }
                .thenBy { it.j }
        )

        val usedM = BooleanArray(meituan.size)
        val usedT = BooleanArray(taobao.size)
        val out = ArrayList<ItemMatch>()

        for (c in cands) {
            if (usedM[c.i] || usedT[c.j]) continue
            if (c.score < threshold) break
            usedM[c.i] = true
            usedT[c.j] = true
            out.add(ItemMatch(meituan[c.i], taobao[c.j], c.score, c.note))
        }
        for (i in meituan.indices) if (!usedM[i]) out.add(ItemMatch(meituan[i], null, 0.0))
        for (j in taobao.indices) if (!usedT[j]) out.add(ItemMatch(null, taobao[j], 0.0))
        return out
    }

    /**
     * 单件比较：优先比“每 100g / 每 100ml / 每件”，规格口径不同时退回单件价。
     */
    fun compareUnit(m: CartItem, t: CartItem): UnitCompare {
        val ma = UnitNormalizer.measure(m.name, m.spec)
        val mb = UnitNormalizer.measure(t.name, t.spec)
        val muRaw = ma?.unitPrice(m.price)
        val tuRaw = mb?.unitPrice(t.price)

        val sameBasis = ma != null && mb != null && ma.baseUnit == mb.baseUnit
        val useMeasured = sameBasis && muRaw != null && tuRaw != null

        val mu = if (useMeasured) muRaw!! else m.price
        val tu = if (useMeasured) tuRaw!! else t.price

        val cheaper = when {
            abs(mu - tu) < 0.005 -> null
            mu < tu -> com.tongdian.bijia.core.model.Platform.MEITUAN
            else -> com.tongdian.bijia.core.model.Platform.TAOBAO
        }
        val deltaPct = if (mu > 0.0001) (mu - tu) / mu * 100.0 else 0.0

        val note = when {
            !useMeasured && ma == null && mb == null -> "规格未识别，按单件价比较"
            !useMeasured && !sameBasis -> "规格单位不同（${UnitNormalizer.describe(ma)} / ${UnitNormalizer.describe(mb)}），按单件价比较"
            else -> null
        }

        return UnitCompare(
            meituanUnit = mu,
            taobaoUnit = tu,
            meituanBasis = if (useMeasured) ma!!.basisLabel else "每件",
            taobaoBasis = if (useMeasured) mb!!.basisLabel else "每件",
            cheaper = cheaper,
            deltaPct = deltaPct,
            note = note,
        )
    }

    data class UnitCompare(
        val meituanUnit: Double,
        val taobaoUnit: Double,
        val meituanBasis: String,
        val taobaoBasis: String,
        val cheaper: com.tongdian.bijia.core.model.Platform?,
        val deltaPct: Double,
        val note: String?,
    )
}
