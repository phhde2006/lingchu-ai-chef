package com.lingchu.aichef

import com.lingchu.aichef.data.*
import com.lingchu.aichef.ui.StepTimerLogic
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RecipeStepTimerTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun allOriginalOfflineStepsUseTheHomeCardFormat() {
        val cards = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        val ai = cards.filter { it.id.startsWith("lc_") }
        assertEquals(75, ai.size)
        for (recipe in ai) {
            val normalized = RecipeNormalizer.normalizeRecipes(listOf(recipe)).single()
            assertTrue(recipe.title, RecipePortions.forRecipe(recipe).heading.contains("人份"))
            assertEquals(recipe.title, (1..recipe.steps.size).toList(), recipe.steps.map { it.id })
            assertTrue(recipe.title, recipe.steps.all {
                it.title.isNotBlank() && it.heat.isNotBlank() && it.instruction.isNotBlank() && it.tip.isNotBlank()
            })
            assertEquals(recipe.title, recipe.steps, normalized.steps)
            assertTrue(recipe.title, normalized.steps.sumOf { it.timerSeconds ?: 0 } <= recipe.cookMinutes * 60)
            if (recipe.title !in setOf("芝麻酱拌拉面", "小番茄拌牛油果")) {
                assertTrue(recipe.title, normalized.steps.any { it.timerSeconds != null })
            }
        }
        val wings = ai.single { it.title == "蒜香鸡翅" }
        assertEquals(listOf(null, 240, 1080), wings.steps.map { it.timerSeconds })
    }

    @Test fun cookingEndpointsAreNotDurationRangesOrPlatingOnly() {
        fun seconds(body: String) = RecipeNormalizer.sanitizeStepTimer(
            RecipeStep(1, "加热", body, timerSeconds = 60), 20
        )
        assertEquals(480, seconds("焖约8分钟至里外热透。"))
        assertEquals(300, seconds("煮5分钟到汤汁略浓。"))
        assertNull(seconds("焖8分钟至10分钟。"))
        assertNull(seconds("焖8分钟至约10分钟。"))
        assertEquals(60, RecipeNormalizer.sanitizeStepTimer(
            RecipeStep(1, "浇汁", "翻动青椒至熟透，盛出。", timerSeconds = 60), 10
        ))
    }

    @Test fun modelAndSavedStepsPreferUnambiguousDurationsAndRetainRestTimers() {
        val raw = json.decodeFromString<Recipe>("""{
            "id":"ai","title":"煎饼","summary":"约2人份 · 香软","difficulty":"简单","cook_minutes":18,
            "steps":[
              {"id":1,"title":"洗切","heat":"无需开火","instruction":"洗净切块","timer_seconds":600},
              {"id":2,"title":"调糊","instruction":"搅拌均匀，静置5分钟。","timer_seconds":null},
              {"id":3,"title":"煎饼","instruction":"中火煎1分30秒。","timer_seconds":12},
              {"id":4,"title":"翻面","instruction":"煎2至3分钟","timer_seconds":180},
              {"id":5,"title":"盛出","instruction":"装盘。"}]
        }""")
        val recipe = RecipeNormalizer.normalizeRecipes(listOf(raw)).single()
        assertEquals(listOf(null,300,90,null,null),recipe.steps.map { it.timerSeconds })
        assertEquals("中火",recipe.steps[2].heat)
        assertEquals(recipe,RecipeNormalizer.normalizeRecipes(listOf(recipe)).single())
    }

    @Test fun manualTimeDoesNotAlterAnUntimedFavoriteOrAnotherStep() {
        val recipe = Recipe("ai","凉拌菜","约2人份",10,"简单",
            steps = listOf(RecipeStep(1,"调汁","调匀"), RecipeStep(2,"拌匀","拌匀")))
        val original = SavedTimer(recipe,1,95,94000L,210000L,9)
        val restored = json.decodeFromString<SavedTimer>(json.encodeToString(original))
        assertNull(restored.recipe.steps.first().timerSeconds)
        assertEquals(95000L,restored.totalSeconds * 1000L)
        assertEquals(85000L,restored.left(125000L,9))
        assertEquals(restored.key,SavedTimer.keyFor(recipe.copy(id = "favorite"),1))
        assertNotEquals(restored.key,SavedTimer.keyFor(recipe,2))
    }

    @Test fun customDurationHonorsClockLimits() {
        assertEquals(1,StepTimerLogic.customSeconds("","1"))
        assertEquals(90,StepTimerLogic.customSeconds("1","30"))
        assertEquals(14399,StepTimerLogic.customSeconds("239","59"))
        assertEquals(14400,StepTimerLogic.customSeconds("240",""))
        for ((m,s) in listOf("" to "", "0" to "00","0" to "60","-1" to "3","240" to "1","12" to "x")) {
            assertNull(StepTimerLogic.customSeconds(m, s))
        }
    }
}
