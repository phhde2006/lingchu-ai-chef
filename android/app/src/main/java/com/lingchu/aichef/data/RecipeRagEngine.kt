package com.lingchu.aichef.data

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class KbRecipe(
    val id: String,
    val title: String,
    val category: String = "家常菜",
    val difficulty: String = "简单",
    val ingredients: List<String> = emptyList(),
    val staples: List<String> = emptyList(),
    val flavors: List<String> = emptyList(),
    val methods: List<String> = emptyList(),
    val summary: String = "",
    val quantities: String = "",
    @SerialName("steps_brief") val stepsBrief: String = "",
    @SerialName("optional_ingredients") val optionalIngredients: List<String> = emptyList(),
    @SerialName("source_path") val sourcePath: String = "",
    @SerialName("source_type") val sourceType: String = "original",
    @SerialName("source_name") val sourceName: String = "HowToCook",
    @SerialName("source_url") val sourceUrl: String = "",
    @SerialName("cook_minutes") val cookMinutes: Int? = null,
    @SerialName("equipment_used") val equipmentUsed: List<String> = emptyList()
)

@Serializable
data class RecipeKnowledgeBasePayload(
    val source: String = "Anduin2017/HowToCook",
    val license: String = "Unlicense",
    val count: Int = 0,
    val recipes: List<KbRecipe> = emptyList()
)

internal fun safeReference(kb: KbRecipe, blocked: (String) -> Boolean): Boolean =
    !blocked(kb.title) && !blocked(kb.summary) && !blocked(kb.category) &&
        !kb.flavors.any(blocked) && !kb.methods.any(blocked) &&
        !kb.ingredients.any(blocked) && !kb.staples.any(blocked) && !kb.optionalIngredients.any(blocked) &&
        !blocked(kb.quantities) && !blocked(kb.stepsBrief)

data class RagRecipeHit(
    val recipe: KbRecipe,
    val score: Double,
    val matchedIngredients: List<String>,
    val missingCoreIngredients: List<String>,
    val matchedTasteTags: List<String>
)

private val cookingActions by lazy {
    SafetyFilter.rules.cookingActions.map { (title, action) -> Regex(title) to Regex(action) }
}

// Stable tiers keep the model's common-dish order. A missing pantry item still belongs to the recipe.
internal fun customRecipeRank(recipe: Recipe, hits: List<RagRecipeHit>): Int {
    val title = SafetyFilter.rules.titleAliases[recipe.title.trim()] ?: recipe.title.trim()
    val instructions = recipe.steps.joinToString(" ") { it.instruction }
    if (cookingActions.any { (name, action) ->
            name.containsMatchIn(title) && !action.containsMatchIn(instructions)
        }) return -1
    val listed = (recipe.matchedIngredients + recipe.missingIngredients)
        .mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
    val supported = hits.any { hit ->
        hit.recipe.title == title && hit.recipe.sourceType in setOf("original", "adapted") &&
            hit.recipe.stepsBrief.isNotBlank() && (hit.matchedIngredients + hit.missingCoreIngredients)
                .all { SafetyFilter.cleanIngredientKey(it) in listed }
    }
    return if (supported) 1 else 0
}

/**
 * 端侧零依赖轻量食谱 RAG 检索引擎（HowToCook 及分开标注的家庭改编、原创配方）。
 * 离线推荐按主料覆盖率排序。AI 定制优先使用带做法的有来源配方。
 */
class RecipeRagEngine(private val recipes: List<KbRecipe>, homeRecipes: List<Recipe> = emptyList()) {
    private val sources = recipes.associateBy { it.id }
    private val local = RecipeNormalizer.normalizeRecipes(homeRecipes).mapNotNull { item ->
        val source = sources[item.id]?.takeIf { it.title == item.title && it.sourcePath.isNotBlank() }
            ?: return@mapNotNull null
        val label = when (source.sourceType) {
            "adapted" -> "离线家庭改编 · " + source.sourceName +
                if (source.id.startsWith("r3_")) " · 未试做" else ""
            "ai_original" -> "离线 AI 原创 · 未试做"
            "original" -> "离线家常改编 · HowToCook"
            else -> return@mapNotNull null
        }
        item.copy(ragSource = label + " #" + source.id)
    }
    val homeCount get() = local.size
    internal val dishSearch by lazy { DishSearchIndex(recipes, local) }

