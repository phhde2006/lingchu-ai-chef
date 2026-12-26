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
        private val section = Regex(
            """^(?:【|\[)?(?:(?:准备|所需)?(?:食材|材料|用料|配料|原料)(?:表|清单|准备)?|主料|辅料|调味料?|调料|腌料|料汁|酱汁|(?:买菜|待买|采购)清单)(?:】|])?\s*:?\s*"""
        )
        private val stop = Regex(
            """^(?:(?:【|\[)?(?:做法步骤|具体做法|详细做法|制作步骤|烹饪步骤|料理步骤|操作步骤|详细步骤|制作过程|烹饪过程|做法|步骤|烹饪方法|烹饪贴士|小贴士|注意事项|温馨提示)(?:】|])?(?:\s*(?::|$|\d|[一二三四五六七八九十]))|(?:已备齐|已买|已购)(?:\s|:|\d|$))"""
        )
        private val separators = Regex("""[,;、\n\r|]+""")
        private val bullet = Regex("""^(?:[-*•·□☐○▪▫]|\[ ]|\(?\d{1,3}[.)、])\s*""")
        private val checked = Regex("""^(?:[-*]\s*)?(?:☑|✓|✔|✅|\[[xX]])""")
        private val source = Regex("""\(用于:.*$""")
        // 括号内若为纯用量（如「西红柿（2个）」「盐（适量）」）展开保留以便清单合并；若为切配说明（如「五花肉（切块）」「生姜 3片（拍扁）」）则剥离。
        private val parenAmount = Regex(
            """\(\s*((?:约\s*)?(?:\d+(?:\.\d+)?(?:\s*[-~至]\s*\d+(?:\.\d+)?)?|[半一二三四五六七八九十两]+)\s*(?:公斤|千克|克|kg|g|mg|毫克|ml|毫升|升|斤|两|个|只|块|包|罐|片|粒|颗|棵|根|段|条|勺|枚|把|瓣|碗|杯|袋|盒|头|节|朵|支|瓶|份|张|撮|串|盘|小勺|大勺|汤匙|茶匙)|适量|少许|若干|少量)\s*\)""",
            RegexOption.IGNORE_CASE
        )
        private val parenNote = Regex("""\([^()\n]{1,16}\)""")
        // 兼容下厨房/小红书/表格复制出的「西红柿：2个」「五花肉 - 300克」「土豆\t2个」，保留「1-2根」数字区间。
        private val amountDelimiter = Regex(
            """(?<=[\u3400-\u9fffA-Za-z)\]])\s*(?::+|—+|-{2,}|-(?=\s*(?:约\s*)?(?:\d|[半一二三四五六七八九十两]|适量|少许|若干|少量))|\t+)\s*"""
        )
        private val multiSpaces = Regex("""\s+""")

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
                    .replace(source, "")
                    .replace(parenAmount, " $1 ")
                    .replace(parenNote, "")
                    .replace(amountDelimiter, " ")
                    .replace(multiSpaces, " ")
                    .trim().trimEnd('。')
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
