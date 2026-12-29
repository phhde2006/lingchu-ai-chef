package com.lingchu.aichef.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HealthInfo(
    val status: String,
    val service: String,
    val model: String,
    @SerialName("reasoning_effort") val reasoningEffort: String
)

@Serializable
data class RecognizedItem(
    val name: String,
    val category: String,
    @SerialName("needs_review") val needsReview: Boolean
)

@Serializable
data class DirectRecognizePayload(
    val items: List<RecognizedItem>
)

@Serializable
data class RecognizeResponse(
    val items: List<RecognizedItem>,
    @SerialName("request_id") val requestId: String = ""
)

@Serializable
data class IngredientInput(
    val name: String,
    val amount: String? = null
)

@Serializable
data class UserProfile(
    val allergens: List<String> = emptyList(),
    @SerialName("excluded_foods") val excludedFoods: List<String> = emptyList(),
    @SerialName("spice_level") val spiceLevel: String = "微辣",
    val cuisines: List<String> = listOf("家常菜"),
    val goals: List<String> = listOf("美味均衡"),
    val equipment: List<String> = listOf("炒锅", "电饭煲"),
    @SerialName("max_minutes") val maxMinutes: Int = 30
)

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class RecommendRequest(
    val ingredients: List<IngredientInput>,
    val profile: UserProfile,
    @SerialName("combo_mode") val comboMode: String? = null,
    @SerialName("exclude_titles") val excludeTitles: List<String> = emptyList(),
    @SerialName("taste_preferences") val tastePreferences: List<String> = emptyList(),
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    @SerialName("custom_note")
    val customNote: String? = null
)

object RecommendationLimits {
    const val INGREDIENTS = 40
    const val EXCLUSIONS = 20
    const val CUSTOM_NOTE_MAX = 120
    const val PROFILE_LIST_MAX = 50

    fun exclusions(current: List<String>, dismissed: Collection<String>) =
        (current + dismissed).map { it.trim() }.filter { it.isNotEmpty() }
            .asReversed().distinctBy(SafetyFilter::titleKey).take(EXCLUSIONS).reversed()
}

object CustomNoteResolver {
    private val whitespace = Regex("\\s+")
    private val excludeClause = Regex("(?:不想吃|不要放|不加|不放|不要|不吃|别加|别放|去掉|忌口|不能吃|排除)\\s*([^，,。;；\\s]+)")
    private val tokenSplit = Regex("[、/和及与]+")
    private val trailingParticles = charArrayOf('了', '的', '啊', '呢', '吧', '呀')
    private val noSpiceRegex = Regex("(?:免辣|无辣|不(?:想|能|要)?吃辣|不(?:要|加|放)辣|别(?:加|放)辣|忌辣)")
    private val timeCapRegex = Regex("(?:(?:不超过|最多|控制在)\\s*(\\d{1,3})\\s*分钟|(\\d{1,3})\\s*分钟\\s*(?:内|以内|搞定|做好))")
    private val spicyExclusions = listOf("辣椒", "小米辣", "朝天椒", "泡椒", "剁椒", "豆瓣酱", "辣椒酱", "辣油", "红油")
    private val nonFoodAdjectives = setOf(
        "油", "太油", "油腻", "重油", "多油", "咸", "太咸", "重盐",
        "甜", "太甜", "酸", "太酸", "腻", "麻烦", "复杂", "久", "太久", "生", "硬", "太硬"
    )
    private val comboShorthands = mapOf(
        "葱姜蒜" to listOf("葱", "姜", "蒜"),
        "葱蒜" to listOf("葱", "蒜"),
        "姜蒜" to listOf("姜", "蒜"),
        "葱姜" to listOf("葱", "姜")
    )

    fun sanitize(raw: String?): String =
        raw.orEmpty().replace(whitespace, " ").trim().take(RecommendationLimits.CUSTOM_NOTE_MAX)

