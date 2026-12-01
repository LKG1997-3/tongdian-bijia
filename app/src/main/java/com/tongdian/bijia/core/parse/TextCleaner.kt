package com.tongdian.bijia.core.parse

object TextCleaner {

    private val ZERO_WIDTH = Regex("[\u200B-\u200F\u202A-\u202E\uFEFF]")

    // 注意：不要剥离开头的 "-"，数量步进器 "- 2 +" 要靠它识别
    private val BULLET_PREFIX = Regex("^[\\s·•▪◦●○*>]+")

    /** 全角 ASCII 转半角（数字、字母、常见标点） */
    fun toHalfWidth(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            when {
                c.code == 0x3000 -> sb.append(' ')
                c.code in 0xFF01..0xFF5E -> sb.append((c.code - 0xFEE0).toChar())
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun isGraphicNoise(cp: Int): Boolean {
        // emoji / 装饰符号 / 私有区
        return cp in 0x1F000..0x1FAFF ||
            cp in 0x2600..0x27BF ||
            cp in 0x2B00..0x2BFF ||
            cp in 0xFE00..0xFE0F ||
            cp == 0x200D ||
            cp == 0x20E3 ||
            cp in 0xE000..0xF8FF
    }

    fun clean(raw: String): String {
        var s = toHalfWidth(raw)
        s = ZERO_WIDTH.replace(s, "")
        s = buildString(s.length) {
            var i = 0
            while (i < s.length) {
                val cp = s.codePointAt(i)
                val n = Character.charCount(cp)
                if (!isGraphicNoise(cp)) append(String(Character.toChars(cp)))
                i += n
            }
        }
        s = s.replace('\u00A0', ' ')
        s = BULLET_PREFIX.replace(s, "")
        s = s.replace(Regex("[ \\t\\u3000]+"), " ")
        return s.trim()
    }

    /** 去掉促销噪音词，让匹配更稳 */
    private val PROMO = Regex(
        "(限时|特价|促销|热销|爆款|招牌|新品|推荐|包邮|自营|官方|正品|大牌|秒杀|直降|券后|到手价|第2件半价|买一送一|整箱|整件|箱装|组合装)"
    )

    fun forMatch(raw: String): String {
        var s = clean(raw).lowercase()
        s = PROMO.replace(s, " ")
        // 乘号写法统一，避免 "250ml×24" 和 "250ml*24" 被当成两个词
        s = s.replace('×', '*').replace('x', '*')
        s = s.replace(Regex("[()\\[\\]{}【】<>《》\"'`,，。;；:!?！？、|/\\\\]+"), " ")
        s = s.replace(Regex("\\s+"), " ")
        return s.trim()
    }
}
