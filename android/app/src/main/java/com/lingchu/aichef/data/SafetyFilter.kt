package com.lingchu.aichef.data

import java.text.Normalizer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class AliasGroup(val terms: List<String>, val members: List<List<String>>)

@Serializable
internal data class FoodRules(
    val groups: List<AliasGroup>, val staples: Set<String>, val aliases: Map<String, String>,
    val seasonings: Set<String>, val dishSeasonings: Map<String, Set<String>>,
    val seasoningMains: Map<String, String>, val seasoningPrompt: String,
    val preparations: Map<String, String>,
    val equipment: Map<String, List<String>>,
    val stepFoods: List<String>,
    val proteinFoods: List<String>,
    val titleAliases: Map<String, String>,
    val namePrefix: String, val nameSuffix: String, val cutAnnotation: String,
    val stepReferences: Map<String, Set<String>>,
    val scanNames: Set<String>, val uncertainFoods: Set<String>, val scanPrompt: String,
    val customRecipePrompt: String,
    val cookingActions: Map<String, String>,
    val recipeStepPrompt: String,
    val recipeAmountPrompt: String
)

object SafetyFilter {
    // 由 Gradle 直接打包与 FastAPI 共用的资源。不能读取时禁止退化成空词表。
    internal val rules by lazy {
        val stream = checkNotNull(SafetyFilter::class.java.getResourceAsStream("/lingchu-rules.json"))
        stream.bufferedReader(Charsets.UTF_8).use { Json.decodeFromString<FoodRules>(it.readText()) }
    }
    private val benignIdioms = listOf("鱼香", "魚香")
    private val quantityPrefix by lazy { Regex(rules.namePrefix) }
    private val cutAnnotation by lazy { Regex(rules.cutAnnotation) }
    private val quantitySuffix by lazy { Regex(rules.nameSuffix) }
    private val separators = Regex("""[^\p{L}\p{N}]+""")
    private val cjkSpace = Regex("""(?<=[\u3400-\u9fff]) (?=[\u3400-\u9fff])""")

    // Quantities never turn a cut into a synonym. Keep the original display string intact.
    internal fun bareName(raw: String): String {
        val name = normalizeText(raw).replace(cjkSpace, "")
        if (name in rules.scanNames) return name
        var value = name.replace(quantityPrefix, "").trim()
        repeat(2) { value = value.replace(quantitySuffix, "").trim() }
        return value.ifBlank { name }
    }

    fun ingredientIdentity(raw: String): String {
        val name = bareName(raw)
        return rules.aliases[name] ?: name
    }

    // Keep recipe source fields intact. The role is decided after normalization, never by substring.
    internal fun isStapleKey(key: String, title: String): Boolean =
        (key in rules.staples || key in rules.seasonings || key in rules.dishSeasonings[title].orEmpty()) &&
            rules.seasoningMains[title] != key

    fun isDefaultPantryStaple(raw: String, title: String = "") = isStapleKey(cleanIngredientKey(raw), title.trim())

    internal fun cleanIngredientKey(raw: String): String {
        val name = bareName(raw).replace(cutAnnotation, "").trim()
        val prepared = rules.preparations[name] ?: name
        return rules.aliases[prepared] ?: prepared
    }

    fun titleKey(raw: String): String = normalizeText(raw).replace(separators, " ").trim()

    private fun normalizeText(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().lowercase()

    private val synonyms by lazy { rules.aliases.keys.groupBy(::ingredientIdentity) }

    private fun expandTerms(terms: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        fun include(name: String) {
            val key = ingredientIdentity(name)
            if (key.isEmpty()) return
            out += key
            out.addAll(synonyms[key].orEmpty())
        }
        for (raw in terms) {
            val t = ingredientIdentity(titleKey(raw))
            if (t.isEmpty()) continue
            include(t)
            for ((group, members) in rules.groups) {
                if (group.any { ingredientIdentity(titleKey(it)) == t }) {
                    group.forEach(::include)
                    members.forEach { it.forEach(::include) }
                } else {
                    // A category expands downwards. A member expands only its own synonyms.
                    for (part in members) {
                        if (part.any { ingredientIdentity(titleKey(it)) == t }) {
                            part.forEach(::include)
                            if (group.first() == "花生") group.forEach(::include)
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
            literals.any { literal ->
                when (literal) {
                    "葱" -> clean.replace("洋葱", "").replace("圆葱", "").contains("葱")
                    "鱼", "魚" -> clean.replace("鱼腥草", "").replace("魚腥草", "").contains(literal)
                    "贝" -> clean.replace("贝贝南瓜", "").contains(literal)
                    "牛肝", "羊肚" -> clean.replace(literal + "菌", "").contains(literal)
                    else -> clean.contains(literal)
                }
            } ||
                (pattern != null && (!latinOnly || clean.any { it in 'a'..'z' }) && pattern.containsMatchIn(clean))
        }
    }

    private fun conflicts(recipe: Recipe, blocked: (String) -> Boolean, checkAlternatives: Boolean): Boolean =
        blocked(recipe.title) || blocked(recipe.summary) || blocked(recipe.preferenceMatch) ||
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
        excludeTitles: List<String> = emptyList(),
        customReferences: List<RagRecipeHit>? = null
    ): List<Recipe> {
        val blocked = matcher(profile.allergens + profile.excludedFoods)
        val seen = excludeTitles.mapTo(mutableSetOf(), ::titleKey)
        val available = availableIngredients?.mapTo(hashSetOf()) { cleanIngredientKey(it.name) }
        val choices = RecipeNormalizer.normalizeRecipes(recipes).mapNotNull { recipe ->
            val title = titleKey(recipe.title)
            if (title.isEmpty() || title in seen || conflicts(recipe, blocked, false) ||
                !MealRules.allowed(recipe, profile, comboMode)) return@mapNotNull null
            val checked = MealRules.reconcile(recipe, available)
            if (available != null && checked.primaryCount == 0) return@mapNotNull null
            seen.add(title)
            checked.copy(substitutions = checked.substitutions.filterNot {
                blocked(it.substitute) || blocked(it.note) || checked.isSeasoning(it.missing)
            })
        }
        // Server results have already been ranked. Direct generation uses the same checks here.
        val ranked = if (customReferences == null) choices else
            choices.sortedByDescending { customRecipeRank(it, customReferences) }
        return MealRules.selectRoles(ranked, comboMode)
    }
}