    fun applyToProfile(profile: UserProfile, rawNote: String?): Pair<String, UserProfile> {
        val clean = sanitize(rawNote)
        if (clean.isEmpty()) return "" to profile

        val extraExcluded = mutableListOf<String>()
        var nextSpice = profile.spiceLevel
        if (noSpiceRegex.containsMatchIn(clean)) {
            nextSpice = "免辣"
            extraExcluded.addAll(spicyExclusions)
        }

        for (m in excludeClause.findAll(clean)) {
            for (part in m.groupValues[1].split(tokenSplit)) {
                val token = part.trim().trimEnd(*trailingParticles).trim()
                if (token.isEmpty() || token.length > 15 || token in nonFoodAdjectives) continue
                if (token == "辣" || token == "太辣") {
                    nextSpice = "免辣"
                    extraExcluded.addAll(spicyExclusions)
                    continue
                }
                val expanded = comboShorthands[token]
                if (expanded != null) {
                    extraExcluded.addAll(expanded)
                } else {
                    extraExcluded.add(token)
                }
            }
        }

        var nextMinutes = profile.maxMinutes
        val tm = timeCapRegex.find(clean)
        if (tm != null) {
            val mins = (tm.groupValues[1].ifEmpty { tm.groupValues[2] }).toIntOrNull()
            if (mins != null && mins in 5..240) {
                nextMinutes = minOf(nextMinutes, mins)
            }
        }

        val mergedExcluded = ProfileMutations.dedupCaseInsensitive(profile.excludedFoods + extraExcluded)
            .take(RecommendationLimits.PROFILE_LIST_MAX)
        return clean to profile.copy(
            excludedFoods = mergedExcluded,
            spiceLevel = nextSpice,
            maxMinutes = nextMinutes
        )
    }
}

enum class MealComboMode(val label: String, val subtitle: String, val promptHint: String) {
    SINGLE(
        label = "随心单菜",
        subtitle = "优先常见家常做法，缺料会标明",
        promptHint = "请推荐 3 道风格各异、做法符合日常习惯的家常单菜供用户挑选。"
    ),
    MEAT_AND_VEG(
        label = "一荤一素",
        subtitle = "1 道主菜 + 1 道爽口素菜，营养均衡",
        promptHint = "请严格按「一荤一素」整桌组合推荐 2 道菜：第 1 道为主菜（荤菜或高蛋白主菜，如肉/禽/蛋/豆腐），第 2 道为爽口素菜，两道菜口味互补、不重样。"
    ),
    TWO_DISH_SOUP(
        label = "两菜一汤",
        subtitle = "2 道下饭菜 + 1 道快手汤，一桌搞定",
        promptHint = "请严格按「两菜一汤」整桌组合推荐 3 道菜：第 1 道为主菜、第 2 道为配菜、第 3 道为清爽快手汤品，整体上桌搭配协调。"
    ),
    QUICK_SOLO(
        label = "一人快手",
        subtitle = "15 分钟内搞定，少洗锅、省时下饭",
        promptHint = "请推荐 3 道适合单人食用的超快手菜（盖饭/拌面/一锅出/快炒），每道菜总耗时尽量控制在 10~15 分钟内，减少洗锅负担。"
    ),
    LIGHT_FIT(
        label = "减脂轻食",
        subtitle = "高蛋白、少油少糖、清爽无负担",
        promptHint = "请推荐 3 道高蛋白、低油低脂的减脂轻食搭配（蒸/煮/凉拌/少油快煎优先），热量清晰克制。"
    )
}

@Serializable
data class Substitution(
    val missing: String,
    val substitute: String,
    val note: String = ""
)

@Serializable
data class RecipeStep(
    val id: Int,
    val title: String,
    val instruction: String,
    val tip: String = "",
    @SerialName("timer_seconds") val timerSeconds: Int? = null,
    val heat: String = ""
)

@Serializable
data class Recipe(
    val id: String,
    val title: String,
    val summary: String,
    @SerialName("cook_minutes") val cookMinutes: Int,
    val difficulty: String,
    @SerialName("equipment_used") val equipmentUsed: List<String> = emptyList(),
    @SerialName("calories_kcal") val caloriesKcal: Int = 0,
    @SerialName("match_percent") val matchPercent: Int = 0,
    @SerialName("matched_ingredients") val matchedIngredients: List<String> = emptyList(),
    @SerialName("missing_ingredients") val missingIngredients: List<String> = emptyList(),
    val substitutions: List<Substitution> = emptyList(),
    val steps: List<RecipeStep> = emptyList(),
    @SerialName("rag_source") val ragSource: String = "",
    @SerialName("preference_match") val preferenceMatch: String = ""
)

@Serializable
data class DirectRecommendPayload(
    val recipes: List<Recipe>
)

@Serializable
data class RecommendResponse(
    val recipes: List<Recipe>,
    @SerialName("request_id") val requestId: String = "",
    val notice: String = ""
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val content: String,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("was_stopped") val wasStopped: Boolean = false,
    @SerialName("context_step_id") val contextStepId: Int? = null
) {
    val isCompleteSuccess: Boolean
        get() = errorMessage == null && !wasStopped && content.isNotBlank()
}

@Serializable
data class ChefChatSession(
    val id: String,
    val title: String,
    @SerialName("recipe_title") val recipeTitle: String? = null,
    @SerialName("recipe_snapshot") val recipeSnapshot: Recipe? = null,
    @SerialName("updated_at_ms") val updatedAtMs: Long = 0L,
    val messages: List<ChatMessage> = emptyList()
)

