package com.lingchu.aichef.data

import java.text.Normalizer

/** An expression describes one timer only when all units belong to the same action. */
sealed interface StepDuration {
    data class Exact(val seconds: Int) : StepDuration
    data object Absent : StepDuration
    data object Manual : StepDuration

    companion object {
        private val unit = Regex("""(?<![\d.])(\d+)\s*(小时|钟头|分钟|分(?!之|量|熟|成|开)|秒钟|秒)""")
        private val ambiguous = Regex(
            """\d\s*(?:小时|分钟?|秒钟?)?\s*[-~～−—–至到或、/]\s*\d+\s*(?:小时|分钟?|秒)|""" +
                """[一二三四五六七八九十两半]+(?:个)?(?:小时|分钟|秒)|\d+[.]\d+\s*(?:小时|分|秒)|""" +
                """(?:小时|分钟?|秒钟?)半|每面|各(?:煮|煎|炒|烤|蒸)?\s*\d+\s*(?:小时|分|秒)|""" +
                // “8分钟至热透”是一个时长，“8分钟至约10分钟”才是区间。
                """\d+\s*(?:小时|钟头|分钟?|秒钟?)\s*(?:[~～-]|[到至](?=\s*(?:约?\s*\d|$)))|\d+:\d+"""
        )

        fun read(step: RecipeStep): StepDuration {
            val body = parse(step.instruction)
            val title = parse(step.title)
            return when {
                title == Absent -> body
                body == Absent || body == title -> title
                else -> Manual
            }
        }

        private fun parse(raw: String): StepDuration {
            val text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            if (ambiguous.containsMatchIn(text)) return Manual
            var end = -1
            var previous = Int.MAX_VALUE
            var total = 0L
            for (part in unit.findAll(text)) {
                val multiplier = when (part.groupValues[2]) {
                    "小时", "钟头" -> 3600
                    "分", "分钟" -> 60
                    else -> 1
                }
                if (end >= 0 && (text.substring(end, part.range.first).isNotBlank() || multiplier >= previous)) return Manual
                val value = part.groupValues[1].toLongOrNull() ?: return Manual
                if (value > 14400 || (end >= 0 && value >= 60)) return Manual
                total += value * multiplier
                previous = multiplier
                end = part.range.last + 1
            }
            if (end < 0) return Absent
            return if (total in 1L..14400L) Exact(total.toInt()) else Manual
        }
    }
}
