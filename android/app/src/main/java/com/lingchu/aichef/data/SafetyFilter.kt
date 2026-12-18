package com.lingchu.aichef.data

import java.text.Normalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable
private data class AliasGroup(val terms: List<String>, val members: List<List<String>>)

@Serializable
private data class FoodRules(
    val groups: List<AliasGroup>, val staples: Set<String>, val aliases: Map<String, String>
)

object SafetyFilter {
    // 由 Gradle 直接打包与 FastAPI 共用的资源。不能读取时禁止退化成空词表。
    private val rules by lazy {
        val stream = checkNotNull(SafetyFilter::class.java.getResourceAsStream("/lingchu-rules.json"))
        stream.bufferedReader(Charsets.UTF_8).use { Json.decodeFromString<FoodRules>(it.readText()) }
    }
    private val benignIdioms = listOf("鱼香", "魚香")
    private val quantityPrefix = Regex("""^\d+(?:\.\d+)?\s*(?:克|千克|kg|g|ml|毫升|个|斤|根|片|颗|只|块|把|勺|瓣)\s*""")
    private val quantitySuffix = Regex("""\s*(?:[(:，,]|\d|[半一二三四五六七八九十两]+(?:颗|棵|个|粒|把|根|片|斤|克|勺|只|块|瓣|条|碗|杯|袋)|适量|少许|若干).*""")
    private val separators = Regex("""[^\p{L}\p{N}]+""")
    private val cjkSpace = Regex("""(?<=[\u3400-\u9fff]) (?=[\u3400-\u9fff])""")

    fun isDefaultPantryStaple(raw: String) = cleanIngredientKey(raw) in rules.staples

    internal fun cleanIngredientKey(raw: String): String {
        val key = normalizeText(raw).replace(quantityPrefix, "").replace(quantitySuffix, "").trim()
        return rules.aliases[key] ?: key
    }

    fun titleKey(raw: String): String = normalizeText(raw).replace(separators, " ").trim()

    private fun normalizeText(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().lowercase()

    private fun expandTerms(terms: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        for (raw in terms) {
            val t = titleKey(raw)
            if (t.isEmpty()) continue
            out += t
            for ((group, subGroups) in rules.groups) {
                val normGroup = group.map(::titleKey)
                if (t in normGroup) {
                    out.addAll(normGroup)
                    subGroups.forEach { sg -> out.addAll(sg.map(::titleKey)) }
                } else {
                    for (sg in subGroups) {
                        val normSg = sg.map(::titleKey)
                        if (t in normSg) {
                            out.addAll(normSg)
                            if (group.first() == "花生") {
                                out.addAll(normGroup)
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    /** 只编译一次非中文词的单词边界，中文直接查找，避免在每个汉字位置尝试整张别名表。 */
    fun matcher(terms: List<String>): (String) -> Boolean {
        val expanded = expandTerms(terms)
        if (expanded.isEmpty()) return { false }
        val stripIdioms = terms.none { raw -> benignIdioms.any { normalizeText(raw).contains(it) } }
        val (cjk, others) = expanded.partition { term -> term.any { it.code in 0x3400..0x9fff } }
        val literals = cjk.map { it.replace(" ", "") }
        val pattern = if (others.isEmpty()) null else {
            val words = others.joinToString("|") { term ->
                term.split(' ').joinToString("\\s+") { Regex.escape(it) }
            }
            Regex("(?<![a-z0-9])(?:$words)(?![a-z0-9])")
        }
        val latinOnly = others.all { word -> word.any { it in 'a'..'z' } }
        return { text ->
            var clean = normalizeText(text)
            if (stripIdioms) benignIdioms.forEach { clean = clean.replace(it, "") }
            clean = clean.replace(separators, " ").replace(cjkSpace, "")
            literals.any { clean.contains(it) } ||
                (pattern != null && (!latinOnly || clean.any { it in 'a'..'z' }) && pattern.containsMatchIn(clean))
        }
    }

    private fun conflicts(recipe: Recipe, blocked: (String) -> Boolean, checkAlternatives: Boolean): Boolean =
        blocked(recipe.title) || blocked(recipe.summary) ||
            recipe.matchedIngredients.any(blocked) || recipe.missingIngredients.any(blocked) ||
            recipe.substitutions.any { blocked(it.missing) ||
                (checkAlternatives && (blocked(it.substitute) || blocked(it.note))) } ||
            recipe.steps.any { blocked(it.title) || blocked(it.instruction) || blocked(it.tip) || blocked(it.heat) }

    fun isRecipeSafeForProfile(recipe: Recipe, profile: UserProfile): Boolean =
        !conflicts(recipe, matcher(profile.allergens + profile.excludedFoods), true)

    fun conflictingTerms(recipe: Recipe, profile: UserProfile): List<String> =
        (profile.allergens + profile.excludedFoods).distinctBy(::normalizeText)
            .filter { conflicts(recipe, matcher(listOf(it)), true) }

    fun filterAndScore(
        recipes: List<Recipe>,
        profile: UserProfile,
        availableIngredients: List<IngredientInput>? = null,
        comboMode: MealComboMode = MealComboMode.SINGLE,
        excludeTitles: List<String> = emptyList()
    ): List<Recipe> {
        val blocked = matcher(profile.allergens + profile.excludedFoods)
        val seen = excludeTitles.mapTo(mutableSetOf(), ::titleKey)
        val available = availableIngredients?.mapTo(hashSetOf()) { cleanIngredientKey(it.name) }
        return RecipeNormalizer.normalizeRecipes(recipes).mapNotNull { recipe ->
            val title = titleKey(recipe.title)
            if (title.isEmpty() || title in seen || conflicts(recipe, blocked, false)) return@mapNotNull null
            val have = linkedMapOf<String, String>()
            val need = linkedMapOf<String, String>()
            fun classify(items: List<String>, claimed: Boolean) {
                for (raw in items) {
                    val key = cleanIngredientKey(raw)
                    if (key.isEmpty() || key in have || key in need) continue
                    val present = key in rules.staples || (available?.contains(key) ?: claimed)
                    (if (present) have else need)[key] = raw.trim()
                }
            }
            classify(recipe.matchedIngredients, true)
            classify(recipe.missingIngredients, false)
            if (comboMode == MealComboMode.UNLOCK_NEW &&
                (need.size !in 1..2 || have.keys.none { it !in rules.staples })) return@mapNotNull null
            seen.add(title)
            val total = have.size + need.size
            recipe.copy(
                matchedIngredients = have.values.toList(),
                missingIngredients = need.values.toList(),
                substitutions = recipe.substitutions.filterNot {
                    blocked(it.substitute) || blocked(it.note) || isDefaultPantryStaple(it.missing)
                },
                matchPercent = if (total == 0) 0 else (100.0 * have.size / total).roundToInt()
            )
        }.sortedByDescending { it.matchPercent }.take(3)
    }
}
