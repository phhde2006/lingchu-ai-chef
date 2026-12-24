package com.lingchu.aichef

import com.lingchu.aichef.data.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class QualityRegressionTest {
    private val dish = Recipe("r1", "土豆烧牛肉", "", 12, "简单",
        matchedIngredients = listOf("土豆", "牛肉"), steps = listOf(RecipeStep(1, "烧制", "加热")))
    private val pantry = listOf(IngredientInput("土豆"))
    private val profile = UserProfile(allergens = listOf("海鲜", "鸡蛋"), excludedFoods = listOf("香菜"))

    @Test fun inventoryAndAliases() {
        val out = SafetyFilter.filterAndScore(listOf(dish), profile, pantry).single()
        assertEquals(listOf("牛肉"), out.missingIngredients)
        assertEquals(listOf("土豆"), out.matchedIngredients)
        assertEquals(50, out.matchPercent)
        val other = dish.copy(matchedIngredients = listOf("葱", "洋葱"), missingIngredients = listOf("番茄 2个", "葱"))
        val verified = SafetyFilter.filterAndScore(listOf(other), profile,
            listOf(IngredientInput("葱"), IngredientInput("西红柿"))).single()
        assertEquals(listOf("洋葱"), verified.missingIngredients)
        assertEquals(listOf("葱", "番茄 2个"), verified.matchedIngredients)
    }

    @Test fun restrictionChangesApplyToSavedRecipes() {
        val old = dish.copy(title = "拌菜", missingIngredients = listOf("虾仁"))
        val favorite = RecipeFavoritesMutations.toggleFavorite(emptyList(), old).single()
        assertEquals(listOf("海鲜"), RecipeFavoritesMutations.findConflictingRestrictions(favorite, profile))
        assertFalse(SafetyFilter.isRecipeSafeForProfile(favorite, profile))
        assertFalse(SafetyFilter.isRecipeSafeForProfile(dish.copy(matchedIngredients = listOf("蛋液")), profile))
        assertFalse(SafetyFilter.isRecipeSafeForProfile(dish.copy(substitutions = listOf(Substitution("葱", "芫荽"))), profile))
    }

    @Test fun timerAndGeneratedIds() {
        val s = RecipeStep(1, "煮面", "水开后煮面 8 分钟", timerSeconds = 480)
        assertEquals(480, RecipeNormalizer.sanitizeStepTimer(s, 12))
        assertEquals(720, RecipeNormalizer.sanitizeStepTimer(s.copy(instruction = "清蒸12分钟", timerSeconds = 720), 18))
        val list = RecipeNormalizer.normalizeRecipes(listOf(dish, dish, dish.copy(id = "r1_2"), dish.copy(id = "")))
        assertEquals(4, list.map { it.id }.distinct().size)
    }

    @Test fun coverageExclusionsAndLimits() {
        val raw = (0..3).map { n -> dish.copy(id = n.toString(), title = "菜$n",
            matchedIngredients = listOf("土豆"), missingIngredients = listOf("牛肉", "青椒", "洋葱").take(n)) }
        val accepted = SafetyFilter.filterAndScore(raw, profile, pantry)
        assertEquals(listOf("菜0", "菜1", "菜2"), accepted.map { it.title })
        val more = SafetyFilter.filterAndScore(raw, profile, pantry, excludeTitles = listOf("菜1"))
        assertEquals(listOf(100, 33, 25), more.map { it.matchPercent })
        assertEquals(listOf("牛肉", "青椒", "洋葱"), more.last().missingIngredients)
        for (size in listOf(20, 21, 24)) {
            val result = RecommendationLimits.exclusions(listOf("旧菜"), (1..size).map { "菜$it" })
            assertEquals(20, result.size)
            assertEquals("菜$size", result.last())
        }
    }

    @Test fun outputCheckedBeforeDisplay() = runBlocking {
        val chunks = flowOf(StreamEvent.Delta("先备菜。加虾"), StreamEvent.Delta("仁。再加香"),
            StreamEvent.Delta("菜"), StreamEvent.Done("test"))
        val checked = chunks.guardAnswers(profile).toList()
        assertEquals("先备菜。", (checked.first() as StreamEvent.Delta).text)
        assertFalse(checked.toString().contains("虾"))
        assertFalse(checked.toString().contains("香菜"))
        assertTrue(checked.last() is StreamEvent.Done)
        assertEquals(chunks.toList(), chunks.guardAnswers(UserProfile()).toList())
    }

    @Test fun answerLimitAndAnErrorAreTerminalForBothGateways() = runBlocking {
        val exact = StreamEvent.Delta("菜".repeat(16_000))
        val done = StreamEvent.Done("test")
        for (user in listOf(null, profile)) {
            assertEquals(listOf(exact, done), flowOf(exact, done).guardAnswers(user).toList())
            val long = flowOf(exact, StreamEvent.Delta("。"), done).guardAnswers(user)
            val first = long.toList()
            assertTrue(first.last() is StreamEvent.Error)
            assertTrue(first.none { it is StreamEvent.Done })
            assertEquals(first, long.toList())
            val error = StreamEvent.Error("中途断开")
            assertEquals(listOf(error), flowOf(error, done).guardAnswers(user).toList())
        }
    }

    @Test fun restoredRetryUsesLatestProfileAndOriginalStep() {
        val msgs = listOf(ChatMessage("1","user","旧问题"), ChatMessage("2","assistant","旧答案"),
            ChatMessage("3","user","新问题",contextStepId = 3), ChatMessage("4","assistant","",wasStopped = true))
        val interrupted = ChatPolicy.restore(msgs.dropLast(1) + ChatMessage("4", "assistant", ""))
        assertNotNull(interrupted.last().errorMessage)
        val saved = Json.encodeToJsonElement(msgs)
        val request = ChatPolicy.retry(Json.decodeFromJsonElement<List<ChatMessage>>(saved), dish, profile)!!
        assertEquals(3, request.stepId)
        assertEquals("新问题", request.question)
        assertEquals(listOf("旧问题", "旧答案"), request.history.map { it.content })
        assertEquals(profile, request.profile)
    }

    @Test fun lastDeltaAndFinishReason() {
        for (reason in listOf("length","stop")) {
            val frame = """{"choices":[{"delta":{"content":"末尾"},"finish_reason":"$reason"}]}"""
            val events = ResponsesProtocolParser.parseStreamEvents(null, frame)
            assertEquals(2, events.size)
            assertEquals(StreamEvent.Delta("末尾"), events[0])
            if (reason == "length") assertTrue(events.last() is StreamEvent.Error)
            else assertTrue(events.last() is StreamEvent.Done)
        }
    }

    @Test fun sharedContractFixture() {
        val json = Json { encodeDefaults = true }
        val fixture = javaClass.getResourceAsStream("/recommend.json")!!.bufferedReader().use {
            json.parseToJsonElement(it.readText()).jsonObject
        }
        val request = json.decodeFromJsonElement<RecommendRequest>(fixture.getValue("request"))
        assertEquals(fixture["request"], json.encodeToJsonElement(request))
        val response = json.decodeFromJsonElement<RecommendResponse>(fixture.getValue("response"))
        assertEquals(fixture["response"], json.encodeToJsonElement(response))
    }
}
