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
    private val byKey by lazy {
        foods.associateBy { SafetyFilter.ingredientIdentity(it.name) }
    }
    private fun lookup(raw: String): PantryFood? {
        val simple = SafetyFilter.bareName(raw)
        return byName[simple] ?: byName[SafetyFilter.cleanIngredientKey(simple)] ?:
            byKey[SafetyFilter.cleanIngredientKey(simple)]
    }

    val groups by lazy { foods.map { it.group }.distinct() }
    val favorites by lazy {
        listOf("鸡蛋", "西红柿", "土豆", "鸡胸肉", "嫩豆腐", "青椒", "洋葱", "大蒜", "五花肉", "生菜")
            .map(byName::getValue)
    }

    // A shared photo is not evidence of identity. In particular, keep 生抽 and 老抽 separate.
    fun identity(name: String): String = SafetyFilter.ingredientIdentity(name)

    /** Only split explicit enumerations of known foods. A slash or 或 is not evidence of both. */
    private val listSeparator = Regex("[、，,；;\\n]+")
    fun cleanRecognized(items: List<RecognizedItem>): List<RecognizedItem> {
        val seen = linkedMapOf<String, RecognizedItem>()
        val rules = SafetyFilter.rules
        for (item in items) {
            val raw = item.name.trim()
            if (raw.isEmpty()) continue
            val parts = raw.split(listSeparator).map(String::trim).filter(String::isNotBlank)
            val split = parts.size > 1 && parts.all { SafetyFilter.bareName(it) in rules.scanNames }
            for (name in if (split) parts else listOf(raw)) {
                val key = identity(name)
                val bare = SafetyFilter.bareName(name)
                val review = item.needsReview || split || bare !in rules.scanNames ||
                    key in rules.uncertainFoods || bare in rules.uncertainFoods
                val previous = seen[key]
                val food = photoFor(name)
                val row = item.copy(name = name, category =
                    if (split || item.category.isBlank() || item.category == "其他") food?.group ?: "其他" else item.category.trim(),
                    needsReview = review)
                seen[key] = if (previous == null) row else previous.copy(needsReview = previous.needsReview || review)
            }
        }
        return seen.values.toList()
    }

    fun photoFor(raw: String): PantryFood? = lookup(raw)

    /** An exact alias may refer to a specific preparation. Keep it on the tile and in the basket. */
    fun choices(text: String, group: String? = null): List<PantryFood> {
        val results = search(text, group)
        val raw = text.trim()
        val match = lookup(raw) ?: return results
        if (results.firstOrNull() != match || raw == match.name) return results
        return listOf(match.copy(name = raw)) + results.drop(1)
    }

    // The first two keys in pantry.tsv are the main name's pinyin and initials.
    // Require a complete alias so "tu" does not suggest 鸡蛋 via 土鸡蛋.
    private fun PantryFood.pinyinRank(query: String): Int? {
        val (full, initials) = phonetics
        return when {
            query == full || query == initials -> 0
            query in phonetics -> 1
            full.startsWith(query) || initials.startsWith(query) -> 2
            else -> null
        }
    }

    /** A query may suggest a related name. Only an explicit tap adds that name to the basket. */
    fun search(text: String, group: String? = null): List<PantryFood> {
        val q = clean(text).replace(" ", "")
        val pool = if (group == null) foods else foods.filter { it.group == group }
        if (q.isBlank()) return pool
        val pinyin = q.all { it in 'a'..'z' }
        val exact = if (pinyin) null else lookup(q)
        return pool.mapNotNull { food ->
            val priority = when {
                pinyin -> food.pinyinRank(q) ?: return@mapNotNull null
                food == exact -> 0
                food.name.startsWith(q) -> 1
                food.aliases.any { it.startsWith(q) } -> 2
                q in food.name || food.aliases.any { q in it } -> 3
                else -> return@mapNotNull null
            }
            priority to food
        }.sortedBy { it.first }.map { it.second }
    }
}
