package com.lingchu.aichef.data

import java.text.Normalizer

/** Local display metadata only. Photos and search guesses never change recipe or allergy inputs. */
data class PantryFood(
    val name: String,
    val group: String,
    val photo: String,
    val aliases: List<String>,
    val phonetics: List<String>
) {
    val asset: String get() = "file:///android_asset/pantry/$photo.webp"
}

object PantryCatalog {
    private fun clean(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFKC).lowercase()

    val foods: List<PantryFood> by lazy {
        val stream = checkNotNull(javaClass.getResourceAsStream("/pantry.tsv"))
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.filterNot { it.isBlank() || it.startsWith('#') }.map { line ->
                val columns = line.split('\t')
                val (name, group, id, aliases, pinyin) = columns
                PantryFood(name, group, id, aliases.split(' ').filter(String::isNotEmpty), pinyin.split(' '))
            }.toList()
        }
    }
    private val byName by lazy {
        buildMap {
            for (food in foods) {
                put(clean(food.name), food)
                food.aliases.forEach { put(clean(it), food) }
            }
        }
    }
    val groups by lazy { foods.map { it.group }.distinct() }
    val favorites by lazy {
        listOf("鸡蛋", "西红柿", "土豆", "鸡胸肉", "嫩豆腐", "青椒", "洋葱", "大蒜", "五花肉", "生菜")
            .map(byName::getValue)
    }

    // A shared photo is not evidence of identity. In particular, keep 生抽 and 老抽 separate.
    fun identity(name: String): String = SafetyFilter.ingredientIdentity(name)

    private val leading = Regex("""^(?:新鲜|洗净的?|切好的?|去皮的?|\d+(?:\.\d+)?\s*(?:公斤|千克|kg|克|g|斤|颗|个|只|根|块|片|把|盒|袋|棵|条))\s*""")
    private val trailing = Regex("""\s*(?:(?:约?\d+(?:\.\d+)?|[半一二三四五六七八九十两]+)\s*(?:公斤|千克|kg|克|g|斤|颗|个|只|根|块|片|把|盒|袋|棵|条|枚|勺|毫升|ml)|适量|少许|若干|[×x]\s*\d+)$""")
    private val description = Regex("""\s*\([^()]*\)$""")

    /** Exact lookups first. Never use a substring match, pinyin or a nearby search result here. */
    fun photoFor(raw: String): PantryFood? {
        val key = clean(raw)
        byName[key]?.let { return it }
        val simple = key.replace(description, "").replace(leading, "").replace(trailing, "")
            .replace(description, "").trim()
        return byName[simple]
    }

    /** An exact alias may refer to a specific preparation. Keep it on the tile and in the basket. */
    fun choices(text: String, group: String? = null): List<PantryFood> {
        val results = search(text, group)
        val raw = text.trim()
        val match = byName[clean(raw)] ?: return results
        if (results.firstOrNull() != match || raw == match.name) return results
        return listOf(match.copy(name = raw)) + results.drop(1)
    }

    /** A query may suggest a related name. Only an explicit tap adds that name to the basket. */
    fun search(text: String, group: String? = null): List<PantryFood> {
        val q = clean(text).replace(" ", "")
        val pool = if (group == null) foods else foods.filter { it.group == group }
        if (q.isBlank()) return pool
        return pool.mapNotNull { food ->
            val priority = when {
                food == byName[q] -> 0
                q in food.phonetics || q == food.photo -> 1
                food.name.startsWith(q) -> 2
                food.aliases.any { it.startsWith(q) } -> 3
                q in food.name || food.aliases.any { q in it } -> 4
                food.phonetics.any { it.startsWith(q) } || food.photo.startsWith(q) -> 5
                else -> return@mapNotNull null
            }
            priority to food
        }.sortedBy { it.first }.map { it.second }
    }
}