    fun sourceUrl(label: String): String? {
        val id = label.substringAfterLast(" #", "")
        val entry = sources[id] ?: return null
        if (entry.sourceType == "adapted") {
            if (entry.id.startsWith("r3_")) {
                return entry.sourceUrl.takeIf {
                    Regex("""https://www\.xiachufang\.com/recipe/[0-9]+/""").matches(it) &&
                        it == "https://www.xiachufang.com/" + entry.sourcePath
                }
            }
            return entry.sourceUrl.takeIf { it.startsWith("https://github.com/") && "/blob/" in it }
        }
        if (entry.sourceType != "original" || "HowToCook #" !in label) return null
        val path = sources[id]?.sourcePath?.takeIf { it.startsWith("dishes/") && ".." !in it } ?: return null
        return "https://github.com/Anduin2017/HowToCook/blob/d9766cbec47531dd500a3b4585a2d89115606c2e/" +
            path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    /** Only complete, separately edited recipes may enter cooking mode. No network or untrusted model text. */
    fun homeMeals(
        ingredients: List<IngredientInput>, profile: UserProfile, mode: MealComboMode,
        excludeTitles: List<String> = emptyList(), tasteSummary: TastePreferenceSummary? = null,
        localHour: Int? = null
    ): List<Recipe> {
        val keys = ingredients.mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
        val excluded = excludeTitles.mapTo(hashSetOf(), SafetyFilter::titleKey)
        val eligible = local.asSequence()
            .filter { SafetyFilter.titleKey(it.title) !in excluded && MealRules.allowed(it, profile, mode) }
            .map { MealRules.reconcile(it, keys) }
            .filter { it.primaryCount > 0 && SafetyFilter.isRecipeSafeForProfile(it, profile) }
            .map { card ->
                if (tasteSummary == null) card else card.copy(
                    preferenceMatch = TasteProfileAnalyzer.describePreferenceMatch(card, tasteSummary)
                )
            }.toList()
        return MealRules.arrange(eligible, mode, limit = 10, localHour = localHour)
    }

    internal data class ExtraTimeMeal(val recipe: Recipe, val minutes: Int)

    /** 只为能用齐所选主料、且只差几分钟的一道菜提供入口，不改变正常排序和用户档案。 */
    internal fun extraTimeMeal(
        ingredients: List<IngredientInput>, profile: UserProfile, excludeTitles: List<String> = emptyList()
    ): ExtraTimeMeal? {
        val keys = ingredients.mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
        val selected = keys.filterNot { SafetyFilter.isStapleKey(it, "") }
        if (selected.size < 2) return null
        val excluded = excludeTitles.mapTo(hashSetOf(), SafetyFilter::titleKey)
        val extended = profile.copy(maxMinutes = profile.maxMinutes + 5)
        val dish = local.asSequence()
            .filter { recipe ->
                recipe.cookMinutes in 1..extended.maxMinutes && SafetyFilter.titleKey(recipe.title) !in excluded &&
                    (recipe.matchedIngredients + recipe.missingIngredients)
                        .map(SafetyFilter::cleanIngredientKey).containsAll(selected)
            }
            .sortedBy { it.cookMinutes }
            .filter { MealRules.allowed(it, extended, MealComboMode.SINGLE) }
            .map { MealRules.reconcile(it, keys) }
            .firstOrNull { it.missingIngredients.isEmpty() && SafetyFilter.isRecipeSafeForProfile(it, profile) }
            ?: return null
        if (dish.cookMinutes <= profile.maxMinutes) return null
        return ExtraTimeMeal(dish, dish.cookMinutes - profile.maxMinutes)
    }

    fun modelSource(recipe: Recipe, hits: List<RagRecipeHit>): String {
        val title = SafetyFilter.rules.titleAliases[recipe.title.trim()] ?: recipe.title.trim()
        val names = (recipe.matchedIngredients + recipe.missingIngredients).mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
        val reference = hits.singleOrNull { hit ->
            hit.recipe.title == title && coreByRecipe[hit.recipe.id]?.keys?.all { it in names } == true
        } ?: return "AI 生成"
        return "AI 生成 · 同菜参考 " + reference.recipe.sourceName + " #" + reference.recipe.id
    }


    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        @Volatile
        private var cachedInstance: RecipeRagEngine? = null

        fun getInstance(context: Context): RecipeRagEngine {
            cachedInstance?.let { return it }
            return synchronized(this) {
                cachedInstance ?: loadFromAssets(context).also { cachedInstance = it }
            }
        }

        private fun loadFromAssets(context: Context): RecipeRagEngine {
            val loaded = runCatching {
                context.applicationContext.assets.open("recipes_kb.json").bufferedReader(Charsets.UTF_8).use {
                    json.decodeFromString<RecipeKnowledgeBasePayload>(it.readText()).recipes
                }
            }.getOrDefault(emptyList())
            val home = runCatching {
                context.applicationContext.assets.open("home-recipes.json").bufferedReader(Charsets.UTF_8).use {
                    json.decodeFromString<List<Recipe>>(it.readText())
                }
            }.getOrDefault(emptyList())
            return RecipeRagEngine(loaded, home)
        }
    }

