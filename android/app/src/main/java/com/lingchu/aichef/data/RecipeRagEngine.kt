package com.lingchu.aichef.data

import android.content.Context
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.min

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
    @SerialName("source_path") val sourcePath: String = ""
)

@Serializable
data class RecipeKnowledgeBasePayload(
    val source: String = "Anduin2017/HowToCook",
    val license: String = "Unlicense",
    val count: Int = 0,
    val recipes: List<KbRecipe> = emptyList()
)

data class RagRecipeHit(
    val recipe: KbRecipe,
    val score: Double,
    val matchedIngredients: List<String>,
    val missingCoreIngredients: List<String>,
    val matchedTasteTags: List<String>
)

/**
 * 端侧零依赖轻量食谱 RAG 检索引擎（基于 Anduin2017/HowToCook Unlicense 公开食谱库）。
 * 支持：1) 现有食材高匹配召回；2) 补料解锁（仅缺 1~2 样主配菜）；3) 爱吃口味部分权重加分；4) 主厨问答检索。
 */
class RecipeRagEngine(private val recipes: List<KbRecipe>, homeRecipes: List<Recipe> = emptyList()) {
    private val sources = recipes.associateBy { it.id }
    private val local = RecipeNormalizer.normalizeRecipes(homeRecipes).mapNotNull { item ->
        val source = sources[item.id]?.takeIf { it.title == item.title && it.sourcePath.isNotBlank() }
            ?: return@mapNotNull null
        item.copy(ragSource = "离线家常改编 · HowToCook #" + source.id)
    }
    val homeCount get() = local.size

