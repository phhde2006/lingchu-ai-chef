package com.lingchu.aichef

import com.lingchu.aichef.data.*
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CookingFlowTest {
    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val kb by lazy { json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText()) }
        val home by lazy { json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText()) }
        val engine by lazy { RecipeRagEngine(kb.recipes, home) }
    }

    private val pair = listOf(IngredientInput("西红柿"), IngredientInput("鸡胸肉"))
    private val quick = UserProfile(maxMinutes = 15)

    @Test fun showExactlyWhatIsUsedAndExplainOnlyTheTimeGap() {
        val fast = engine.homeMeals(pair, quick, MealComboMode.SINGLE).first()
        assertEquals("糖拌西红柿", fast.title)
        assertEquals(6, fast.cookMinutes)
        assertEquals("主料只用西红柿", fast.mainIngredientLabel())
        val option = requireNotNull(engine.extraTimeMeal(pair, quick))
        assertEquals("番茄鸡胸肉", option.recipe.title)
        assertEquals(3, option.minutes)
        assertTrue(option.recipe.missingIngredients.isEmpty())
        assertEquals("用到西红柿、鸡胸肉", option.recipe.mainIngredientLabel())
        assertEquals(15, quick.maxMinutes)
        assertEquals(option.recipe.title, engine.homeMeals(pair, UserProfile(), MealComboMode.SINGLE).first().title)
        assertNull(engine.extraTimeMeal(pair, UserProfile()))
    }

    @Test fun aTimeOnlyAlternativeCanStandAloneWhenNothingFitsTheLimit() {
        // 单菜样本隔离日后扩充的快手菜。放宽时间不能改变用户的原始上限。
        val inputs = listOf(IngredientInput("猪里脊"), IngredientInput("芹菜"))
        val dinner = home.first { it.title == "芹菜肉丝" }
        val onlyDinner = RecipeRagEngine(kb.recipes, listOf(dinner.copy(cookMinutes = 18)))
        assertTrue(onlyDinner.homeMeals(inputs, quick, MealComboMode.SINGLE).isEmpty())
        val extra = requireNotNull(onlyDinner.extraTimeMeal(inputs, quick))
        assertEquals("芹菜肉丝", extra.recipe.title)
        assertEquals(3, extra.minutes)
        assertTrue(extra.recipe.missingIngredients.isEmpty())
        assertEquals(15, quick.maxMinutes)
        assertNull(onlyDinner.extraTimeMeal(inputs, quick.copy(excludedFoods = listOf("芹菜"))))
    }

    @Test fun timeOfferCannotOverrideDietGearMissingIngredientsOrDismissals() {
        assertNull(engine.extraTimeMeal(pair, quick.copy(allergens = listOf("鸡胸肉"))))
        assertNull(engine.extraTimeMeal(pair, quick.copy(excludedFoods = listOf("西红柿"))))
        assertNull(engine.extraTimeMeal(pair, quick.copy(equipment = listOf("电饭煲"))))
        assertNull(engine.extraTimeMeal(pair, quick, listOf("番茄鸡胸肉")))
        assertNull(engine.extraTimeMeal(pair.take(1), quick))
        assertNull(engine.extraTimeMeal(pair + IngredientInput("草莓"), quick))
        assertNull(engine.extraTimeMeal(pair, quick.copy(maxMinutes = 10)))
        assertNull(engine.extraTimeMeal(listOf(IngredientInput("西红柿"), IngredientInput("番茄")), quick))
    }

    @Test fun progressSurvivesSerializationWithoutATimerAndCannotAttachToAnotherRecipe() {
        val dish = engine.homeMeals(listOf(IngredientInput("西红柿"), IngredientInput("鸡蛋")), quick,
            MealComboMode.SINGLE).first { it.title == "西红柿炒鸡蛋" }
        val saved = CookingProgress(dish, dish.steps[2].id)
        val restored = Json.decodeFromString<CookingProgress>(Json.encodeToString(saved)).validOrNull()
        assertEquals(saved, restored)
        assertEquals(2, restored!!.index)
        assertTrue(restored.belongsTo(dish.copy(id = "favorite")))
        assertFalse(restored.belongsTo(dish.copy(steps = dish.steps.reversed())))
        assertFalse(restored.belongsTo(dish.copy(title = "番茄汤")))
        val tip = requireNotNull(ChatPolicy.stepTip(dish, restored.stepId, quick))
        assertTrue(tip.contains("中火") && tip.contains("出汁"))
        assertNull(ChatPolicy.stepTip(dish, 999, quick))
        assertNull(ChatPolicy.stepTip(dish, restored.stepId, quick.copy(allergens = listOf("鸡蛋"))))
        assertNull(saved.copy(stepId = 999).validOrNull())
        assertNull(saved.copy(recipe = dish.copy(steps = emptyList())).validOrNull())
        val missing = MealRules.reconcile(dish, setOf(SafetyFilter.cleanIngredientKey("西红柿")))
        assertTrue(RecipePortions.forRecipe(missing).ingredient(missing.missingIngredients.single()).startsWith("鸡蛋 3个"))
        assertFalse(SafetyFilter.isRecipeSafeForProfile(dish, quick.copy(allergens = listOf("鸡蛋"))))
    }

    @Test fun searchCanShopFromEmptyAndOnlyAddsMissingIngredientsOnce() {
        fun find(input: List<IngredientInput>) = engine.dishSearch.find("胡萝卜炒鸡蛋", input, quick)
            .cards.first { it.title == "胡萝卜炒鸡蛋" }
        val empty = find(emptyList())
        val both = requireNotNull(ShoppingListMutations.addRecipeNeeds(emptyList(), listOf(empty)))
        assertEquals(2, both.size)
        assertTrue(both.any { it.name.startsWith("胡萝卜") })
        assertTrue(ShoppingListMutations.alreadyAdded(both, empty))
        assertNull(ShoppingListMutations.addRecipeNeeds(emptyList(), listOf(empty), maxItems = 1))
        val carrot = find(listOf(IngredientInput("胡萝卜")))
        val eggs = requireNotNull(ShoppingListMutations.addRecipeNeeds(emptyList(), listOf(carrot)))
        assertEquals("鸡蛋 3个", eggs.single().name)
        assertFalse(ShoppingListMutations.alreadyAdded(eggs, empty))
        assertEquals(eggs, ShoppingListMutations.addRecipeNeeds(eggs, listOf(carrot)))
        val checked = eggs.map { it.copy(checked = true) }
        assertEquals(checked, ShoppingListMutations.addRecipeNeeds(checked, listOf(carrot)))
        assertTrue(find(listOf(IngredientInput("胡萝卜"), IngredientInput("鸡蛋"))).missingIngredients.isEmpty())
    }

    @Test fun localMealRespectsTheRequestedRolesAndTimeLimit() {
        val (_, profile) = CustomNoteResolver.applyToProfile(UserProfile(), "15分钟内")
        val pair = listOf(IngredientInput("西红柿"), IngredientInput("鸡蛋"))
        val mode = MealComboMode.TWO_DISH_SOUP
        val dishes = engine.homeMeals(pair, profile, mode)
        assertEquals(15, profile.maxMinutes)
        assertTrue(dishes.all { it.cookMinutes <= 15 })
        assertTrue(dishes.any { it.title == "西红柿鸡蛋汤" })
        assertEquals("", MealRules.shortage(dishes, mode))
        val restricted = engine.homeMeals(pair, profile.copy(equipment = listOf("电饭煲")), mode)
        val ready = restricted.filter { it.missingIngredients.isEmpty() }
        assertTrue(MealRules.shortage(ready, mode).contains("两菜一汤"))
    }

    /** 按 12 月 25 日评审的样本复跑，不把当日的覆盖率写死成以后加菜时的约束。 */
    @Test fun replayDecisionReportBasketsWithRealOfflineRules() {
        val samples = listOf(
            "首页" to "鸡蛋 西红柿 土豆 鸡胸肉 嫩豆腐 青椒 洋葱 大蒜 五花肉 生菜",
            "对照" to "猪肉 黄瓜 胡萝卜 猪瘦肉 豆腐 茄子 白萝卜 小葱 猪里脊 芹菜"
        )
        val report = File("build/reports/meal-decision.tsv")
        report.parentFile?.mkdirs()
        report.bufferedWriter().use { out ->
            for ((group, raw) in samples) {
                val foods = raw.split(" ")
                for (i in foods.indices) for (j in i + 1 until foods.size) for (limit in listOf(15, 30)) {
                    val inputs = listOf(IngredientInput(foods[i]), IngredientInput(foods[j]))
                    val profile = UserProfile(maxMinutes = limit)
                    val extra = engine.extraTimeMeal(inputs, profile)
                    if (extra != null) {
                        assertTrue(extra.minutes in 1..5)
                        assertEquals(limit + extra.minutes, extra.recipe.cookMinutes)
                        assertTrue(extra.recipe.missingIngredients.isEmpty())
                        assertTrue(SafetyFilter.isRecipeSafeForProfile(extra.recipe, profile))
                    }
                    for (hour in listOf(8, 12, 18, 23)) {
                        val dishes = engine.homeMeals(inputs, profile, MealComboMode.SINGLE, localHour = hour)
                        assertTrue(dishes.all { it.cookMinutes <= limit && it.primaryCount > 0 })
                        val ready = dishes.count { it.missingIngredients.isEmpty() }
                        out.appendLine(listOf(group, foods[i], foods[j], limit, hour, dishes.size, ready,
                            dishes.firstOrNull()?.title.orEmpty(), extra?.recipe?.title.orEmpty()).joinToString("\t"))
                    }
                }
            }
        }
        assertEquals(720, report.readLines().size)
    }
}