    val size: Int get() = recipes.size

    private fun matcher(profile: UserProfile?) =
        SafetyFilter.matcher(profile?.let { it.allergens + it.excludedFoods }.orEmpty())

    private val coreByRecipe by lazy {
        recipes.associate { kb ->
            kb.id to kb.ingredients.filterNot { it in kb.optionalIngredients || SafetyFilter.isDefaultPantryStaple(it, kb.title) }
                .distinctBy(SafetyFilter::cleanIngredientKey)
                .associateBy(SafetyFilter::cleanIngredientKey)
        }
    }

    fun retrieveForRecommend(
        ingredients: List<IngredientInput>,
        profile: UserProfile,
        comboMode: MealComboMode,
        excludeTitles: List<String> = emptyList(),
        tasteSummary: TastePreferenceSummary? = null,
        topK: Int = 6
    ): List<RagRecipeHit> {
        if (recipes.isEmpty() || ingredients.isEmpty() || topK <= 0) return emptyList()

        val blocked = matcher(profile)
        val userIngs = ingredients.map { SafetyFilter.cleanIngredientKey(it.name) }.filter { it.isNotEmpty() }.toSet()
        val excludedSet = excludeTitles.mapTo(hashSetOf()) { SafetyFilter.titleKey(it) }
        val preferredFlavors = tasteSummary?.topFlavors?.take(3)?.map { it.first }?.toSet().orEmpty()
        val preferredMethods = tasteSummary?.topMethods?.take(2)?.map { it.first }?.toSet().orEmpty()
        val preferredIngs = tasteSummary?.topIngredients?.take(4)?.map { it.first }?.toSet().orEmpty()

        val candidates = recipes.mapNotNull { kb ->
            if (SafetyFilter.titleKey(kb.title) in excludedSet) return@mapNotNull null
            if (kb.cookMinutes != null && !MealRules.permits(kb.cookMinutes, kb.equipmentUsed, profile, comboMode))
                return@mapNotNull null
            val byName = coreByRecipe.getValue(kb.id)
            val coreIngs = byName.values
            if (coreIngs.isEmpty()) return@mapNotNull null

            val matched = byName.filterKeys { it in userIngs }.values.toList()
            val missing = coreIngs.filterNot { it in matched }

            // 至少要命中 1 样现有食材
            if (matched.isEmpty() || !safeReference(kb, blocked)) return@mapNotNull null

            val overlapRatio = matched.size.toDouble() / coreIngs.size.toDouble()
            val hitFlavorTags = kb.flavors.filter { it in preferredFlavors }
            val hitMethodTags = kb.methods.filter { it in preferredMethods }
            val hitPrefIng = preferredIngs.any { SafetyFilter.cleanIngredientKey(it) in byName }

            val tasteBonus = (hitFlavorTags.size * 0.14 + hitMethodTags.size * 0.10 + if (hitPrefIng) 0.08 else 0.0)
                .coerceAtMost(0.35)

            val modeBonus = when (comboMode) {
                MealComboMode.MEAT_AND_VEG -> if (kb.category in setOf("荤菜", "素菜", "水产")) 0.15 else 0.0
                MealComboMode.TWO_DISH_SOUP -> if (kb.category in setOf("荤菜", "素菜", "汤粥")) 0.18 else 0.0
                MealComboMode.QUICK_SOLO -> if (kb.difficulty == "简单" || kb.category in setOf("主食", "早餐")) 0.18 else 0.0
                MealComboMode.LIGHT_FIT -> if ("清淡" in kb.flavors || "凉拌" in kb.methods || "蒸煮" in kb.methods) 0.22 else 0.0
                MealComboMode.SINGLE -> 0.0
            }

            // Same as backend/app/rag.py. A reference is evidence for a method, not a popularity count.
            val reference = when {
                kb.stepsBrief.isBlank() -> 0.0
                kb.sourceType in setOf("original", "adapted") -> 0.55
                else -> 0.25
            }
            val named = byName.keys.any { it.isNotBlank() && it in userIngs && it in kb.title }
            val baseScore = reference + (if (named) 0.15 else 0.0) + modeBonus + tasteBonus + 0.10 * overlapRatio

            RagRecipeHit(
                recipe = kb,
                score = baseScore,
                matchedIngredients = matched,
                missingCoreIngredients = missing,
                matchedTasteTags = (hitFlavorTags + hitMethodTags).distinct()
            )
        }.sortedWith(compareByDescending<RagRecipeHit> { it.score }
            .thenBy { it.recipe.cookMinutes ?: Int.MAX_VALUE })

        if (comboMode == MealComboMode.TWO_DISH_SOUP && candidates.size > topK) {
            // 保证两菜一汤检索池里一定混入汤粥候选
            val soups = candidates.filter { it.recipe.category == "汤粥" }.take(2)
            val others = candidates.filterNot { it in soups }.take((topK - soups.size).coerceAtLeast(1))
            return (others + soups).take(topK)
        }
        return candidates.take(topK)
    }