@Serializable
data class CookedDishRecord(
    val id: String,
    @SerialName("recipe_title") val recipeTitle: String,
    @SerialName("recipe_snapshot") val recipeSnapshot: Recipe,
    @SerialName("photo_path") val photoPath: String? = null,
    val rating: Int = 5,
    val note: String = "",
    @SerialName("cooked_at_ms") val cookedAtMs: Long = 0L,
    @SerialName("chat_session_id") val chatSessionId: String? = null
)

@Serializable
data class HistoryMessageDto(
    val role: String,
    val content: String
)

@Serializable
data class ChefAskRequest(
    val question: String,
    val recipe: Recipe? = null,
    @SerialName("step_id") val stepId: Int? = null,
    val history: List<HistoryMessageDto> = emptyList(),
    val profile: UserProfile? = null
)

@Serializable
data class ChefAskResponse(
    val answer: String,
    @SerialName("request_id") val requestId: String = ""
)

@Serializable
data class ApiErrorDetail(
    val code: String = "unknown",
    val message: String = "请求失败",
    val retryable: Boolean = true
)

@Serializable
data class ApiErrorResponse(
    val error: ApiErrorDetail,
    @SerialName("request_id") val requestId: String = ""
)

enum class ConnectionMode {
    LOCAL_BACKEND,
    DIRECT_API
}

enum class DirectReasoningEffort(val apiValue: String, val label: String, val subtitle: String) {
    LOW("low", "极速模式", "大幅降低思考延迟，日常荐菜推荐"),
    MEDIUM("medium", "深度思考", "推理更细腻，适合复杂多菜搭配")
}

@Serializable
data class ConnectionConfig(
    val mode: ConnectionMode = ConnectionMode.LOCAL_BACKEND,
    val backendUrl: String = "http://127.0.0.1:18790",
    val lanToken: String = "",
    val directBaseUrl: String = "https://api.openai.com/v1",
    val directApiKey: String = "",
    val directModel: String = "gpt-6.2-sol",
    val directReasoningEffort: DirectReasoningEffort = DirectReasoningEffort.LOW
) {
    override fun toString(): String =
        "ConnectionConfig(mode=$mode, lanToken=${if (lanToken.isEmpty()) "<empty>" else "***"}, directApiKey=${if (directApiKey.isEmpty()) "<empty>" else "***"}, directModel=$directModel, directReasoningEffort=${directReasoningEffort.apiValue})"
}

sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data class Ready(val profile: UserProfile, val version: Long) : ProfileLoadState
    data class Error(val message: String) : ProfileLoadState
}

sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data class Done(val requestId: String) : StreamEvent
    data class Error(val message: String, val retryable: Boolean = true) : StreamEvent
}

@Serializable
data class PersistedIngredient(
    val id: String,
    val name: String,
    val amount: String = "",
    val category: String = "其他",
    @SerialName("needs_review") val needsReview: Boolean = false,
    val omitted: Boolean = false
)

@Serializable
data class LikedDishEntry(
    val id: String,
    val title: String,
    val flavors: List<String> = emptyList(),
    val methods: List<String> = emptyList(),
    @SerialName("added_at_ms") val addedAtMs: Long = 0L
)

data class TastePreferenceSummary(
    val topFlavors: List<Pair<String, Int>> = emptyList(),
    val topMethods: List<Pair<String, Int>> = emptyList(),
    val topIngredients: List<Pair<String, Int>> = emptyList(),
    val likedTitles: List<String> = emptyList(),
    val totalLikedCount: Int = 0
) {
    val isEmpty: Boolean get() = totalLikedCount == 0

    fun toPreferenceTokens(): List<String> =
        (topFlavors.take(3).map { "口味:${it.first}" } +
            topMethods.take(2).map { "做法:${it.first}" } +
            topIngredients.take(3).map { "食材:${it.first}" })

    fun toPromptGuidance(): String {
        if (isEmpty) return ""
        val parts = mutableListOf<String>()
        if (topFlavors.isNotEmpty()) parts += "偏爱口味：${topFlavors.take(3).joinToString("、") { it.first }}"
        if (topMethods.isNotEmpty()) parts += "偏爱做法：${topMethods.take(2).joinToString("、") { it.first }}"
        if (likedTitles.isNotEmpty()) parts += "平时爱吃：${likedTitles.take(5).joinToString("、")}"
        return "用户爱吃偏好参考（在保留常见做法的基础上，请让 1~2 道贴合偏爱，保留 1 道换换风味避免单调）：${parts.joinToString("；")}。"
    }
}

