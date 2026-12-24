package com.lingchu.aichef.data

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