    fun retrieveForChefAsk(
        question: String,
        currentRecipeTitle: String? = null,
        profile: UserProfile? = null,
        topK: Int = 3
    ): List<KbRecipe> {
        if (recipes.isEmpty() || topK <= 0) return emptyList()
        val query = "${currentRecipeTitle.orEmpty()} $question".trim().lowercase()
        if (query.isEmpty()) return emptyList()

        val blocked = matcher(profile)
        return recipes.mapNotNull { kb ->
            if (kb.title.isBlank()) return@mapNotNull null
            var score = 0.0
            val titleLow = kb.title.lowercase()
            if (!currentRecipeTitle.isNullOrBlank() &&
                (titleLow.contains(currentRecipeTitle.trim().lowercase()) || currentRecipeTitle.trim().lowercase().contains(titleLow))
            ) {
                score += 10.0
            }
            if (query.contains(titleLow)) score += 8.0
            kb.ingredients.forEach { ing ->
                if (ing.length >= 2 && query.contains(ing.lowercase())) score += 2.2
            }
            kb.flavors.forEach { fl ->
                if (query.contains(fl.lowercase())) score += 1.0
            }
            kb.methods.forEach { md ->
                if (query.contains(md.lowercase())) score += 1.0
            }
            if (score <= 0.0 || !safeReference(kb, blocked)) null else (kb to score)
        }.sortedByDescending { it.second }.take(topK).map { it.first }
    }

    fun formatHitsForRecommendPrompt(hits: List<RagRecipeHit>): String {
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("【灵厨食谱库参考 · 家庭配方时间为估计】")
            appendLine("请核对同菜的常用配料、做法与火候，缺料如实列出，遵守过敏与忌口限制。")
            hits.forEachIndexed { idx, hit ->
                val r = hit.recipe
                val missPart = if (hit.missingCoreIngredients.isNotEmpty()) {
                    "还缺 ${hit.missingCoreIngredients.joinToString("、")}"
                } else {
                    "主料齐"
                }
                append("${idx + 1}.《${r.title}》[${r.sourceName}][${r.category}] ")
                append("已有:${hit.matchedIngredients.joinToString("、")}；$missPart。")
                if (r.optionalIngredients.isNotEmpty()) append(" 可选：" + r.optionalIngredients.joinToString("、"))
                if (r.quantities.isNotBlank()) append(" 配比：" + r.quantities + "。")
                if (r.stepsBrief.isNotBlank()) appendLine(" 要点:${r.stepsBrief}") else appendLine()
            }
        }.trimEnd()
    }

    fun formatHitsForChefPrompt(hits: List<KbRecipe>): String {
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("【灵厨食谱库参考】")
            hits.forEachIndexed { idx, r ->
                append("${idx + 1}.《${r.title}》[${r.sourceName}]")
                if (r.optionalIngredients.isNotEmpty()) append(" 可选：" + r.optionalIngredients.joinToString("、"))
                if (r.quantities.isNotBlank()) append(" 配比：" + r.quantities + "。")
                if (r.stepsBrief.isNotBlank()) appendLine(" 做法:${r.stepsBrief}") else appendLine()
            }
        }.trimEnd()
    }
}
