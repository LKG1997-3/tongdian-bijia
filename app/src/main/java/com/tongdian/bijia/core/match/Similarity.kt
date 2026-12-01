package com.tongdian.bijia.core.match

import com.tongdian.bijia.core.parse.TextCleaner

object Similarity {

    fun bigrams(s: String): Set<String> {
        if (s.length < 2) return if (s.isEmpty()) emptySet() else setOf(s)
        val out = HashSet<String>(s.length)
        for (i in 0 until s.length - 1) out.add(s.substring(i, i + 2))
        return out
    }

    fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var inter = 0
        for (x in a) if (b.contains(x)) inter++
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union
    }

    private fun commonPrefix(a: String, b: String): Int {
        val n = minOf(a.length, b.length)
        var i = 0
        while (i < n && a[i] == b[i]) i++
        return i
    }

    /** 商品名相似度 0..1，中文以字符二元组为主 */
    fun nameScore(aRaw: String, bRaw: String): Double {
        val a = TextCleaner.forMatch(aRaw)
        val b = TextCleaner.forMatch(bRaw)
        if (a.isEmpty() || b.isEmpty()) return 0.0

        val ba = bigrams(a)
        val bb = bigrams(b)
        val jac = jaccard(ba, bb)

        val toksA = a.split(' ').filter { it.isNotBlank() }.toSet()
        val toksB = b.split(' ').filter { it.isNotBlank() }.toSet()
        val tokJac = jaccard(toksA, toksB)

        val containment = if (a.contains(b) || b.contains(a)) 1.0 else 0.0
        val prefix = (commonPrefix(a, b).coerceAtMost(3)) / 3.0

        return (0.45 * jac + 0.20 * tokJac + 0.20 * containment + 0.15 * prefix).coerceIn(0.0, 1.0)
    }
}
