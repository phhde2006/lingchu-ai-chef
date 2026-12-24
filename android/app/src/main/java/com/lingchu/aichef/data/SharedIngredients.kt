package com.lingchu.aichef.data

import java.text.Normalizer
import java.util.UUID

/** 只保留识别出的配料，原始分享文字不写入历史、日志或网络请求。 */
internal data class SharedIngredients(val rows: List<Row>, val truncated: Boolean) {
    data class Row(val name: String, val text: String)

    fun addToBasket(existing: List<PersistedIngredient>): List<PersistedIngredient> {
        val seen = existing.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) }
        return existing + rows.mapNotNull { row ->
            if (!seen.add(PantryCatalog.identity(row.name))) null
            else PersistedIngredient(UUID.randomUUID().toString(), row.name, category = "分享")
        }
    }

    /** 重复分享同一份清单不翻倍。已买项允许重新列为待买，清单装不下时整次不写入。 */
    fun addToShopping(existing: List<ShoppingItem>, maxItems: Int = 100): List<ShoppingItem>? {
        val stored = existing.associateBy { identity(it.name) }
        val incoming = rows.filter { stored[identity(it.text)]?.checked != false }
        val added = incoming.count { identity(it.text) !in stored }
        if (added > 0 && existing.size + added > maxItems) return null
        return ShoppingListMutations.mergeItems(existing, incoming.asReversed().map { it.text },
            maxItems = maxItems).first
    }

    companion object {
        const val MAX_TEXT = 4096
        private const val MAX_ITEMS = 100
        private val section = Regex("""^(?:【|\[)?(?:配料表?|用料|食材|材料|主料|辅料|调味料?|调料|买菜清单)(?:】|])?\s*:?\s*""")
        private val stop = Regex("""^(?:【|\[)?(?:做法|制作步骤|步骤|烹饪方法|小贴士|已备齐|已买)""")
        private val separators = Regex("""[,;、\n\r|]+""")
        private val bullet = Regex("""^(?:[-*•·□☐]|\[ ]|\(?\d{1,3}[.)、])\s*""")
        private val checked = Regex("""^(?:[-*]\s*)?(?:☑|✓|✔|✅|\[[xX]])""")
        private val source = Regex("""\(用于:.*$""")

        private fun identity(text: String) = ShoppingAmount.parse(text).let { it.key to it.unit }

        fun parse(input: String): SharedIngredients {
            val result = linkedMapOf<Pair<String, String>, Row>()
            val plain = Normalizer.normalize(input.take(MAX_TEXT), Normalizer.Form.NFKC)
            var truncated = input.length > MAX_TEXT
            for (raw in plain.split(separators)) {
                val part = raw.trim()
                if (stop.containsMatchIn(part)) break
                if (part.isEmpty() || checked.containsMatchIn(part) || "://" in part) continue
                val text = part.replace(section, "").replace(bullet, "").replace(bullet, "")
                    .replace(source, "").trim().trimEnd('。')
                if (text.length !in 1..40) continue
                val name = SafetyFilter.bareName(text)
                if (name !in SafetyFilter.rules.scanNames && PantryCatalog.photoFor(name) == null &&
                    !SafetyFilter.isDefaultPantryStaple(name)) continue
                // 「2瓣大蒜」和「大蒜 2瓣」沿用清单里同一套单位及去重规则。
                val prefix = text.removeSuffix(name).trim()
                val reversed = "$name $prefix"
                val display = if (prefix.isNotEmpty() && text.endsWith(name) &&
                    ShoppingAmount.parse(reversed).value != null) reversed else text
                val key = identity(display)
                if (key in result) continue
                if (result.size == MAX_ITEMS) {
                    truncated = true
                    break
                }
                result[key] = Row(name, display)
            }
            return SharedIngredients(result.values.toList(), truncated)
        }
    }
}