    fun sourceUrl(label: String): String? {
        val id = label.substringAfterLast("HowToCook #", "")
        val path = sources[id]?.sourcePath?.takeIf { it.startsWith("dishes/") && ".." !in it } ?: return null
        return "https://github.com/Anduin2017/HowToCook/blob/d9766cbec47531dd500a3b4585a2d89115606c2e/" +
            path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    /** Only complete, separately edited recipes may enter cooking mode. No network or untrusted model text. */
    fun homeMeals(
        ingredients: List<IngredientInput>, profile: UserProfile, mode: MealComboMode,
        missing: Int? = null, excludeTitles: List<String> = emptyList()
    ): List<Recipe> {
        val keys = ingredients.mapTo(hashSetOf()) { SafetyFilter.cleanIngredientKey(it.name) }
        val excluded = excludeTitles.mapTo(hashSetOf(), SafetyFilter::titleKey)
        val eligible = local.asSequence()
            .filter { SafetyFilter.titleKey(it.title) !in excluded && MealRules.allowed(it, profile, mode) }
            .map { MealRules.reconcile(it, keys) }
            .filter { it.primaryCount > 0 && it.missingIngredients.size <= 1 }
            .filter { missing == null || it.missingIngredients.size == missing }
            .filter { mode != MealComboMode.UNLOCK_NEW || it.missingIngredients.size == 1 }
            .filter { SafetyFilter.isRecipeSafeForProfile(it, profile) }.toList()
        return MealRules.arrange(eligible, mode, limit = 10)
    }

    fun modelSource(recipe: Recipe, hits: List<RagRecipeHit>): String {
        val title = SafetyFilter.rules.titleAliases[recipe.title.trim()] ?: recipe.title.trim()
        val names = (recipe.matchedIngredients + recipe.missingIngredients).mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
        val reference = hits.singleOrNull { hit ->
            hit.recipe.title == title && coreByRecipe[hit.recipe.id]?.keys?.all { it in names } == true
        } ?: return "AI 生成"
        return "AI 生成 · 同菜参考 HowToCook #" + reference.recipe.id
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

    private fun isSafe(kb: KbRecipe, blocked: (String) -> Boolean): Boolean =
        !blocked(kb.title) && !blocked(kb.summary) && !blocked(kb.category) &&
            !kb.flavors.any(blocked) && !kb.methods.any(blocked) &&
            !kb.ingredients.any(blocked) && !kb.staples.any(blocked) && !kb.optionalIngredients.any(blocked) &&
            !blocked(kb.quantities) && !blocked(kb.stepsBrief)

    private val coreByRecipe by lazy {
        recipes.associate { kb ->
            kb.id to kb.ingredients.filterNot { it in kb.optionalIngredients || SafetyFilter.isDefaultPantryStaple(it) }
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
        val excludedSet = excludeTitles.map { it.trim().lowercase() }.toSet()
        val preferredFlavors = tasteSummary?.topFlavors?.take(3)?.map { it.first }?.toSet().orEmpty()
        val preferredMethods = tasteSummary?.topMethods?.take(2)?.map { it.first }?.toSet().orEmpty()
        val preferredIngs = tasteSummary?.topIngredients?.take(4)?.map { it.first }?.toSet().orEmpty()

        val candidates = recipes.mapNotNull { kb ->
            if (kb.title.trim().lowercase() in excludedSet) return@mapNotNull null
            val byName = coreByRecipe.getValue(kb.id)
            val coreIngs = byName.values
            if (coreIngs.isEmpty()) return@mapNotNull null

            val matched = byName.filterKeys { it in userIngs }.values.toList()
            val missing = coreIngs.filterNot { it in matched }

            // 至少要命中 1 样现有食材
            if (matched.isEmpty() || !isSafe(kb, blocked)) return@mapNotNull null

            val overlapRatio = matched.size.toDouble() / coreIngs.size.toDouble()
            val hitFlavorTags = kb.flavors.filter { it in preferredFlavors }
            val hitMethodTags = kb.methods.filter { it in preferredMethods }
            val hitPrefIng = preferredIngs.any { SafetyFilter.cleanIngredientKey(it) in byName }

            // 口味偏好作为部分权重（约 30% 量级，不淹没食材匹配）
            val tasteBonus = (hitFlavorTags.size * 0.14 + hitMethodTags.size * 0.10 + if (hitPrefIng) 0.08 else 0.0)
                .coerceAtMost(0.35)

            val modeBonus = when (comboMode) {
                MealComboMode.UNLOCK_NEW -> {
                    // 补料解锁模式：严格卡在缺 1~2 样主配菜
                    when (missing.size) {
                        1 -> 0.55
                        2 -> 0.42
                        else -> return@mapNotNull null
                    }
                }
                MealComboMode.MEAT_AND_VEG -> if (kb.category in setOf("荤菜", "素菜", "水产")) 0.15 else 0.0
                MealComboMode.TWO_DISH_SOUP -> if (kb.category in setOf("荤菜", "素菜", "汤粥")) 0.18 else 0.0
                MealComboMode.QUICK_SOLO -> if (kb.difficulty == "简单" || kb.category in setOf("主食", "早餐")) 0.18 else 0.0
                MealComboMode.LIGHT_FIT -> if ("清淡" in kb.flavors || "凉拌" in kb.methods || "蒸煮" in kb.methods) 0.22 else 0.0
                MealComboMode.SINGLE -> 0.0
            }

            // 普通模式优先高匹配、低缺料；补料解锁模式优先“有交集 + 缺 1~2 样新主料”
            val baseScore = if (comboMode == MealComboMode.UNLOCK_NEW) {
                0.35 * overlapRatio + 0.12 * min(matched.size, 3) + modeBonus + tasteBonus
            } else {
                0.55 * overlapRatio + 0.10 * min(matched.size, 4) - 0.06 * missing.size + modeBonus + tasteBonus
            }

            RagRecipeHit(
                recipe = kb,
                score = baseScore,
                matchedIngredients = matched,
                missingCoreIngredients = missing,
                matchedTasteTags = (hitFlavorTags + hitMethodTags).distinct()
            )
        }.sortedWith(compareBy<RagRecipeHit> { it.missingCoreIngredients.size }
            .thenByDescending { it.matchedIngredients.size.toDouble() / (it.matchedIngredients.size + it.missingCoreIngredients.size) }
            .thenByDescending { it.score })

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
            if (score <= 0.0 || !isSafe(kb, blocked)) null else (kb to score)
        }.sortedByDescending { it.second }.take(topK).map { it.first }
    }

    fun formatHitsForRecommendPrompt(hits: List<RagRecipeHit>, unlockMode: Boolean): String {
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("【HowToCook 食谱库精炼参考】")
            if (unlockMode) {
                appendLine("以下真实食谱仅需补买 1~2 样主配菜即可解锁，请参考其配比与真实火候耗时：")
            } else {
                appendLine("请参考以下真实食谱的用量配比与火候节奏（按用户食材灵活微调，严守过敏/忌口红线）：")
            }
            hits.forEachIndexed { idx, hit ->
                val r = hit.recipe
                val missPart = if (hit.missingCoreIngredients.isNotEmpty()) {
                    "补买:${hit.missingCoreIngredients.joinToString("、")}"
                } else {
                    "主料齐"
                }
                append("${idx + 1}.《${r.title}》[${r.category}] ")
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
            appendLine("【HowToCook 参考】")
            hits.forEachIndexed { idx, r ->
                append("${idx + 1}.《${r.title}》")
                if (r.optionalIngredients.isNotEmpty()) append(" 可选：" + r.optionalIngredients.joinToString("、"))
                if (r.quantities.isNotBlank()) append(" 配比：" + r.quantities + "。")
                if (r.stepsBrief.isNotBlank()) appendLine(" 做法:${r.stepsBrief}") else appendLine()
            }
        }.trimEnd()
    }
}
