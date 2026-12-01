package com.tongdian.bijia.core.auto

import com.tongdian.bijia.core.match.Matcher
import com.tongdian.bijia.core.model.CartItem
import com.tongdian.bijia.core.parse.ParsedCart
import com.tongdian.bijia.core.parse.ShopParser
import com.tongdian.bijia.core.parse.TextCleaner
import com.tongdian.bijia.core.parse.TextLine
import com.tongdian.bijia.core.model.Platform

/**
 * 「一键采集」的纯逻辑：把屏幕上的文字直接变成清单，并在对面页面里挑出同款。
 * 不碰 Android API，方便单测。
 */
object AutoPicker {

    fun readPage(rows: List<List<TextLine>>, platform: Platform): ParsedCart =
        ShopParser.parse(rows, platform)

    /**
     * 在一页商品里找和目标最像的那件。
     * 阈值和主流程一致（0.42），低于阈值宁可不给，也不乱配。
     */
    fun bestMatch(
        candidates: List<CartItem>,
        target: CartItem,
        threshold: Double = 0.42,
    ): Pair<CartItem, Double>? {
        var best: Pair<CartItem, Double>? = null
        for (c in candidates) {
            val s = Matcher.score(target, c).score
            if (s < threshold) continue
            if (best == null || s > best.second) best = c to s
        }
        return best
    }

    /** 去掉明显不是商品的条目：没价格的、名字太短的、促销位的 */
    fun usable(items: List<CartItem>): List<CartItem> = items.filter { item ->
        item.price > 0.0 &&
            item.name.trim().length >= 2 &&
            listOf("猜你喜欢", "为你推荐", "凑单", "加购", "换购").none { item.name.contains(it) }
    }

    data class Correspondence(
        /** 对上的（美团商品 → 闪购商品） */
        val pairs: List<Pair<CartItem, CartItem>>,
        /** 这一页没找到对应商品的美团条目 */
        val missing: List<CartItem>,
    )

    /**
     * 按美团清单去对面那页逐件找同款。
     *
     * 这是「点一下自动添加对应商品」的核心：只收对上的，对不上的宁可空着，
     * 也不把整页的促销文案和预估到手价塞进清单（那样总价会变成 ¥535 这种鬼数字）。
     */
    fun correspond(
        targets: List<CartItem>,
        candidates: List<CartItem>,
        threshold: Double = 0.42,
    ): Correspondence {
        if (targets.isEmpty() || candidates.isEmpty()) {
            return Correspondence(emptyList(), targets)
        }

        data class Cand(val ti: Int, val ci: Int, val score: Double)

        val scored = ArrayList<Cand>(targets.size * candidates.size)
        for (i in targets.indices) {
            for (j in candidates.indices) {
                val s = Matcher.score(targets[i], candidates[j]).score
                if (s >= threshold) scored.add(Cand(i, j, s))
            }
        }
        scored.sortByDescending { it.score }

        val usedTarget = BooleanArray(targets.size)
        val usedCandidate = BooleanArray(candidates.size)
        val pairs = ArrayList<Pair<CartItem, CartItem>>()

        for (c in scored) {
            if (usedTarget[c.ti] || usedCandidate[c.ci]) continue
            usedTarget[c.ti] = true
            usedCandidate[c.ci] = true
            pairs.add(targets[c.ti] to candidates[c.ci])
        }

        return Correspondence(
            pairs = pairs,
            missing = targets.filterIndexed { i, _ -> !usedTarget[i] },
        )
    }

    // ---------------- 面向 OCR 文本的匹配 ----------------

    data class PageHit(
        val target: CartItem,
        /** 页面上命中的那段文字，作为「对面这件商品叫什么」 */
        val pageText: String,
        val price: Double,
        val score: Double,
    )

    private val MONEY = Regex("(?:¥|￥)\\s*(\\d{1,4}(?:\\.\\d{1,2})?)|(\\d{1,4}(?:\\.\\d{1,2})?)\\s*元")