object TasteProfileAnalyzer {
    val availableFlavors = listOf("咸鲜", "酸甜", "香辣", "麻辣", "蒜香", "酱香", "酸辣", "清淡", "五香", "奶香")
    val availableMethods = listOf("快炒", "焖炖", "蒸煮", "煎烙", "凉拌", "煲汤", "烘烤", "油炸")

    private val flavorRules: List<Pair<String, List<String>>> = listOf(
        "麻辣" to listOf("麻辣", "花椒", "麻椒", "水煮", "口水", "毛血旺"),
        "香辣" to listOf("干辣椒", "小米辣", "辣子", "辣椒", "剁椒", "虎皮", "辣", "川", "湘"),
        "酸辣" to listOf("酸辣", "泡椒", "酸菜", "酸汤"),
        "酸甜" to listOf("糖醋", "番茄", "西红柿", "菠萝", "咕噜", "茄汁", "醋溜", "酸甜"),
        "蒜香" to listOf("蒜蓉", "蒜香", "蒜泥", "蒜"),
        "酱香" to listOf("红烧", "豆瓣酱", "酱爆", "京酱", "焖", "卤", "照烧", "黑椒", "酱"),
        "奶香" to listOf("黄油", "奶油", "芝士", "奶酪", "牛奶", "椰浆"),
        "五香" to listOf("五香", "十三香", "八角", "桂皮", "卤"),
        "清淡" to listOf("清炒", "清蒸", "白灼", "凉拌", "清汤", "蒸蛋", "白粥", "清炖"),
        "咸鲜" to listOf("葱油", "蚝油", "鲜", "家常", "炒蛋", "蒸", "汤")
    )

    private val methodRules: List<Pair<String, List<String>>> = listOf(
        "快炒" to listOf("炒", "爆", "煸", "炝"),
        "焖炖" to listOf("炖", "焖", "红烧", "煲", "卤", "熬", "烧"),
        "蒸煮" to listOf("蒸", "白灼", "焯", "烫", "水煮", "煮"),
        "煎烙" to listOf("煎", "烙", "贴", "扒"),
        "凉拌" to listOf("凉拌", "拌", "拍黄瓜", "口水"),
        "煲汤" to listOf("汤", "羹", "粥"),
        "烘烤" to listOf("烤", "空气炸锅", "焗"),
        "油炸" to listOf("炸", "酥")
    )

    fun inferFlavors(text: String): List<String> =
        flavorRules.filter { (_, keys) -> keys.any { text.contains(it) } }
            .map { it.first }
            .take(3)
            .ifEmpty { listOf("咸鲜") }

    fun inferMethods(text: String): List<String> =
        methodRules.filter { (_, keys) -> keys.any { text.contains(it) } }
            .map { it.first }
            .take(2)
            .ifEmpty { listOf("快炒") }

    fun summarize(favorites: List<Recipe>, manualLikes: List<LikedDishEntry>): TastePreferenceSummary {
        val flavorCounts = linkedMapOf<String, Int>()
        val methodCounts = linkedMapOf<String, Int>()
        val ingCounts = linkedMapOf<String, Int>()
        val titles = linkedSetOf<String>()

        manualLikes.forEach { entry ->
            val t = entry.title.trim()
            if (t.isNotEmpty()) titles += t
            val fl = entry.flavors.ifEmpty { inferFlavors(t) }
            val md = entry.methods.ifEmpty { inferMethods(t) }
            fl.forEach { flavorCounts[it] = (flavorCounts[it] ?: 0) + 1 }
            md.forEach { methodCounts[it] = (methodCounts[it] ?: 0) + 1 }
        }

        favorites.forEach { recipe ->
            val t = recipe.title.trim()
            if (t.isNotEmpty()) titles += t
            val corpus = "${recipe.title} ${recipe.summary} ${recipe.matchedIngredients.joinToString(" ")}"
            inferFlavors(corpus).forEach { flavorCounts[it] = (flavorCounts[it] ?: 0) + 1 }
            inferMethods(corpus).forEach { methodCounts[it] = (methodCounts[it] ?: 0) + 1 }
            recipe.matchedIngredients
                .filterNot(recipe::isSeasoning)
                .forEach { ing ->
                    val clean = ing.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                        .replace(Regex("[0-9０-９]+.*$"), "").trim()
                    if (clean.length in 1..8) {
                        ingCounts[clean] = (ingCounts[clean] ?: 0) + 1
                    }
                }
        }

        return TastePreferenceSummary(
            topFlavors = flavorCounts.entries.sortedByDescending { it.value }.map { it.key to it.value }.take(5),
            topMethods = methodCounts.entries.sortedByDescending { it.value }.map { it.key to it.value }.take(4),
            topIngredients = ingCounts.entries.sortedByDescending { it.value }.map { it.key to it.value }.take(5),
            likedTitles = titles.toList(),
            totalLikedCount = titles.size
        )
    }

