package com.lingchu.aichef.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@Serializable
data class DishSearchRequest(
    val query: String,
    val ingredients: List<IngredientInput>,
    val profile: UserProfile,
    @SerialName("taste_preferences") val tastePreferences: List<String> = emptyList()
)

@Serializable
data class DishIdea(val title: String, val main: String, val method: String, val reason: String)

@Serializable
data class DishGenerationRequest(val search: DishSearchRequest, val ideas: List<DishIdea>)

@Serializable
internal data class DishSearchRules(
    val common: String, val ideas: String, val generate: String, val ideasFormat: JsonObject,
    val aliases: Map<String, String>, val evidence: Map<String, List<String>>,
    val methods: List<String>, val excludePattern: String
)

internal val dishRules by lazy {
    val stream = checkNotNull(DishIdea::class.java.getResourceAsStream("/dish-search.json"))
    stream.bufferedReader().use { Json.decodeFromString<DishSearchRules>(it.readText()) }
}

// Search aliases are intentionally separate from inventory and food restrictions.
internal fun dishKey(raw: String): String {
    val text = SafetyFilter.titleKey(raw).replace(" ", "")
    return dishRules.aliases.entries.fold(SafetyFilter.rules.titleAliases[text] ?: text) { s, (from, to) ->
        s.replace(from, to)
    }
}

private object DishTerms {
    val excluded = Regex(dishRules.excludePattern)
    val styles = (dishRules.evidence.keys + dishRules.methods).sortedByDescending { it.length }
    val pinyin by lazy {
        val file = checkNotNull(DishIdea::class.java.getResourceAsStream("/dish-pinyin.tsv"))
        file.bufferedReader().useLines { lines -> lines.map { it.split('\t') }.toList() }
    }
    private val bySpelling by lazy { pinyin.groupBy { it[1] } }
    private val stylePrefixes by lazy {
        pinyin.filter { it[0] in styles }.sortedByDescending { it[1].length }
    }
    private fun decodePinyin(query: String): String {
        val exact = bySpelling[query].orEmpty().ifEmpty { pinyin.filter { it[2] == query } }
        exact.firstOrNull { it[0] in styles }?.let { return it[0] }
        exact.singleOrNull()?.let { return it[0] }
        // Combine a known method/flavor and a known food even when the dish is absent from the KB.
        for ((name, spelling) in stylePrefixes) {
            if (!query.startsWith(spelling)) continue
            val food = bySpelling[query.removePrefix(spelling)]?.singleOrNull() ?: continue
            return name + food[0]
        }
        return query
    }
    private val preface = Regex("^(?:我?想吃|想做|来一[道份]|帮我找|搜一下)")
    fun resolve(raw: String, profile: UserProfile): Pair<String, UserProfile> {
        val avoid = excluded.findAll(raw).flatMap { it.groupValues[1].split('、') }.filter { it.isNotBlank() }
        val query = SafetyFilter.titleKey(raw.replace(excluded, " ")).replace(preface, "").replace(" ", "")
        val resolved = if (query.isNotEmpty() && query.all { it in 'a'..'z' }) {
            decodePinyin(query)
        } else query
        return resolved to profile.copy(excludedFoods = (profile.excludedFoods + avoid).distinct())
    }
}

internal data class DishResults(
    val request: DishSearchRequest,
    val cards: List<Recipe> = emptyList(),
    val references: List<KbRecipe> = emptyList(),
    val conflict: Boolean = false
) {
    val exactCard get() = cards.any { dishKey(it.title) == dishKey(request.query) }
}

private class DishIntent(val query: String) {
    val key = dishKey(query)
    val style = DishTerms.styles.firstOrNull { key.startsWith(it) }.orEmpty()
    val focus = key.removePrefix(style)
    private val proof = dishRules.evidence[style]
    private val pinyinTerms = if (key.isNotEmpty() && key.all { it in 'a'..'z' }) {
        DishTerms.pinyin.filter { it[1].startsWith(key) || it[2].startsWith(key) }.map { dishKey(it[0]) }.toSet()
    } else emptySet()

    fun supports(evidence: String): Boolean {
        if (proof == null) return true
        if (proof.none { it in evidence }) return false
        return style !in listOf("麻辣", "酸辣") || dishRules.evidence.getValue("香辣").any { it in evidence }
    }

