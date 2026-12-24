package com.lingchu.aichef

import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.MealRules
import com.lingchu.aichef.data.Recipe
import org.junit.Assert.assertEquals
import org.junit.Test

class MealTimeOrderTest {
    private fun dish(title: String) = Recipe(title, title, "", 15, "简单",
        matchPercent = 100, matchedIngredients = listOf("鸡蛋", "西红柿"))

    private val breakfast = dish("鸡蛋饼")
    private val lunch = dish("西红柿炒鸡蛋")
    private val dinner = dish("西红柿蛋花汤")
    private val neutral = dish("拌豆腐")
    private val choices = listOf(neutral, breakfast, lunch, dinner)

    private fun rank(hour: Int?, candidates: List<Recipe> = choices) =
        MealRules.arrange(candidates, MealComboMode.SINGLE, limit = candidates.size, localHour = hour)

    @Test fun onlyBreaksTiesDuringMealHours() {
        listOf(5, 9).forEach { assertEquals(breakfast, rank(it).first()) }
        listOf(10, 15).forEach { assertEquals(lunch, rank(it).first()) }
        listOf(16, 21).forEach { assertEquals(dinner, rank(it).first()) }
        listOf(null, -1, 4, 22, 24).forEach { assertEquals(choices, rank(it)) }
        assertEquals(listOf(lunch, neutral, breakfast, dinner), rank(12))
    }

    @Test fun matchTasteAndTimeBudgetStillComeFirst() {
        val priority = listOf(
            neutral.copy(matchedIngredients = neutral.matchedIngredients + "香菇"),
            neutral.copy(preferenceMatch = "符合偏好"),
            neutral.copy(cookMinutes = 10), breakfast, breakfast.copy(matchPercent = 80)
        )
        assertEquals(priority, rank(8, priority.reversed()))
        assertEquals(choices, MealRules.selectRoles(choices, MealComboMode.SINGLE, choices.size))
    }
}