    /** 计算某道推荐菜命中的用户偏爱标签（用于卡片轻提示） */
    fun describePreferenceMatch(recipe: Recipe, summary: TastePreferenceSummary): String {
        if (summary.isEmpty) return ""
        val corpus = "${recipe.title} ${recipe.summary} ${recipe.steps.joinToString(" ") { it.title }}"
        val hitFlavors = summary.topFlavors.take(3).map { it.first }.filter { it in inferFlavors(corpus) }
        val hitMethods = summary.topMethods.take(2).map { it.first }.filter { it in inferMethods(corpus) }
        val hits = (hitFlavors.take(2) + hitMethods.take(1)).distinct()
        return if (hits.isEmpty()) "" else "贴合偏爱 · ${hits.joinToString(" / ")}"
    }
}

object LikedDishMutations {
    fun addManualLike(
        existing: List<LikedDishEntry>,
        title: String,
        flavors: List<String>,
        methods: List<String>,
        maxEntries: Int = 60
    ): List<LikedDishEntry> {
        val clean = title.trim().take(24)
        if (clean.isEmpty()) return existing
        val resolvedFlavors = flavors.ifEmpty { TasteProfileAnalyzer.inferFlavors(clean) }
        val resolvedMethods = methods.ifEmpty { TasteProfileAnalyzer.inferMethods(clean) }
        val entry = LikedDishEntry(
            id = "like_${clean.lowercase().hashCode().toUInt().toString(16)}",
            title = clean,
            flavors = resolvedFlavors,
            methods = resolvedMethods,
            addedAtMs = System.currentTimeMillis()
        )
        return (listOf(entry) + existing.filterNot { it.title.trim().equals(clean, ignoreCase = true) })
            .take(maxEntries)
    }

    fun removeManualLike(existing: List<LikedDishEntry>, id: String): List<LikedDishEntry> =
        existing.filterNot { it.id == id }
}

@Serializable
data class ShoppingItem(
    val id: String,
    val name: String,
    @SerialName("source_recipes") val sourceRecipes: List<String> = emptyList(),
    val checked: Boolean = false
)

object RecipeFavoritesMutations {
    fun favoriteKey(recipe: Recipe): String = recipe.title.trim().lowercase()

    fun isFavorite(favorites: List<Recipe>, recipe: Recipe): Boolean {
        val key = favoriteKey(recipe)
        if (key.isEmpty()) return false
        return favorites.any { favoriteKey(it) == key }
    }

    fun toggleFavorite(favorites: List<Recipe>, recipe: Recipe, maxSaved: Int = 50): List<Recipe> {
        val key = favoriteKey(recipe)
        if (key.isEmpty()) return favorites
        val exists = favorites.any { favoriteKey(it) == key }
        return if (exists) {
            favorites.filterNot { favoriteKey(it) == key }
        } else {
            val stableId = "fav_${key.hashCode().toUInt().toString(16)}"
            val cleanCopy = RecipeNormalizer.normalizeRecipes(listOf(recipe.copy(id = stableId))).firstOrNull()
                ?: recipe.copy(id = stableId)
            (listOf(cleanCopy) + favorites).take(maxSaved)
        }
    }

    /** 检测收藏的历史菜谱是否触碰用户最新修改的过敏原或忌口 */
    fun findConflictingRestrictions(recipe: Recipe, profile: UserProfile?): List<String> {
        if (profile == null) return emptyList()
        return SafetyFilter.conflictingTerms(recipe, profile)
    }
}

internal data class ShoppingAmount(val name: String, val value: java.math.BigDecimal?, val unit: String) {
    val key = SafetyFilter.ingredientIdentity(name)
    val amount get() = value?.let { it.stripTrailingZeros().toPlainString() + unit }.orEmpty()

    companion object {
        private val numeric = Regex("""^(.+?)\s*(\d+(?:\.\d+)?)\s*(千克|公斤|克|kg|g|ml|毫升|升|个|枚|根|片|只|块|袋|棵|颗|斤|两|盒|瓣|把|条|瓶|包|杯|碗|勺|粒|朵|份)$""")
        fun parse(text: String): ShoppingAmount {
            val plain = java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFKC)
            val match = numeric.matchEntire(plain) ?: return ShoppingAmount(text.trim(), null, "")
            val (name, value, unit) = match.destructured
            if (name.last().isDigit() || name.trimEnd().lastOrNull() in listOf('-', '~', '至', '/', '到')) {
                return ShoppingAmount(text.trim(), null, "")
            }
            return ShoppingAmount(name.trim(), value.toBigDecimalOrNull(), unit)
        }
    }
}