    fun accepts(idea: DishIdea): Boolean {
        val title = dishKey(idea.title)
        if (focus !in title && focus !in dishKey(idea.main) && pinyinTerms.none { it in title }) return false
        if (focus.isNotEmpty() && proof != null) return style in title || style in idea.method
        return style.isEmpty() || style in title || style in idea.method ||
            (proof != null && supports(idea.method)) || style in listOf("快手", "家常", "清淡", "下饭", "早餐", "主食", "素菜", "荤菜")
    }

    fun score(title: String, ingredients: String, tags: List<String>, evidence: String, summary: String, minutes: Int?): Int {
        if (key.isEmpty()) return 0
        if (title == key) return 100
        if (pinyinTerms.isNotEmpty()) return when {
            title in pinyinTerms -> 85
            pinyinTerms.any { it in title } -> 65
            pinyinTerms.any { it in ingredients || it in tags } -> 45
            else -> 0
        }
        if (focus !in title && focus !in ingredients && focus !in tags) return 0
        val focusScore = if (focus.isNotEmpty() && focus in title) 8 else 0
        if (style.isEmpty()) return when {
            key in title -> 82
            key in ingredients -> 65
            key in tags -> 50
            else -> 0
        }
        if (style == "快手") return if (minutes != null && minutes <= 15) 60 + focusScore else 0
        if (style == "家常") return 50 + focusScore
        if (!supports(evidence)) return 0
        // For 香辣排骨, a generic pork stew with a single chili is not specific enough.
        if (focus.isNotEmpty() && proof != null && style !in title && style !in summary) return 0
        return when {
            title.startsWith(key) -> 90
            style in title && style in tags -> 84 + focusScore
            // The edited card identifies the primary flavor. A seasoning alone is weaker evidence.
            style in summary && style in tags -> 83 + focusScore
            style in title -> 77 + focusScore
            style == "香辣" && ("酸辣" in title || "糖醋" in title) -> 45 + focusScore
            style == "香辣" && "干辣椒" in evidence && style in tags -> 70 + focusScore
            style in tags -> 63 + focusScore
            style == "香辣" && ("干辣椒" in evidence || "辣椒酱" in evidence) -> 52 + focusScore
            style.length == 1 && style in evidence -> 44 + focusScore
            else -> 0
        }
    }
}

internal class DishSearchIndex(kb: List<KbRecipe>, home: List<Recipe>) {
    private data class Entry(
        val kb: KbRecipe, val card: Recipe?, val title: String, val ingredients: String,
        val tags: List<String>, val evidence: String
    )
    // Index once, outside Compose. Prefer the actual cooking card over noisy KB labels.
    private val index = home.associateBy { it.id }.let { cards ->
        kb.map { r ->
            val card = cards[r.id]
            val foods = if (card == null) r.ingredients + r.staples else card.matchedIngredients + card.missingIngredients
            val steps = card?.steps?.joinToString(" ") { it.instruction } ?: r.stepsBrief
            Entry(r, card, dishKey(r.title), foods.joinToString(" ") { dishKey(SafetyFilter.bareName(it)) },
                r.flavors + r.methods + r.category, foods.joinToString(" ") + " " + steps)
        }
    }

    fun find(
        text: String, ingredients: List<IngredientInput>, profile: UserProfile,
        taste: TastePreferenceSummary? = null
    ): DishResults {
        val (query, scoped) = DishTerms.resolve(text, profile)
        val request = DishSearchRequest(query, ingredients, scoped, taste?.toPreferenceTokens().orEmpty())
        val blocked = SafetyFilter.matcher(scoped.allergens + scoped.excludedFoods)
        if (query.isBlank() || blocked(query)) return DishResults(request, conflict = query.isNotBlank())
        val intent = DishIntent(query)
        val keys = ingredients.mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
        val ranked = index.mapNotNull { entry ->
            val r = entry.kb
            val minutes = entry.card?.cookMinutes ?: r.cookMinutes
            val score = intent.score(entry.title, entry.ingredients, entry.tags, entry.evidence,
                entry.card?.summary ?: r.summary, minutes)
            if (score == 0) return@mapNotNull null
            score to entry
        }.sortedByDescending { it.first }
        val cards = mutableListOf<Pair<Int, Recipe>>()
        val refs = mutableListOf<KbRecipe>()
        for ((score, entry) in ranked) {
            val card = entry.card
            if (card != null) {
                if (!MealRules.allowed(card, scoped, MealComboMode.SINGLE)) continue
                val checked = MealRules.reconcile(card, keys)
                if (!SafetyFilter.isRecipeSafeForProfile(checked, scoped)) continue
                cards += score to checked.withTaste(taste)
            } else {
                val r = entry.kb
                if (MealRules.permits(r.cookMinutes ?: 1, r.equipmentUsed + r.stepsBrief, scoped, MealComboMode.SINGLE)
                    && safeReference(r, blocked)) refs += r
            }
        }
        val sorted = cards.sortedWith(compareByDescending<Pair<Int, Recipe>> { it.first }
            .thenByDescending { it.second.matchPercent }.thenByDescending { it.second.preferenceMatch.isNotBlank() }
            .thenBy { it.second.cookMinutes }).map { it.second }.distinctBy { dishKey(it.title) }
        val ready = sorted.mapTo(hashSetOf()) { dishKey(it.title) }
        return DishResults(request, sorted, refs.distinctBy { dishKey(it.title) }.filterNot { dishKey(it.title) in ready })
    }

