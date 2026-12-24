package com.lingchu.aichef

import com.lingchu.aichef.data.*
import com.lingchu.aichef.ui.DishSearchController
import com.lingchu.aichef.ui.SearchKitchen
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class DishSearchTest {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        private val rag by lazy {
            val kb = json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText())
            val cards = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
            RecipeRagEngine(kb.recipes, cards)
        }
    }

    private val profile = UserProfile()
    private val engine get() = rag.dishSearch
    private fun lookup(text: String) = engine.find(text, emptyList(), profile)
    private fun idea(main: String) = DishIdea("香辣$main", main, "干辣椒快炒", "香辣入味")
    private fun dish(main: String) = Recipe(
        "香辣$main", "香辣$main", "约2人份 · 家常", 18, "简单", listOf("炒锅"),
        matchPercent = 100, matchedIngredients = listOf("$main 300克", "大蒜", "干辣椒"),
        steps = listOf(RecipeStep(1, "炒香", "小火炒香干辣椒和大蒜", "闻到香味", 15, "小火"),
            RecipeStep(2, "翻炒", "放入$main 翻炒至熟", "翻匀", null, "中火")),
        ragSource = "虚构的来源"
    )

    @Test fun searchWithoutIngredientsVerifiesFlavorAndDoesNotChangeHomeMealRules() {
        val result = lookup("香辣")
        val names = result.cards.map { it.title }
        assertTrue(names.toString(), "干锅土豆片" in names.take(2))
        assertTrue(names.toString(), "蒜香辣炒蛤蜊" in names)
        assertFalse("蚝油生菜" in names)
        assertTrue(result.references.any { it.id == "htc_207" })
        assertEquals(names, lookup("xiangla").cards.map { it.title })
        assertTrue(names.isNotEmpty() && names.size == names.distinct().size)
        assertTrue(rag.homeMeals(emptyList(), profile, MealComboMode.SINGLE).isEmpty())
        assertTrue(lookup("红烧").cards.map { it.title }.containsAll(listOf("红烧冬瓜", "红烧豆腐")))
        assertTrue(lookup("凤爪").references.any { it.title == "香辣鸡爪煲" })
        assertTrue(lookup("番茄炒蛋").exactCard)
        assertTrue(lookup("ganguotudoupian").exactCard)
        assertTrue(lookup("干锅土豆片").let { engine.choose(it, listOf(idea("虾"))).isEmpty() })
    }

    @Test fun specifiedIngredientsAndProfileAreMandatory() {
        val ideas = listOf(idea("虾"), idea("大虾"), idea("排骨"), idea("鸡爪"), idea("鸡翅"))
        assertEquals(listOf("香辣虾", "香辣排骨", "香辣鸡爪"), engine.choose(lookup("香辣"), ideas).map { it.title })
        assertEquals(listOf(idea("排骨")), engine.choose(lookup("香辣排骨"), ideas))
        assertFalse(lookup("香辣排骨").cards.any { it.title.contains("汤") })
        val restricted = lookup("香辣，别放虾")
        assertFalse(engine.choose(restricted, ideas).any { "虾" in it.title })
        assertTrue(engine.find("香辣虾", emptyList(), profile.copy(allergens = listOf("虾"))).conflict)
        assertFalse(engine.find("香辣", emptyList(), profile.copy(allergens = listOf("土豆"))).cards.any { "土豆" in it.title })
        assertTrue(engine.find("红烧", emptyList(), profile.copy(maxMinutes = 1)).cards.isEmpty())
        assertTrue(lookup("口味不存在测试").cards.isEmpty())
    }

    @Test fun compoundSearchNeedsExplicitFlavorNotJustSeasoningOrOldTag() {
        val result = lookup("xianglapaigu")
        assertEquals("香辣排骨", result.request.query)
        assertFalse(result.references.any { it.title == "土豆炖排骨" })
        assertEquals(listOf(idea("排骨")), engine.choose(result,
            listOf(DishIdea("土豆炖排骨", "排骨", "干辣椒提香", "酱香微辣"), idea("排骨"))))
        assertTrue(lookup("香辣土豆").cards.any { it.title == "干锅土豆片" })
        assertEquals("香辣鸡翅", lookup("xianglajichi").request.query)
    }

    @Test fun batchValidatesDishIdentityIngredientsAndStepsOneByOne() {
        val selection = lookup("香辣，别放花生")
        val batch = DishGenerationRequest(selection.request, listOf(idea("虾"), idea("排骨")))
        val shrimp = dish("虾")
        val ribs = dish("排骨")
        val invalid = listOf(
            ribs.copy(id = "香辣虾"), ribs.copy(title = "糖醋排骨"),
            ribs.copy(matchedIngredients = listOf("土豆", "干辣椒")), ribs.copy(cookMinutes = 90),
            ribs.copy(steps = emptyList()), ribs.copy(steps = listOf(ribs.steps[1].copy(instruction = "淋花生油"))),
            ribs.copy(matchedIngredients = listOf("排骨"), steps = listOf(ribs.steps.last())),
            ribs.copy(substitutions = listOf(Substitution("油", "花生油", "少量")))
        )
        invalid.forEach { bad ->
            val card = engine.finish(rag, batch, listOf(bad, shrimp), null).single()
            assertEquals("香辣虾", card.title)
            assertEquals("AI 生成", card.ragSource)
            assertEquals(1, card.primaryTotal)
            assertEquals(0, card.matchPercent)
        }
        val selected = batch.copy(search = batch.search.copy(ingredients = listOf(IngredientInput("虾"))))
        val both = engine.finish(rag, selected, listOf(ribs, shrimp), null)
        assertEquals(listOf(100, 0), both.map { it.matchPercent })
        assertFalse(both.any { "蒜" in it.missingIngredients })
    }

    @Test fun directAndBackendUseStructuredTwoStageRequests() = runBlocking {
        val search = lookup("香辣").request
        for (suffix in listOf("responses", "chat/completions", "local")) {
            val cfg = ConnectionConfig(directBaseUrl = "http://127.0.0.1:4155/v1/$suffix", directApiKey = "fixture")
            val paths = mutableListOf<String>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val payload = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
                val isFirst = paths.isEmpty()
                paths += request.url.encodedPath
                assertTrue(payload.contains("香辣"))
                if (!isFirst) assertTrue(payload.contains("香辣虾"))
                if (!isFirst && suffix != "local") {
                    assertTrue(payload.contains(SafetyFilter.rules.recipeStepPrompt))
                }
                val row = if (isFirst) """{"ideas":[""" + json.encodeToString(idea("虾")) + "]}"
                    else json.encodeToString(DirectRecommendPayload(listOf(dish("虾"))))
                val quoted = json.encodeToString(row)
                val response = when (suffix) {
                    "responses" -> """{"output":[{"type":"message","content":[{"type":"output_text","text":$quoted}]}]}"""
                    "chat/completions" -> """{"choices":[{"message":{"content":$quoted}}]}"""
                    else -> row
                }
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                    .message("OK").body(response.toResponseBody()).build()
            }.build()
            try {
                val api: ChefGateway = if (suffix == "local") LocalBackendGateway(cfg, client)
                    else DirectResponsesGateway(cfg, client, rag)
                val ideas = api.suggestDishes(search)
                val card = api.generateDishes(DishGenerationRequest(search, ideas)).single()
                assertEquals("香辣虾", card.title)
                if (suffix == "local") assertEquals(listOf("/api/v1/recipes/search/ideas", "/api/v1/recipes/search/generate"), paths)
                else assertEquals(listOf("/v1/$suffix", "/v1/$suffix"), paths)
            } finally {
                client.dispatcher.executorService.shutdown()
                client.connectionPool.evictAll()
            }
        }
    }

    @Test fun typeLocallyCancelStaleResultsAndRetryJustOneCard() = runBlocking {
        val cfg = ConnectionConfig()
        val started = CompletableDeferred<Unit>()
        val batches = mutableListOf<List<String>>()
        var count = 0
        val api = object : ChefGateway by LocalBackendGateway(cfg) {
            override suspend fun suggestDishes(search: DishSearchRequest): List<DishIdea> {
                count++
                if (search.query == "红烧") {
                    started.complete(Unit)
                    awaitCancellation()
                }
                return listOf(idea("虾"), idea("排骨"), idea("大虾"))
            }
            override suspend fun generateDishes(request: DishGenerationRequest): List<Recipe> {
                batches.add(request.ideas.map { it.title })
                return listOf(dish(request.ideas.first().main))
            }
        }
        val controller = DishSearchController(this, { rag }, { SearchKitchen(profile, emptyList(), null, cfg) },
            { api }, { it.message.orEmpty() })
        suspend fun settle() = withTimeout(10_000) { controller.state.first { !it.busy } }
        controller.edit("红烧")
        val local = settle()
        assertTrue(local.local!!.cards.isNotEmpty())
        assertTrue(local.canSubmit)
        assertEquals(0, count)
        controller.submit()
        withTimeout(10_000) { started.await() }
        controller.submit()
        controller.edit("香辣")
        controller.submit()
        val result = settle()
        assertEquals(2, count)
        assertEquals(1, result.generated.size)
        assertFalse(result.canSubmit)
        controller.submit()
        assertEquals(result, controller.state.value)
        controller.complete(result.ideas.first())
        assertEquals(result, controller.state.value)
        controller.complete(result.ideas.last())
        assertEquals(2, settle().generated.size)
        assertEquals(listOf(listOf("香辣虾", "香辣排骨"), listOf("香辣排骨")), batches)
        controller.edit("干锅土豆片")
        controller.submit()
        val exact = settle()
        assertTrue(exact.local!!.exactCard)
        assertFalse(exact.canSubmit)
        controller.submit()
        assertEquals(exact, controller.state.value)
        controller.edit("香辣，不要香辣")
        assertFalse(settle().canSubmit)
        controller.toggleAi()
        controller.edit("香辣")
        controller.submit()
        assertFalse(settle().useAi)
        assertEquals(2, count)
        controller.edit("")
        assertNull(controller.state.value.local)
    }
}
