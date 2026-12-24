package com.lingchu.aichef

import com.lingchu.aichef.data.*
import com.lingchu.aichef.ui.ConnectionConfigDraft
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class KitchenRegressionTest {
    private val profile = UserProfile(maxMinutes = 30, equipment = listOf("炒锅"))
    private val egg = listOf(IngredientInput("鸡蛋"))
    private val basket = egg + IngredientInput("西红柿")
    private val tomato = Recipe("r1", "番茄炒蛋", "快炒", 10, "简单", listOf("炒锅"),
        matchedIngredients = listOf("番茄", "鸡蛋"),
        steps = listOf(RecipeStep(1, "翻炒", "加入番茄。")))

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private fun asset(name: String) = File("src/main/assets", name).readText()
        private val cards by lazy { json.decodeFromString<List<Recipe>>(asset("home-recipes.json")) }
        private val engine by lazy {
            RecipeRagEngine(json.decodeFromString<RecipeKnowledgeBasePayload>(asset("recipes_kb.json")).recipes, cards)
        }
    }

    @Test fun sharedRestrictionCasesApplyToRecipesAndSavedFavorites() {
        val cases = requireNotNull(javaClass.getResourceAsStream("/restrictions.json")).bufferedReader().use { it.readText() }
        for (case in Json.parseToJsonElement(cases).jsonArray) {
            val (raw, sample, expected) = case.jsonArray
            val term = raw.jsonPrimitive.content
            val text = sample.jsonPrimitive.content
            val banned = expected.jsonPrimitive.boolean
            val p = profile.copy(excludedFoods = listOf(term))
            val candidate = tomato.copy(title = text, matchedIngredients = listOf(text),
                steps = listOf(RecipeStep(1, "烹饪", "加热。")))
            assertEquals(case.toString(), banned, SafetyFilter.matcher(listOf(term))(text))
            assertEquals(case.toString(), banned, SafetyFilter.filterAndScore(listOf(candidate), p).isEmpty())
            assertEquals(case.toString(), !banned, SafetyFilter.isRecipeSafeForProfile(candidate, p))
        }
    }

    @Test fun splitAliasNeverAppearsInDisplayedAnswer() = runBlocking {
        val events = flowOf(StreamEvent.Delta("放入番"), StreamEvent.Delta("茄。"), StreamEvent.Done("ok"))
            .guardAnswers(profile.copy(allergens = listOf("西红柿"))).toList()
        val text = events.filterIsInstance<StreamEvent.Delta>().joinToString("") { it.text }
        assertTrue("隐藏" in text)
        assertFalse("番" in text || "茄" in text)
    }

    @Test fun completeTimeExpressionsCorrectOldSnapshotsAndNeverUseAnAmbiguousTail() {
        fun timer(text: String, raw: Int?) = RecipeNormalizer.sanitizeStepTimer(
            RecipeStep(1, "操作", text, timerSeconds = raw), 120)
        for ((value, seconds) in listOf("煮8分30秒" to 510, "炖1小时30分钟" to 5400, "煎制1分30秒" to 90,
            "蒸1分钟30秒" to 90, "煮8分钟" to 480, "蒸12分钟" to 720, "炖２小时 １０分钟" to 7800)) {
            assertEquals(value, seconds, timer(value, seconds))
            assertEquals(value, seconds, timer(value, 30))
        }
        for (ambiguous in listOf("煮8~10分钟", "炒1分，焖5分", "煮5分钟后焖30秒", "煮8至10分钟",
            "煎每面2分钟", "洗净切片", "炖1.5小时", "煮半小时", "煮1小时半", "蒸5分钟到8分钟")) {
            assertNull(ambiguous, timer(ambiguous, 30))
        }
    }

    @Test fun savedTimersKeepRealElapsedTimePauseAndDetectDeviceReboot() {
        val first = SavedTimer(tomato, 1, 510, 510_000L, 520_000L, 10)
        val reloaded = Json.decodeFromString<SavedTimer>(Json.encodeToString(first))
        assertEquals(470_000L, reloaded.left(50_000, 10))
        assertEquals(0L, reloaded.left(530_000, 10))
        assertFalse(reloaded.canResume(11))
        assertFalse(reloaded.copy(boot = -1).canResume(-1))
        assertEquals(510_000L, reloaded.left(530_000, 11))
        assertEquals(99L, reloaded.copy(remainingMs = 99, deadlineMs = null).left(529_000, 10))
        assertEquals(first.key, SavedTimer.keyFor(tomato.copy(id = "favorite"), 1))
        assertNotEquals(first.key, SavedTimer.keyFor(tomato.copy(title = "蒸蛋"), 1))
        assertNotEquals(first.key, SavedTimer.keyFor(tomato, 2))
    }

    @Test fun inventoryRecheckedInBothDirectionsAndStaplesDoNotInflateScores() {
        val beef = tomato.copy(title = "烤牛肉",
            matchedIngredients = listOf("牛肉", "盐", "生抽", "老抽", "白糖", "料酒", "食用油"),
            steps = listOf(RecipeStep(1, "烹饪", "加热。")))
        val inconsistent = tomato.copy(matchedIngredients = listOf("鸡蛋", "食用油"))
        val checked = SafetyFilter.filterAndScore(listOf(beef, inconsistent), profile, egg).single()
        assertEquals(50, checked.matchPercent)
        assertEquals(listOf("番茄"), checked.missingIngredients)
        val restored = SafetyFilter.filterAndScore(listOf(checked), profile, basket).single()
        assertTrue(restored.missingIngredients.isEmpty())
        assertEquals(100, restored.matchPercent)
        assertEquals(50, MealRules.reconcile(restored, setOf("鸡蛋")).matchPercent)
        assertEquals(0, MealRules.reconcile(restored, emptySet()).matchPercent)
        assertEquals(2, checked.primaryTotal)
    }

    @Test fun timeEquipmentAndRolesCannotBeOverruledByModel() {
        fun allowed(dish: Recipe) = MealRules.allowed(dish, profile, MealComboMode.QUICK_SOLO)
        assertTrue(allowed(tomato.copy(cookMinutes = 15)))
        assertFalse(allowed(tomato.copy(cookMinutes = 16)))
        assertFalse(allowed(tomato.copy(cookMinutes = 45, equipmentUsed = listOf("烤箱"))))
        assertFalse(allowed(tomato.copy(equipmentUsed = listOf("烤箱"))))
        assertFalse(allowed(tomato.copy(steps = listOf(RecipeStep(1, "烘烤", "放入烤箱。")))))
        val similar = listOf("蒸蛋", "煎蛋", "炒蛋").map { tomato.copy(title = it) }
        val veg = tomato.copy(title = "炒白菜", matchedIngredients = listOf("白菜"))
        assertTrue("素菜" in MealRules.shortage(similar, MealComboMode.MEAT_AND_VEG))
        assertTrue("汤" in MealRules.shortage(listOf(tomato), MealComboMode.TWO_DISH_SOUP))
        assertEquals("", MealRules.shortage(listOf(tomato, veg, tomato.copy(title = "蛋花汤")), MealComboMode.TWO_DISH_SOUP))
    }

    @Test fun shoppingAliasesKeepQuantitiesDimensionsAndManualRows() {
        val items = ShoppingListMutations.mergeItems(emptyList(), listOf("西红柿 2个", "番茄 1个", "番茄 100克")).first
        assertEquals(setOf("西红柿 3个", "番茄 100克"), items.map { it.name }.toSet())
        val extra = listOf("葱", "洋葱", "生抽", "老抽")
        assertEquals(6, ShoppingListMutations.mergeItems(items, extra).first.size)
        val first = ShoppingListMutations.mergeItems(items, listOf("番茄 1个"), "晚餐").first
        assertEquals(first, ShoppingListMutations.mergeItems(first, listOf("番茄 1个"), "晚餐").first)
        assertEquals("4个", ShoppingAmount.parse(first.single { it.name.endsWith("个") }.name).amount)
        assertNull(ShoppingAmount.parse("番茄 1~2个").value)
        assertEquals(items, ShoppingListMutations.mergeItems(items, listOf("豆角"), maxItems = 2).first)
    }

    @Test fun identicalRecallAndOptionalGarnishStillCheckedForRestrictions() {
        fun recall(name: String) = engine.retrieveForRecommend(listOf(IngredientInput(name)), profile,
            MealComboMode.SINGLE, topK = 500).map { it.recipe.id }
        assertTrue(recall("包菜").isNotEmpty())
        assertEquals(recall("包菜"), recall("卷心菜"))
        val dish = tomato.copy(matchedIngredients = listOf("包菜"), steps = listOf(RecipeStep(1, "炒菜", "加入包菜。")))
        assertTrue(MealRules.reconcile(dish, setOf(SafetyFilter.cleanIngredientKey("卷心菜"))).missingIngredients.isEmpty())
        val hits = engine.retrieveForRecommend(basket, profile, MealComboMode.SINGLE)
        assertEquals(setOf("htc_360", "htc_246"), hits.take(2).map { it.recipe.id }.toSet())
        assertEquals(hits[0].score, hits[1].score, 0.0)
        assertTrue(hits.take(2).all { it.missingCoreIngredients.isEmpty() })
        assertTrue("htc_360" in engine.modelSource(tomato, hits))
        assertEquals("AI 生成", engine.modelSource(tomato.copy(title = "创意炒蛋"), hits))
        assertEquals("AI 生成", engine.modelSource(tomato.copy(matchedIngredients = listOf("鸡蛋")), hits))
        assertTrue(engine.retrieveForRecommend(basket, profile.copy(excludedFoods = listOf("葱")),
            MealComboMode.SINGLE, topK = 500).none { it.recipe.id == "htc_360" })
    }

    @Test fun seasoningRolesHoldForEveryHomeCardAndExplicitStepGarnishes() {
        for (dish in cards) {
            val mains = dish.matchedIngredients.filterNot(dish::isSeasoning)
            val basket = mains.mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
            assertTrue(dish.title, basket.isNotEmpty())
            val checked = MealRules.reconcile(dish, basket)
            assertEquals(dish.title, 100, checked.matchPercent)
            assertEquals(dish.title, basket.size, checked.primaryTotal)
            assertEquals(dish.title, checked, MealRules.reconcile(dish,
                dish.matchedIngredients.mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)))
        }
        val recipe = tomato.copy(steps = listOf(RecipeStep(1, "调香", "加入蒜末，撒入葱花。")))
        val checked = MealRules.reconcile(recipe, setOf("番茄", "鸡蛋"))
        assertTrue(checked.matchedIngredients.containsAll(listOf("蒜末", "葱花")))
        assertEquals(2, checked.primaryTotal)
        assertTrue(checked.missingIngredients.isEmpty())
    }

    @Test fun seasoningsAreNeutralAcrossBasketsAndNeverOverrideRestrictions() {
        val seasonings = listOf("葱花 2克", "姜片 3片", "蒜末 1勺", "白胡椒粒", "韩式辣椒酱", "花生油")
        val old = tomato.copy(missingIngredients = seasonings + "洋葱")
        val checked = SafetyFilter.filterAndScore(listOf(old), profile, basket).single()
        val extra = seasonings.map { IngredientInput(it) }
        assertEquals(checked, SafetyFilter.filterAndScore(listOf(old), profile, basket + extra).single())
        assertEquals(67, checked.matchPercent)
        assertEquals(2, checked.primaryCount)
        assertEquals(3, checked.primaryTotal)
        assertEquals(listOf("洋葱"), checked.missingIngredients)
        assertTrue(checked.matchedIngredients.containsAll(seasonings))
        assertEquals(listOf("洋葱"), MealComboMutations.mergedMissingIngredients(listOf(old)))
        assertTrue(SafetyFilter.filterAndScore(listOf(old), profile, extra).isEmpty())
        for (term in listOf("大蒜", "葱", "姜", "花生")) {
            assertTrue(term, SafetyFilter.filterAndScore(listOf(old),
                profile.copy(excludedFoods = listOf(term)), basket).isEmpty())
        }
        for (name in listOf("洋葱", "蒜苗", "青蒜", "蒜苔", "蒜薹", "青椒", "球茎茴香", "吉利丁片", "酵母")) {
            assertFalse(name, old.isSeasoning(name))
        }
    }

    @Test fun homeCardsAndKnowledgeIgnoreAromaticsButGarlicAsTheDishRequiresGarlic() {
        val mode = MealComboMode.SINGLE
        val meat = listOf(IngredientInput("猪肉"), IngredientInput("青椒"))
        val garlic = listOf(IngredientInput("大蒜"))
        fun local(items: List<IngredientInput>) = engine.homeMeals(items, profile, mode)
        fun hits(items: List<IngredientInput>) = engine.retrieveForRecommend(items, profile, mode, topK = 610)
        val dish = local(meat).single { it.title == "辣椒炒肉" }
        assertEquals(2, dish.primaryTotal)
        assertEquals(100, dish.matchPercent)
        assertEquals(dish, local(meat + garlic).single { it.id == dish.id })
        assertEquals(hits(meat).single { it.recipe.id == dish.id },
            hits(meat + garlic).single { it.recipe.id == dish.id })
        assertEquals(50, MealRules.reconcile(dish, setOf("猪肉")).matchPercent)
        assertEquals(1, local(listOf(IngredientInput("西兰花"))).single { it.title == "蒜蓉西兰花" }.primaryTotal)
        assertTrue(local(emptyList()).isEmpty())
        assertTrue(local(listOf(IngredientInput("小葱"))).isEmpty())
        val panFried = local(garlic).single()
        assertEquals("香煎蒜瓣", panFried.title)
        assertEquals("大蒜", panFried.seasoningMain)
        assertEquals(listOf("蒜"), MealRules.reconcile(panFried, emptySet())
            .missingIngredients.map(SafetyFilter::cleanIngredientKey))
        assertEquals(listOf("香煎蒜瓣"), hits(garlic).map { it.recipe.title })
    }

    @Test fun localCardsShareOneRankedList() {
        assertEquals(374 + 147 + 89, engine.size)
        assertEquals(36 + 147 + 89, engine.homeCount)
        for (card in cards) {
            val keys = card.matchedIngredients.mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
            val check = MealRules.reconcile(card, keys)
            assertTrue(card.title + check.missingIngredients, check.missingIngredients.isEmpty())
            assertEquals(card.title, 100, check.matchPercent)
            assertTrue(card.steps.size >= 3 && card.steps.all { it.instruction.endsWith("。") })
        }
        val ready = engine.homeMeals(basket, profile, MealComboMode.SINGLE)
        val classic = ready.single { it.id == "htc_360" }
        assertTrue(classic.missingIngredients.isEmpty())
        assertTrue(ready.any { it.missingIngredients.isNotEmpty() })
        assertTrue(ready.zipWithNext().all { (first, next) -> first.matchPercent >= next.matchPercent })
        assertTrue(engine.sourceUrl(classic.ragSource)!!.contains("/dishes/"))
        assertNull(engine.sourceUrl("AI 生成"))
        val limited = engine.homeMeals(egg, profile, MealComboMode.SINGLE)
        val more = engine.homeMeals(egg, profile, MealComboMode.SINGLE, limited.map { it.title })
        assertTrue(more.none { it in limited })
        assertEquals(50, (limited + more).single { it.id == "htc_360" }.matchPercent)
        assertFalse(engine.homeMeals(basket, profile.copy(excludedFoods = listOf("西红柿")),
            MealComboMode.SINGLE).any { it.id == "htc_360" })
    }

    @Test fun recommendedMealsIncludeDishesMissingSeveralMains() {
        assertEquals(listOf("推荐菜品", "AI 定制"), com.lingchu.aichef.ui.MealRoute.entries.map { it.label })
        val pepper = listOf(IngredientInput("青椒"))
        val first = engine.homeMeals(pepper, profile, MealComboMode.SINGLE)
        val next = engine.homeMeals(pepper, profile, MealComboMode.SINGLE, first.map { it.title })
        val beef = (first + next).single { it.title == "黑椒牛柳" }
        assertEquals(33, beef.matchPercent)
        assertEquals(1, beef.primaryCount)
        assertEquals(3, beef.primaryTotal)
        assertEquals(listOf("牛肉", "洋葱"), beef.missingIngredients.map(SafetyFilter::bareName))
        val blocked = profile.copy(allergens = listOf("牛肉"))
        assertFalse(engine.homeMeals(pepper, blocked, MealComboMode.SINGLE, first.map { it.title })
            .any { it.id == beef.id })
    }

    @Test fun matchPercentageIsNotPenalizedTwiceForMissingItems() {
        val one = tomato.copy(title = "缺一", matchedIngredients = listOf("土豆"), missingIngredients = listOf("鸡蛋"))
        val two = tomato.copy(title = "缺二", matchedIngredients = listOf("土豆", "洋葱", "青椒"),
            missingIngredients = listOf("牛肉", "胡萝卜", "大蒜"))
        val full = tomato.copy(title = "齐全", matchedIngredients = listOf("土豆", "青椒"))
        val choices = listOf(one, two, full).map {
            MealRules.reconcile(it.copy(steps = listOf(RecipeStep(1, "炒", "加热。"))), setOf("土豆", "洋葱", "青椒"))
        }
        val sorted = MealRules.arrange(choices, MealComboMode.SINGLE)
        assertEquals(listOf(100, 60, 50), sorted.map { it.matchPercent })
        assertEquals(listOf("牛肉", "胡萝卜"), sorted[1].missingIngredients)
    }


    @Test fun configLoadFailureAndInterruptedWriteCannotMixCredentials() = runBlocking {
        val a = ConnectionConfig(directBaseUrl = "https://a.invalid", directApiKey = "example-a")
        val b = ConnectionConfig(directBaseUrl = "https://b.invalid", directApiKey = "example-b")
        var disk = a
        var readable = true
        var writable = false
        val storage = ConnectionSnapshots({ check(readable); disk }, { check(writable); yield(); disk = it })
        storage.initialize()
        assertTrue(runCatching { storage.save(b) }.isFailure)
        assertEquals(a, disk)
        assertEquals(a, storage.current.value)
        writable = true
        readable = false
        assertTrue(runCatching { storage.initialize() }.isFailure)
        assertNull(storage.current.value)
        assertTrue(runCatching { storage.save(b) }.isFailure)
        assertEquals(a, disk)
        readable = true
        storage.initialize()
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { storage.save(a) }
            launch(start = CoroutineStart.UNDISPATCHED) { storage.save(b) }
        }
        assertEquals(b, storage.current.value)
        assertEquals(b, disk)
        val draft = ConnectionConfigDraft(directBaseUrl = a.directBaseUrl, directApiKey = a.directApiKey, lanToken = "demo")
        assertEquals("", draft.edit(draft.copy(directBaseUrl = b.directBaseUrl)).directApiKey)
        assertEquals("", draft.edit(draft.copy(backendUrl = "https://c.invalid")).lanToken)
        assertFalse(a.toString().contains("example-a"))
    }

    @Test fun contextualQuestionsDoNotLeakIntoIndependentChat() {
        val dish = tomato.copy(steps = listOf(RecipeStep(1, "翻炒", "翻炒", timerSeconds = 90)))
        val questions = ChatPolicy.questions(dish, 1)
        assertTrue(questions.any { "翻炒" in it } && questions.any { "计时" in it })
        assertTrue(ChatPolicy.questions(null, null).none { "翻炒" in it || "番茄" in it })
    }

    @Test fun fullGalleryDoesNotEvictAndZipDoesNotFollowOutsideFiles() {
        val folder = Files.createTempDirectory("gallery").toFile()
        val dir = File(folder, "photos").apply { mkdir() }
        val good = File(dir, "one.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val other = File(folder, "not-for-export.jpg").apply { writeText("must not leak") }
        try {
            val item = CookedDishRecord("id", tomato.title, tomato, good.absolutePath, chatSessionId = "private-session")
            val records = (1..60).map { item.copy(id = it.toString(), cookedAtMs = it.toLong()) }
            assertEquals(records, CookedDishMutations.addRecord(records, item))
            val out = ByteArrayOutputStream()
            assertEquals(1, DishArchive.write(listOf(item, item.copy(id = "outside", photoPath = other.absolutePath)), dir, out))
            ZipInputStream(out.toByteArray().inputStream()).use { zip ->
                assertEquals("photos/1.jpg", zip.nextEntry.name)
                assertArrayEquals(byteArrayOf(1, 2, 3), zip.readBytes())
                assertEquals("recipes.json", zip.nextEntry.name)
                val manifest = zip.readBytes().decodeToString()
                assertFalse(manifest.contains("private-session") || manifest.contains("not-for-export"))
                assertEquals(2, json.decodeFromString<List<CookedDishRecord>>(manifest).size)
                assertNull(zip.nextEntry)
            }
        } finally {
            good.delete()
            other.delete()
            dir.delete()
            folder.delete()
        }
    }

    @Test fun customRecipeRankAndRoleSelectionPreserveCommonOrder() {
        val fullBasket = listOf("鸡蛋", "西红柿", "排骨", "土豆").map(::IngredientInput)
        val hits = engine.retrieveForRecommend(fullBasket, profile, MealComboMode.SINGLE, topK = 6)

        val badBraised = tomato.copy(
            id = "bad",
            title = "红烧排骨",
            matchedIngredients = listOf("排骨"),
            missingIngredients = emptyList(),
            steps = listOf(RecipeStep(1, "焯水", "清水焯水捞出。"))
        )
        val normalDish = tomato.copy(
            id = "normal",
            title = "自创小炒土豆",
            matchedIngredients = listOf("土豆"),
            missingIngredients = listOf("牛肉", "青椒"),
            steps = listOf(RecipeStep(1, "炒制", "热油翻炒土豆。"))
        )
        val tomatoDish = tomato.copy(
            id = "ref",
            title = "番茄炒蛋",
            matchedIngredients = listOf("番茄", "鸡蛋"),
            missingIngredients = emptyList(),
            steps = listOf(RecipeStep(1, "翻炒", "热油翻炒鸡蛋与番茄。"))
        )

        val filtered = SafetyFilter.filterAndScore(
            listOf(badBraised, normalDish, tomatoDish),
            profile,
            fullBasket,
            MealComboMode.SINGLE,
            customReferences = hits
        )
        assertEquals(listOf("番茄炒蛋", "自创小炒土豆", "红烧排骨"), filtered.map { it.title })

        val arranged = MealRules.arrange(filtered, MealComboMode.SINGLE)
        assertEquals(listOf("番茄炒蛋", "红烧排骨", "自创小炒土豆"), arranged.map { it.title })

        val roleKept = MealRules.selectRoles(listOf(badBraised, normalDish, tomatoDish), MealComboMode.SINGLE)
        assertEquals(listOf("红烧排骨", "自创小炒土豆", "番茄炒蛋"), roleKept.map { it.title })
    }
}