object ShoppingListMutations {
    // 与合并规则使用同一品名和单位。已勾选但尚未入篮的项目也算已加入，不能反复补买。
    private fun pendingItems(cart: List<ShoppingItem>, recipe: Recipe): List<String> {
        val recorded = cart.asSequence().filter { item ->
            item.sourceRecipes.any { it.equals(recipe.title.trim(), ignoreCase = true) }
        }.map { ShoppingAmount.parse(it.name).let { amount -> amount.key to amount.unit } }.toSet()
        return recipe.missingIngredients.filterNot { raw ->
            val incoming = ShoppingAmount.parse(raw.trim().take(40))
            (incoming.key to incoming.unit) in recorded
        }
    }

    internal fun alreadyAdded(cart: List<ShoppingItem>, recipe: Recipe) =
        recipe.missingIngredients.isNotEmpty() && pendingItems(cart, recipe).isEmpty()

    /** 一次加购整道菜或整桌缺料。空间不足就保留原清单，不留下半份采购任务。 */
    internal fun addRecipeNeeds(
        cart: List<ShoppingItem>, recipes: List<Recipe>, maxItems: Int = 100
    ): List<ShoppingItem>? {
        var next = cart
        for (recipe in recipes) {
            val needed = pendingItems(next, recipe)
            if (needed.isEmpty()) continue
            next = mergeItems(next, needed, recipe.title, maxItems).first
            if (!alreadyAdded(next, recipe)) return null
        }
        return next
    }

    fun mergeItems(
        existing: List<ShoppingItem>,
        rawNames: List<String>,
        recipeTitle: String? = null,
        maxItems: Int = 100
    ): Pair<List<ShoppingItem>, Int> {
        val cleanSource = recipeTitle?.trim()?.takeIf { it.isNotEmpty() }
        val cleanInputs = rawNames
            .map { it.trim().take(40) }
            .filter { it.isNotEmpty() }
        if (cleanInputs.isEmpty()) return existing to 0

        val mutable = existing.toMutableList()
        var affectedCount = 0

        for (itemName in cleanInputs) {
            val incoming = ShoppingAmount.parse(itemName)
            val idx = mutable.indexOfFirst {
                val old = ShoppingAmount.parse(it.name)
                old.key == incoming.key && old.unit == incoming.unit
            }
            if (idx >= 0) {
                val cur = mutable[idx]
                val old = ShoppingAmount.parse(cur.name)
                val sameRecipe = cleanSource != null && cur.sourceRecipes.any { it.equals(cleanSource, true) }
                val updatedSources = if (cleanSource == null || sameRecipe) cur.sourceRecipes else cur.sourceRecipes + cleanSource
                // Repeated taps must not double the same recipe. Manual additions are explicit.
                val merged = when {
                    cur.checked -> itemName
                    !sameRecipe && old.value != null && incoming.value != null ->
                        old.name + " " + old.copy(value = old.value + incoming.value).amount
                    else -> cur.name
                }
                if (cur.checked || merged != cur.name) affectedCount++
                mutable[idx] = cur.copy(name = merged, sourceRecipes = updatedSources, checked = false)
            } else {
                if (mutable.size >= maxItems) continue
                affectedCount++
                mutable.add(
                    0,
                    ShoppingItem(
                        id = "shop_${System.nanoTime()}_${affectedCount}",
                        name = itemName,
                        sourceRecipes = if (cleanSource != null) listOf(cleanSource) else emptyList(),
                        checked = false
                    )
                )
            }
        }
        return sortUncheckedFirst(mutable) to affectedCount
    }

    fun toggleChecked(existing: List<ShoppingItem>, id: String): List<ShoppingItem> =
        existing.map { if (it.id == id) it.copy(checked = !it.checked) else it }

    /** 桌面可能仍显示上一次的快照。迟到的点按不能反选或勾掉后来修改过的数量。 */
    fun markPurchased(existing: List<ShoppingItem>, id: String, displayedName: String): List<ShoppingItem> {
        if (existing.none { it.id == id && it.name == displayedName && !it.checked }) return existing
        return sortUncheckedFirst(existing.map { if (it.id == id) it.copy(checked = true) else it })
    }

    fun removeItem(existing: List<ShoppingItem>, id: String): List<ShoppingItem> =
        existing.filterNot { it.id == id }

    fun clearChecked(existing: List<ShoppingItem>): List<ShoppingItem> =
        existing.filterNot { it.checked }

    private fun sortUncheckedFirst(list: List<ShoppingItem>): List<ShoppingItem> {
        val (unchecked, checked) = list.partition { !it.checked }
        return unchecked + checked
    }