    private fun Recipe.withTaste(taste: TastePreferenceSummary?) = if (taste == null) this else copy(
        preferenceMatch = TasteProfileAnalyzer.describePreferenceMatch(this, taste)
    )

    fun choose(result: DishResults, ideas: List<DishIdea>): List<DishIdea> {
        if (result.exactCard || result.conflict || result.request.query.isBlank()) return emptyList()
        val intent = DishIntent(result.request.query)
        val p = result.request.profile
        val blocked = SafetyFilter.matcher(p.allergens + p.excludedFoods)
        val seen = result.cards.mapTo(hashSetOf()) { dishKey(it.title) }
        val safe = ideas.take(5).filter {
            val fields = listOf(it.title, it.main, it.method, it.reason)
            fields.none { s -> s.isBlank() || blocked(s) } && it.title.length <= 40 && it.main.length <= 24 &&
                it.method.length <= 40 && it.reason.length <= 100 && intent.accepts(it) && seen.add(dishKey(it.title))
        }
        val exact = safe.firstOrNull { dishKey(it.title) == intent.key }
        if (exact != null) return listOf(exact)
        val distinct = safe.distinctBy { dishKey(it.main) }
        return (distinct + (safe - distinct.toSet())).take(3)
    }

    fun references(request: DishGenerationRequest): List<RagRecipeHit> {
        val search = request.search
        val p = search.profile
        val blocked = SafetyFilter.matcher(p.allergens + p.excludedFoods)
        val names = request.ideas.map { SafetyFilter.rules.titleAliases[it.title] ?: it.title }
        return index.mapNotNull { entry ->
            val r = entry.kb
            if (r.title !in names || !safeReference(r, blocked) ||
                !MealRules.permits(r.cookMinutes ?: 1, r.equipmentUsed + r.stepsBrief, p, MealComboMode.SINGLE)) return@mapNotNull null
            val core = r.ingredients.filterNot { it in r.optionalIngredients || SafetyFilter.isDefaultPantryStaple(it, r.title) }
            if (core.isEmpty()) null else RagRecipeHit(r, 0.0, emptyList(), core, emptyList())
        }
    }

    fun finish(
        engine: RecipeRagEngine, batch: DishGenerationRequest, rows: List<Recipe>, taste: TastePreferenceSummary?
    ): List<Recipe> {
        val request = batch.search
        val intent = DishIntent(request.query)
        val keys = request.ingredients.mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
        val refs = references(batch)
        return batch.ideas.mapNotNull { idea ->
            val raw = rows.take(3).singleOrNull { it.title == idea.title && it.id == idea.title } ?: return@mapNotNull null
            if (raw.summary.isBlank() || raw.steps.any { it.title.isBlank() || it.instruction.isBlank() || it.heat.isBlank() })
                return@mapNotNull null
            val listed = raw.matchedIngredients + raw.missingIngredients
            val main = dishKey(SafetyFilter.cleanIngredientKey(idea.main))
            if (main.isBlank() || listed.none { main in dishKey(SafetyFilter.cleanIngredientKey(it)) }) return@mapNotNull null
            if (!intent.supports((listed + raw.steps.map { it.instruction }).joinToString(" "))) return@mapNotNull null
            val normalized = RecipeNormalizer.normalizeRecipes(listOf(raw)).singleOrNull() ?: return@mapNotNull null
            val checked = MealRules.reconcile(normalized, keys).copy(
                id = "search_" + dishKey(raw.title), ragSource = engine.modelSource(normalized, refs), preferenceMatch = ""
            ).withTaste(taste)
            checked.takeIf { MealRules.allowed(it, request.profile, MealComboMode.SINGLE) &&
                SafetyFilter.isRecipeSafeForProfile(it, request.profile) && it.primaryTotal > 0 &&
                (intent.style != "快手" || it.cookMinutes <= 15) }
        }
    }
}
