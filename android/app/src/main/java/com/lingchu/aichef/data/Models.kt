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

@Serializable
data class RecommendRequest(
    val ingredients: List<IngredientInput>,
    val profile: UserProfile
)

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
    @SerialName("timer_seconds") val timerSeconds: Int? = null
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
    val steps: List<RecipeStep> = emptyList()
)

@Serializable
data class DirectRecommendPayload(
    val recipes: List<Recipe>
)

@Serializable
data class RecommendResponse(
    val recipes: List<Recipe>,
    @SerialName("request_id") val requestId: String = ""
)

data class ChatMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val content: String,
    val errorMessage: String? = null,
    val wasStopped: Boolean = false
) {
    val isCompleteSuccess: Boolean
        get() = errorMessage == null && !wasStopped && content.isNotBlank()
}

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

data class ConnectionConfig(
    val mode: ConnectionMode = ConnectionMode.LOCAL_BACKEND,
    val backendUrl: String = "http://127.0.0.1:18790",
    val lanToken: String = "",
    val directBaseUrl: String = "https://api.openai.com/v1",
    val directApiKey: String = "",
    val directModel: String = "gpt-6.2-sol"
) {
    override fun toString(): String =
        "ConnectionConfig(mode=$mode, backendUrl=$backendUrl, lanToken=${if (lanToken.isEmpty()) "<empty>" else "***"}, directBaseUrl=$directBaseUrl, directApiKey=${if (directApiKey.isEmpty()) "<empty>" else "***"}, directModel=$directModel)"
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

object RecipeNormalizer {
    /** 确保进入 UI 前每道菜谱 ID 与每个步骤 ID 严格唯一且正数计时合法，杜绝 LazyColumn 重复 key 崩溃与计时器串台。 */
    fun normalizeRecipes(recipes: List<Recipe>): List<Recipe> {
        val seenRecipeIds = HashSet<String>()
        return recipes.mapIndexedNotNull { rIdx, recipe ->
            val validSteps = recipe.steps.filter { it.instruction.isNotBlank() }
            if (validSteps.isEmpty()) return@mapIndexedNotNull null

            val rawId = recipe.id.trim().ifEmpty { "recipe_${rIdx + 1}" }
            val uniqueRecipeId = if (seenRecipeIds.add(rawId)) rawId else "${rawId}_${rIdx + 1}"

            val seenStepIds = HashSet<Int>()
            val normalizedSteps = validSteps.mapIndexed { sIdx, step ->
                val candidateId = if (step.id > 0 && seenStepIds.add(step.id)) {
                    step.id
                } else {
                    var fallback = sIdx + 1
                    while (!seenStepIds.add(fallback)) fallback++
                    fallback
                }
                val cleanTimer = step.timerSeconds?.takeIf { it in 1..14400 }
                step.copy(id = candidateId, timerSeconds = cleanTimer)
            }
            recipe.copy(id = uniqueRecipeId, steps = normalizedSteps)
        }
    }
}
