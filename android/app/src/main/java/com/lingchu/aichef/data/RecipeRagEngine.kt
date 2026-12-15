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
    @SerialName("steps_brief") val stepsBrief: String = ""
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
class RecipeRagEngine(private val recipes: List<KbRecipe>) {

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
            return RecipeRagEngine(loaded)
        }
    }

    val size: Int get() = recipes.size

    private fun isIngredientMatch(userIng: String, kbIng: String): Boolean {
        val u = userIng.trim().lowercase()
        val k = kbIng.trim().lowercase()
        if (u.isEmpty() || k.isEmpty()) return false
        return u == k || u.contains(k) || k.contains(u)
    }

    private fun isSafeForProfile(kb: KbRecipe, profile: UserProfile?): Boolean {
        if (profile == null) return true
        val blockedTerms = (profile.allergens + profile.excludedFoods).filter { it.isNotBlank() }
        if (blockedTerms.isEmpty()) return true
        val probe = Recipe(
            id = kb.id,
            title = kb.title,
            summary = listOf(kb.summary, kb.category, kb.flavors.joinToString(" "), kb.methods.joinToString(" "))
                .filter { it.isNotBlank() }.joinToString(" "),
            cookMinutes = 10,
            difficulty = kb.difficulty,
            matchedIngredients = kb.ingredients + kb.staples + listOfNotNull(kb.quantities.takeIf { it.isNotBlank() }),
            steps = listOf(RecipeStep(1, "步骤", kb.stepsBrief.ifBlank { kb.title }, tip = kb.quantities))
        )
        return SafetyFilter.isRecipeSafeForProfile(probe, profile)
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

        val userIngs = ingredients.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
        val excludedSet = excludeTitles.map { it.trim().lowercase() }.toSet()
        val preferredFlavors = tasteSummary?.topFlavors?.take(3)?.map { it.first }?.toSet().orEmpty()
        val preferredMethods = tasteSummary?.topMethods?.take(2)?.map { it.first }?.toSet().orEmpty()
        val preferredIngs = tasteSummary?.topIngredients?.take(4)?.map { it.first }?.toSet().orEmpty()

        val candidates = recipes.mapNotNull { kb ->
            if (kb.title.trim().lowercase() in excludedSet) return@mapNotNull null
            if (!isSafeForProfile(kb, profile)) return@mapNotNull null

            val coreIngs = kb.ingredients.filterNot { SafetyFilter.isDefaultPantryStaple(it) }
            if (coreIngs.isEmpty()) return@mapNotNull null

            val matched = coreIngs.filter { kbIng -> userIngs.any { u -> isIngredientMatch(u, kbIng) } }
            val missing = coreIngs.filterNot { it in matched }

            // 至少要命中 1 样现有食材
            if (matched.isEmpty()) return@mapNotNull null

            val overlapRatio = matched.size.toDouble() / coreIngs.size.toDouble()
            val hitFlavorTags = kb.flavors.filter { it in preferredFlavors }
            val hitMethodTags = kb.methods.filter { it in preferredMethods }
            val hitPrefIng = coreIngs.any { ci -> preferredIngs.any { pi -> isIngredientMatch(pi, ci) } }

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
        }.sortedByDescending { it.score }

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

        return recipes.mapNotNull { kb ->
            if (kb.title.isBlank()) return@mapNotNull null
            if (!isSafeForProfile(kb, profile)) return@mapNotNull null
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
            if (score <= 0.0) null else (kb to score)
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
                if (r.quantities.isNotBlank()) append(" 配比:${r.quantities.take(65)}。")
                if (r.stepsBrief.isNotBlank()) appendLine(" 要点:${r.stepsBrief.take(110)}") else appendLine()
            }
        }.trimEnd()
    }

    fun formatHitsForChefPrompt(hits: List<KbRecipe>): String {
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("【HowToCook 参考】")
            hits.forEachIndexed { idx, r ->
                append("${idx + 1}.《${r.title}》")
                if (r.quantities.isNotBlank()) append(" 配比:${r.quantities.take(65)}。")
                if (r.stepsBrief.isNotBlank()) appendLine(" 做法:${r.stepsBrief.take(120)}") else appendLine()
            }
        }.trimEnd()
    }
}