    fun formatForShare(items: List<ShoppingItem>): String {
        if (items.isEmpty()) return ""
        val (unchecked, checked) = items.partition { !it.checked }
        return buildString {
            appendLine("【灵厨买菜清单】待买 ${unchecked.size} 项")
            unchecked.forEach { item ->
                val src = if (item.sourceRecipes.isNotEmpty()) "（用于：${item.sourceRecipes.joinToString(" / ")}）" else ""
                appendLine("□ ${item.name}$src")
            }
            if (checked.isNotEmpty()) {
                if (unchecked.isNotEmpty()) appendLine("---")
                appendLine("已备齐 ${checked.size} 项：${checked.joinToString("、") { it.name }}")
            }
        }.trimEnd()
    }
}

object ChefSessionMutations {
    fun upsertSession(
        sessions: List<ChefChatSession>,
        updated: ChefChatSession,
        maxSessions: Int = 30
    ): List<ChefChatSession> {
        val trimmed = updated.copy(messages = updated.messages.takeLast(60))
        val remaining = sessions.filterNot { it.id == trimmed.id }
        return (listOf(trimmed) + remaining)
            .sortedByDescending { it.updatedAtMs }
            .take(maxSessions)
    }

    fun deleteSession(sessions: List<ChefChatSession>, id: String): List<ChefChatSession> =
        sessions.filterNot { it.id == id }

    fun findSessionForRecipe(sessions: List<ChefChatSession>, recipeTitle: String): ChefChatSession? {
        val key = recipeTitle.trim()
        if (key.isEmpty()) return null
        return sessions.firstOrNull { it.recipeTitle?.trim().equals(key, ignoreCase = true) }
    }

    fun deriveTitle(recipeTitle: String?, firstQuestion: String?): String {
        val cleanRecipe = recipeTitle?.trim().orEmpty()
        if (cleanRecipe.isNotEmpty()) return cleanRecipe.take(24)
        val cleanQ = firstQuestion?.trim()?.replace('\n', ' ').orEmpty()
        if (cleanQ.isNotEmpty()) return cleanQ.take(20)
        return "新烹饪对话"
    }
}

object CookedDishMutations {
    const val MAX_RECORDS = 60
    const val FULL_MESSAGE = "展柜已满（60 件）。请先到展柜导出作品，再自行移除不需要的记录。"

    fun addRecord(
        records: List<CookedDishRecord>,
        record: CookedDishRecord,
        maxRecords: Int = MAX_RECORDS
    ): List<CookedDishRecord> {
        if (records.size >= maxRecords && records.none { it.id == record.id }) return records
        val clamped = record.copy(
            rating = record.rating.coerceIn(1, 5),
            note = record.note.trim().take(300)
        )
        return (listOf(clamped) + records.filterNot { it.id == clamped.id })
            .sortedByDescending { it.cookedAtMs }
    }

    fun removeRecord(records: List<CookedDishRecord>, id: String): List<CookedDishRecord> =
        records.filterNot { it.id == id }
}

object RecipeNormalizer {
    private val explicitHeatRegex = Regex("(猛火快炒|猛火|中大火|中小火|大火|中火|小火|微火|无需开火|不开火|免开火|关火)")
    private val prepOnlyRegex = Regex("(洗|切|改刀|备菜|准备|调汁|调制料汁|装盘|盛出|摆盘|撒葱花|打散|搅拌均匀)")
    private val activeCookRegex = Regex("(炒|煎|炸|焖|炖|煮|蒸|烤|焯|烫|腌|烧|熬|收汁|爆香|煸|滑|烘|加热|回锅|煨|炝锅|至熟透|至热透)")
    private val restingRegex = Regex("静置|冷藏|浸泡|泡发|醒面|醒发|发酵|腌制|冷却|散热")
    private val slowCookRegex = Regex("(炖|煲|卤|红烧|清蒸|蒸|烤|熬|焖|腌|泡发|醒面)")

    /** 提取步骤火候标签；若模型未单独填 heat，则从正文中提取兜底。 */
    fun resolveStepHeat(step: RecipeStep): String {
        val raw = step.heat.trim()
        if (raw.isNotEmpty()) return raw
        val text = "${step.title} ${step.instruction} ${step.tip}"
        val matched = explicitHeatRegex.find(text)?.value
        if (!matched.isNullOrBlank()) {
            return when (matched) {
                "不开火", "免开火" -> "无需开火"
                else -> matched
            }
        }
        return if (prepOnlyRegex.containsMatchIn(text) && !activeCookRegex.containsMatchIn(text)) {
            "无需开火"
        } else {
            ""
        }
    }

    /** 提炼整道菜的火候节奏摘要（去重相邻重复火候，最多展示 4 段） */
    fun summarizeHeatFlow(recipe: Recipe): List<String> {
        val flow = mutableListOf<String>()
        for (step in recipe.steps) {
            val h = resolveStepHeat(step)
            if (h.isBlank() || h == "无需开火") continue
            if (flow.lastOrNull() != h) {
                flow.add(h)
            }
        }
        return flow.take(4)
    }

