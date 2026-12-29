package com.lingchu.aichef.data

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 最近一次跟做独立于倒计时。AI 菜和已移除的搜菜结果也能按原步骤恢复。 */
@Serializable
internal data class CookingProgress(val recipe: Recipe, val stepId: Int) {
    val index: Int get() = recipe.steps.indexOfFirst { it.id == stepId }
    fun belongsTo(other: Recipe) = recipe.title == other.title && recipe.steps == other.steps

    fun validOrNull(): CookingProgress? {
        val normalized = RecipeNormalizer.normalizeRecipes(listOf(recipe)).singleOrNull() ?: return null
        return copy(recipe = normalized).takeIf { it.index >= 0 }
    }
}

/** Only write on user actions or completion. A process restart must not restart an entire timer. */
@Serializable
data class SavedTimer(
    val recipe: Recipe,
    val stepId: Int,
    val totalSeconds: Int,
    val remainingMs: Long,
    val deadlineMs: Long?,
    val boot: Int
) {
    val key: String get() = keyFor(recipe, stepId)

    // 收藏可能改变菜谱 ID，生成的另一道菜也可能复用原 ID。按计时键判断本次跟做。
    fun belongsTo(dish: Recipe): Boolean = key == keyFor(dish, stepId)

    fun canResume(bootNow: Int): Boolean = deadlineMs != null && boot >= 0 && boot == bootNow

    fun left(nowMs: Long, bootNow: Int): Long {
        val remaining = remainingMs.coerceIn(0L, totalSeconds.coerceIn(1, 14400) * 1000L)
        if (!canResume(bootNow)) return remaining
        return (requireNotNull(deadlineMs) - nowMs).coerceIn(0L, remaining)
    }

    companion object {
        // A favorite can have a different id and the same recipe. AI can reuse an id for a new dish.
        fun keyFor(recipe: Recipe, stepId: Int): String {
            val content = recipe.title + "\n" + Json.encodeToString(recipe.steps)
            return UUID.nameUUIDFromBytes(content.toByteArray()).toString() + "_" + stepId
        }
    }
}