    /**
     * OCR 出来的页面是「左栏导航 + 右栏商品」交织、商品名还会折行，
     * 按行块解析必然错位。这里改成：拿美团商品名在**整页文本**上滑一个 1~3 行的窗口，
     * 找最像的一段，再取它后面几行里的价格（「预估到手」优先）。
     *
     * @param lines 已按 y 排序的整页文本
     */
    fun matchByText(
        lines: List<TextLine>,
        targets: List<CartItem>,
        threshold: Double = 0.45,
    ): Pair<List<PageHit>, List<CartItem>> {
        val usable = lines.filter { it.text.isNotBlank() }
        if (usable.isEmpty()) return emptyList<PageHit>() to targets

        val hits = ArrayList<PageHit>()
        val missing = ArrayList<CartItem>()

        for (target in targets) {
            var bestScore = 0.0
            var bestStart = -1
            var bestLen = 0

            for (i in usable.indices) {
                for (len in 1..3) {
                    if (i + len > usable.size) break
                    val window = usable.subList(i, i + len).joinToString(" ") { it.text }
                    if (window.length < 2) continue
                    val s = ocrScore(target.name, window)
                    if (s > bestScore) {
                        bestScore = s
                        bestStart = i
                        bestLen = len
                    }
                }
            }

            if (bestStart < 0 || bestScore < threshold) {
                missing.add(target)
                continue
            }

            // 窗口里最长的那一行通常就是商品名本体（另外几行是导航或促销）
            val windowLines = usable.subList(bestStart, bestStart + bestLen)
            val anchor = windowLines.maxByOrNull { it.text.trim().length } ?: continue
            val price = priceNear(usable, anchor)
            if (price == null) {
                missing.add(target)
                continue
            }

            hits.add(
                PageHit(
                    target = target,
                    pageText = anchor.text.trim(),
                    price = price,
                    score = bestScore,
                )
            )
        }

        return hits to missing
    }

    /**
     * 在商品名正下方、同一列里找价格。
     *
     * 不能只按「文本顺序往后数几行」——OCR 会把左边导航栏和右边商品列交织在一起，
     * 顺序完全不可靠；但坐标是可靠的：价格一定在商品名下面、且横向范围重叠。
     * 同一块区域里如果有「预估到手」，优先用它（那才是实际到手价）。
     */
    private fun priceNear(lines: List<TextLine>, anchor: TextLine): Double? {
        // 一张商品卡是「名 → 月售/榜单 → 折扣 → 标价 → 预估到手」，实测跨度约 10 倍行高，
        // 取 14 倍才够，又不会跨到下一件商品的价格（下一件的价格更靠下，且我们取第一个「预估到手」）
        val maxDrop = anchor.height * 14f
        val below = lines.filter { other ->
            other.top >= anchor.top - 8f &&
                other.top <= anchor.bottom + maxDrop &&
                horizontalOverlap(other, anchor) >= 0.3f
        }
        below.firstOrNull { it.text.contains("预估到手") }
            ?.let { amountIn(it.text)?.let { v -> return v } }

        for (l in below) {
            amountIn(l.text)?.let { if (it in 0.5..2000.0) return it }
        }
        return null
    }

    private fun horizontalOverlap(a: TextLine, b: TextLine): Float {
        val left = maxOf(a.left, b.left)
        val right = minOf(a.right, b.right)
        val inter = right - left
        if (inter <= 0f) return 0f
        val minWidth = minOf(a.width, b.width).coerceAtLeast(1f)
        return inter / minWidth
    }

    private fun amountIn(text: String): Double? {
        val m = MONEY.find(text) ?: return null
        val raw = m.groupValues[1].ifBlank { m.groupValues[2] }
        return raw.toDoubleOrNull()
    }

    /**
     * OCR 专用的相似度：用「单字集合」而不是二元组。
     * OCR 很容易把「肉」认成「内」、把名字截断，二元组一错就整体崩；
     * 单字集合对单字错误宽容得多（实测这一对从 0.33 提到 0.56）。
     */
    private fun ocrScore(a: String, b: String): Double {
        val na = TextCleaner.forMatch(a)
        val nb = TextCleaner.forMatch(b)
        val ca = na.filter { it.isLetterOrDigit() }.toSet()
        val cb = nb.filter { it.isLetterOrDigit() }.toSet()
        if (ca.isEmpty() || cb.isEmpty()) return 0.0

        val inter = ca.count { cb.contains(it) }
        val union = ca.size + cb.size - inter
        val jaccard = if (union == 0) 0.0 else inter.toDouble() / union

        var p = 0
        while (p < minOf(na.length, nb.length) && na[p] == nb[p]) p++
        val prefix = p.coerceAtMost(3) / 3.0
        val containment = if (na.contains(nb) || nb.contains(na)) 1.0 else 0.0

        return (0.70 * jaccard + 0.15 * prefix + 0.15 * containment).coerceIn(0.0, 1.0)
    }
}
