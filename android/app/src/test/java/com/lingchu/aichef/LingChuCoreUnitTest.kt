package com.lingchu.aichef

import com.lingchu.aichef.data.ConnectionConfig
import com.lingchu.aichef.data.EndpointValidator
import com.lingchu.aichef.data.IngredientInput
import com.lingchu.aichef.data.ProfileMutations
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.data.RecipeStep
import com.lingchu.aichef.data.RecommendResponse
import com.lingchu.aichef.data.ResponsesProtocolParser
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.StreamEvent
import com.lingchu.aichef.data.Substitution
import com.lingchu.aichef.data.UserProfile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LingChuCoreUnitTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseRecommendResponseDto() {
        val raw = """
            {
              "recipes": [
                {
                  "id": "r1",
                  "title": "番茄炒蛋",
                  "summary": "经典家常菜",
                  "cook_minutes": 10,
                  "difficulty": "简单",
                  "equipment_used": ["炒锅"],
                  "calories_kcal": 260,
                  "match_percent": 100,
                  "matched_ingredients": ["鸡蛋", "西红柿"],
                  "missing_ingredients": ["小葱"],
                  "substitutions": [
                    {"missing": "小葱", "substitute": "蒜苗", "note": "增香"}
                  ],
                  "steps": [
                    {"id": 1, "title": "滑炒", "instruction": "炒蛋", "tip": "快炒", "timer_seconds": 45}
                  ]
                }
              ],
              "request_id": "req123"
            }
        """.trimIndent()
        val parsed = json.decodeFromString<RecommendResponse>(raw)
        assertEquals(1, parsed.recipes.size)
        assertEquals(45, parsed.recipes[0].steps[0].timerSeconds)
    }

    @Test
    fun extractResponsesTextSkipsReasoningAndRejectsInvalidTypes() {
        val raw = """
            {
              "output": [
                {"type": "reasoning", "summary": []},
                {"type": "message", "content": [{"type": "output_text", "text": "{\"items\":[]}"}]}
              ]
            }
        """.trimIndent()
        assertEquals("{\"items\":[]}", ResponsesProtocolParser.extractOutputText(raw))

        // 非字符串 text 原语应严格报错而非误读为数字字符串
        val badType = """
            {"output": [{"type": "message", "content": [{"type": "output_text", "text": 12345}]}]}
        """.trimIndent()
        assertThrows(IllegalStateException::class.java) {
            ResponsesProtocolParser.extractOutputText(badType)
        }
    }

    @Test
    fun parseResponsesStreamEventsHandlesDeltaDoneAndIncomplete() {
        val delta = ResponsesProtocolParser.parseStreamEvent(
            "response.output_text.delta",
            """{"type":"response.output_text.delta","delta":"先炒蛋"}"""
        )
        assertTrue(delta is StreamEvent.Delta && delta.text == "先炒蛋")

        val done = ResponsesProtocolParser.parseStreamEvent(
            "response.completed",
            """{"type":"response.completed"}"""
        )
        assertTrue(done is StreamEvent.Done)

        val incomplete = ResponsesProtocolParser.parseStreamEvent(
            "response.incomplete",
            """{"type":"response.incomplete"}"""
        )
        assertTrue(incomplete is StreamEvent.Error)
    }

    @Test
    fun safetyFilterWordBoundariesAndAliases() {
        val profile = UserProfile(
            allergens = listOf("egg", "shellfish"),
            excludedFoods = listOf("鱼", "香菜")
        )
        val eggplantDish = Recipe(
            id = "ok_eggplant",
            title = "鱼香茄子 (Braised Eggplant)",
            summary = "酸甜微辣下饭素菜",
            cookMinutes = 15,
            difficulty = "简单",
            matchedIngredients = listOf("茄子 2根"),
            missingIngredients = listOf("蒜末"),
            substitutions = listOf(
                Substitution("蒜末", "香菜", "应剔除"),
                Substitution("蒜末", "葱花", "安全替代")
            ),
            steps = listOf(RecipeStep(1, "烧茄子", "下茄子翻炒", "", 90))
        )
        val shrimpDish = Recipe(
            id = "bad_shrimp",
            title = "清炒虾仁",
            summary = "鲜嫩",
            cookMinutes = 8,
            difficulty = "简单",
            matchedIngredients = listOf("虾仁"),
            steps = listOf(RecipeStep(1, "快炒", "炒虾仁", "", 60))
        )
        val out = SafetyFilter.filterAndScore(
            listOf(eggplantDish, shrimpDish),
            profile,
            availableIngredients = listOf(IngredientInput("茄子", "2根"))
        )
        assertEquals(1, out.size)
        assertEquals("ok_eggplant", out[0].id)
        assertEquals(50, out[0].matchPercent)
        assertEquals(listOf("葱花"), out[0].substitutions.map { it.substitute })
    }

    @Test
    fun endpointValidatorEnforcesHttpsAndPrivateSubnets() {
        assertEquals("http://127.0.0.1:18790/", EndpointValidator.parseAndValidateLocalBackend("http://127.0.0.1:18790").toString())
        assertEquals("http://192.168.31.8:18790/", EndpointValidator.parseAndValidateLocalBackend("http://192.168.31.8:18790").toString())
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateLocalBackend("http://example.com:18790")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateDirectApi("http://api.openai.com/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateDirectApi("https://user:pass@api.openai.com/v1")
        }
    }

    @Test
    fun recipeNormalizerDeduplicatesIdsAndSequentialProfileMutationsKeepAllergens() {
        val dup1 = Recipe(
            id = "same",
            title = "菜1",
            summary = "",
            cookMinutes = 10,
            difficulty = "简单",
            steps = listOf(
                RecipeStep(1, "A", "步骤A", "", -5),
                RecipeStep(1, "B", "步骤B", "", 30)
            )
        )
        val dup2 = dup1.copy(title = "菜2")
        val norm = RecipeNormalizer.normalizeRecipes(listOf(dup1, dup2))
        assertEquals(2, norm.size)
        assertTrue(norm[0].id != norm[1].id)
        assertTrue(norm[0].steps[0].id != norm[0].steps[1].id)
        assertEquals(null, norm[0].steps[0].timerSeconds)
        assertEquals(30, norm[0].steps[1].timerSeconds)

        // 连续勾选两个过敏原 + 忽略大小写去重
        var allergens = emptyList<String>()
        allergens = ProfileMutations.toggleCaseInsensitive(allergens, "花生")
        allergens = ProfileMutations.toggleCaseInsensitive(allergens, "牛奶")
        allergens = ProfileMutations.addCaseInsensitive(allergens, "milk")
        allergens = ProfileMutations.addCaseInsensitive(allergens, "MILK")
        assertEquals(listOf("花生", "牛奶", "milk"), allergens)

        val cfg = ConnectionConfig(lanToken = "tok_secret_1", directApiKey = "sk_secret_2")
        assertFalse(cfg.toString().contains("tok_secret_1"))
        assertFalse(cfg.toString().contains("sk_secret_2"))
    }
}