    /** 约束步骤倒计时，杜绝模型给备菜/快炒填出不切实际的超长计时。 */
    fun sanitizeStepTimer(step: RecipeStep, cookMinutes: Int): Int? {
        val text = "${step.title} ${step.instruction}"
        // 纯备菜/调汁/装盘步骤不显示无意义倒计时
        if (prepOnlyRegex.containsMatchIn(text) && !activeCookRegex.containsMatchIn(text) &&
            !restingRegex.containsMatchIn(text)) {
            return null
        }
        // Only correct a complete, unambiguous duration. Never take just the tail of a range or multiple actions.
        when (val parsed = StepDuration.read(step)) {
            is StepDuration.Exact -> return parsed.seconds
            StepDuration.Manual -> return null
            StepDuration.Absent -> Unit
        }
        val raw = step.timerSeconds?.takeIf { it in 1..14400 } ?: return null
        // 爆香步骤一般 10~45 秒，超过 90 秒明显不合理
        if ((text.contains("爆香") || text.contains("炝锅")) && !slowCookRegex.containsMatchIn(text) && raw > 90) {
            return 30
        }
        // 非慢炖/蒸烤/腌制类的单步快炒，不应超过 6 分钟或超过整菜预计耗时
        val isSlow = slowCookRegex.containsMatchIn(text)
        if (!isSlow && raw > 360 && Regex("(快炒|翻炒|滑炒|爆炒|煎制)").containsMatchIn(text)) {
            val cap = (cookMinutes.coerceIn(5, 30) * 60 / 2).coerceIn(90, 240)
            return cap
        }
        return raw
    }

    /** 确保进入 UI 前每道菜谱 ID 与每个步骤 ID 严格唯一且正数计时合法，杜绝 LazyColumn 重复 key 崩溃与计时器串台。 */
    fun normalizeRecipes(recipes: List<Recipe>): List<Recipe> {
        val seenRecipeIds = HashSet<String>()
        return recipes.mapIndexedNotNull { rIdx, recipe ->
            val validSteps = recipe.steps.filter { it.instruction.isNotBlank() }
            if (validSteps.isEmpty()) return@mapIndexedNotNull null

            val rawId = recipe.id.trim().ifEmpty { "recipe_${rIdx + 1}" }
            var uniqueRecipeId = rawId
            var suffix = rIdx + 1
            while (!seenRecipeIds.add(uniqueRecipeId)) uniqueRecipeId = rawId + "_" + suffix++

            val seenStepIds = HashSet<Int>()
            val normalizedSteps = validSteps.mapIndexed { sIdx, step ->
                val candidateId = if (step.id > 0 && seenStepIds.add(step.id)) {
                    step.id
                } else {
                    var fallback = sIdx + 1
                    while (!seenStepIds.add(fallback)) fallback++
                    fallback
                }
                val resolvedHeat = resolveStepHeat(step)
                val cleanTimer = sanitizeStepTimer(step, recipe.cookMinutes)
                step.copy(id = candidateId, heat = resolvedHeat, timerSeconds = cleanTimer)
            }
            recipe.copy(id = uniqueRecipeId, steps = normalizedSteps)
        }
    }
}

object MealComboMutations {
    fun recipeKey(recipe: Recipe): String = recipe.title.trim().lowercase()

    fun isInCombo(combo: List<Recipe>, recipe: Recipe): Boolean {
        val key = recipeKey(recipe)
        return key.isNotEmpty() && combo.any { recipeKey(it) == key }
    }

    fun toggleRecipe(combo: List<Recipe>, recipe: Recipe, maxDishes: Int = 6): List<Recipe> {
        val key = recipeKey(recipe)
        if (key.isEmpty()) return combo
        return if (combo.any { recipeKey(it) == key }) {
            combo.filterNot { recipeKey(it) == key }
        } else {
            (combo + recipe).take(maxDishes)
        }
    }

    fun totalCookMinutes(combo: List<Recipe>): Int = combo.sumOf { it.cookMinutes.coerceAtLeast(1) }

    fun totalCalories(combo: List<Recipe>): Int = combo.sumOf { it.caloriesKcal.coerceAtLeast(0) }

    fun mergedMissingIngredients(combo: List<Recipe>): List<String> =
        combo.fold(emptyList<ShoppingItem>()) { existing, recipe ->
            ShoppingListMutations.mergeItems(
                existing, recipe.missingIngredients.filterNot(recipe::isSeasoning),
                recipe.title, Int.MAX_VALUE
            ).first
        }.asReversed().map { it.name }
}
