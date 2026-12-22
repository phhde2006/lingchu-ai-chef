package com.lingchu.aichef

import com.lingchu.aichef.data.*
import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

/** Local, repeatable comparison using the real UI defaults and packaged files. No API calls. */
class KitchenCoverageTest {
    @Test fun replayPantryAndHomeBaskets() {
        val json = Json { ignoreUnknownKeys = true }
        val kb = json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText())
        val home = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        val engine = RecipeRagEngine(kb.recipes, home)
        assertEquals(kb.count, engine.size)
        assertEquals(home.size, engine.homeCount)
        val profile = UserProfile()
        val favorites = PantryCatalog.favorites.map { it.name }
        val report = File("build/reports/kitchen-coverage.tsv")
        report.parentFile?.mkdirs()
        report.bufferedWriter().use { out ->
            fun replay(names: List<String>, mode: MealComboMode, kind: String) {
                val basket = names.map { IngredientInput(it) }
                val hits = engine.retrieveForRecommend(basket, profile, mode, topK = 3)
                val refs = hits.joinToString(",") { it.recipe.id + "/" + it.matchedIngredients.size + "/" + it.missingCoreIngredients.size }
                val local = if (mode == MealComboMode.SINGLE) engine.homeMeals(basket, profile, mode).take(3) else emptyList()
                assertTrue(local.all { it.primaryCount in 1..names.size })
                assertTrue(local.zipWithNext().all { (a, b) -> a.matchPercent >= b.matchPercent })
                val cards = local.joinToString(",") { it.id + "/" + it.primaryCount }
                out.appendLine(listOf(kind, names.joinToString("+"), mode.label, refs, cards).joinToString("\t"))
            }
            for (mask in 1 until (1 shl favorites.size)) {
                if (Integer.bitCount(mask) > 3) continue
                val names = favorites.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
                for (mode in MealComboMode.entries) replay(names, mode, "basket")
            }
            for (food in PantryCatalog.foods) replay(listOf(food.name), MealComboMode.SINGLE, "pantry")
        }
        assertEquals(175 * 5 + PantryCatalog.foods.size, report.readLines().size)
    }

    @Test fun amountsNeverBlockARecipeOrTriggerShopping() {
        val json = Json { ignoreUnknownKeys = true }
        val kb = json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText())
        val home = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        val engine = RecipeRagEngine(kb.recipes, home)
        val profile = UserProfile()
        val mode = MealComboMode.SINGLE
        val pepper = IngredientInput("青椒", "1个")
        val basket = listOf(pepper, IngredientInput("鸡胸肉"))
        val refs = engine.retrieveForRecommend(basket, profile, mode)
        val cards = engine.homeMeals(basket, profile, mode)
        assertTrue(cards.any { it.title == "青椒鸡丁" && it.matchPercent == 100 })
        for (amount in listOf("少许", "80克", "500克")) {
            val adjusted = listOf(pepper, IngredientInput("鸡胸肉", amount))
            assertEquals(refs, engine.retrieveForRecommend(adjusted, profile, mode))
            assertEquals(cards, engine.homeMeals(adjusted, profile, mode))
            assertTrue(cards.single { it.title == "青椒鸡丁" }.missingIngredients.isEmpty())
        }
        val chicken = home.single { it.title == "青椒鸡丁" }
        val missing = MealRules.reconcile(chicken, setOf("青椒"))
        assertEquals(listOf("鸡胸肉"), missing.missingIngredients.map(SafetyFilter::cleanIngredientKey))
    }

    @Test fun sharedNamesAreConservative() {
        val stream = requireNotNull(javaClass.getResourceAsStream("/kitchen-names.json"))
        val cases = Json.parseToJsonElement(stream.bufferedReader().use { it.readText() }).jsonObject
        for (row in cases.getValue("keys").jsonArray) {
            val (raw, expected) = row.jsonArray.map { it.jsonPrimitive.content }
            assertEquals(raw, expected, SafetyFilter.cleanIngredientKey(raw))
        }
        for (row in cases.getValue("different").jsonArray) {
            val (x, y) = row.jsonArray.map { SafetyFilter.cleanIngredientKey(it.jsonPrimitive.content) }
            assertNotEquals(row.toString(), x, y)
        }
        assertEquals("鸡胸肉", PantryCatalog.photoFor("新鲜鸡胸肉片 250g")?.name)
        assertEquals("青椒", PantryCatalog.search("两颗青椒").first().name)
        assertNotEquals(PantryCatalog.identity("土豆丝"), PantryCatalog.identity("土豆"))
    }

    @Test fun scanDoesNotInventFoodOrDropUncertainty() {
        val names = listOf("番茄", "西红柿 2个", "鸡蛋、青椒", "豆腐", "鸡肉或猪肉", "自制酱", "生抽", "老抽", " ")
        val result = PantryCatalog.cleanRecognized(names.mapIndexed { i, s -> RecognizedItem(s, "", i == 1) })
        assertEquals(listOf("番茄", "鸡蛋", "青椒", "豆腐", "鸡肉或猪肉", "自制酱", "生抽", "老抽"), result.map { it.name })
        assertEquals(List(6) { true } + listOf(false, false), result.map { it.needsReview })
        assertEquals(result, PantryCatalog.cleanRecognized(result))
    }

    @Test fun provenanceAndUnlistedFoods() {
        val json = Json { ignoreUnknownKeys = true }
        val refs = json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText())
        val home = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        val engine = RecipeRagEngine(refs.recipes, home)
        val basket = listOf(IngredientInput("鸡蛋"), IngredientInput("青椒丝"))
        val p = UserProfile()
        val egg = engine.homeMeals(basket, p, MealComboMode.SINGLE).first()
        assertEquals("青椒炒鸡蛋", egg.title)
        assertTrue(egg.ragSource.contains("家庭改编"))
        assertTrue(engine.sourceUrl(egg.ragSource)!!.startsWith("https://github.com/Gar-b-age/CookLikeHOC/blob/"))
        val meat = home.first { it.title == "洋葱鸡胸肉" }
        val missing = MealRules.reconcile(meat, setOf("鸡肉", "洋葱"))
        assertEquals(listOf("鸡胸肉"), missing.missingIngredients.map(SafetyFilter::cleanIngredientKey))
        assertFalse(SafetyFilter.isRecipeSafeForProfile(meat, p.copy(excludedFoods = listOf("鸡肉"))))
        assertTrue(engine.homeMeals(basket, p.copy(allergens = listOf("鸡蛋")), MealComboMode.SINGLE)
            .none { it.id == egg.id })
        val chicken = engine.homeMeals(listOf(IngredientInput("洋葱"), IngredientInput("鸡胸肉")), p,
            MealComboMode.SINGLE).first()
        assertTrue(chicken.ragSource.contains("AI 原创"))
        assertNull(engine.sourceUrl(chicken.ragSource))
    }

    @Test fun batch03ValidatesTheActualOfflineRoute() {
        val json = Json { ignoreUnknownKeys = true }
        val kb = json.decodeFromString<RecipeKnowledgeBasePayload>(File("src/main/assets/recipes_kb.json").readText())
        val home = json.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        val engine = RecipeRagEngine(kb.recipes, home)
        val collected = home.filter { it.id.startsWith("r3_") }
        assertEquals(89, collected.size)
        val mode = MealComboMode.SINGLE
        val wide = UserProfile(maxMinutes = 240, equipment = emptyList())
        val report = File("build/reports/batch03.tsv")
        report.parentFile?.mkdirs()
        report.bufferedWriter().use { out ->
            for (food in PantryCatalog.foods) {
                val hits = engine.retrieveForRecommend(listOf(IngredientInput(food.name)), wide, mode, topK = 3)
                out.appendLine(food.name + "\t" + hits.joinToString(",") { it.recipe.id })
            }
        }
        for (r in collected) {
            val items = r.matchedIngredients.filterNot(r::isSeasoning)
                .map { IngredientInput(SafetyFilter.cleanIngredientKey(it), "少许") }
            val p = UserProfile(maxMinutes = r.cookMinutes, equipment = r.equipmentUsed)
            val found = engine.homeMeals(items, p, mode).singleOrNull { it.id == r.id }
            assertNotNull(r.title, found)
            val card = requireNotNull(found)
            assertEquals(r.title, 100, card.matchPercent)
            assertTrue(r.title, card.ragSource.contains("未试做"))
            assertTrue(r.title, engine.sourceUrl(card.ragSource)!!.matches(
                Regex("""https://www\.xiachufang\.com/recipe/[0-9]+/""")))
            // Check every edited recipe independently of the first-page limit.
            val single = RecipeRagEngine(kb.recipes.filter { it.id == r.id }, listOf(r))
            val partial = single.homeMeals(items.drop(1), p, mode)
            if (items.size == 1) assertTrue(r.title, partial.isEmpty()) else {
                assertEquals(r.title, listOf(items.first().name),
                    partial.single().missingIngredients.map(SafetyFilter::cleanIngredientKey))
            }
            for (limit in listOf(p.copy(maxMinutes = r.cookMinutes - 1),
                p.copy(equipment = listOf("空气炸锅")), p.copy(excludedFoods = listOf(items.first().name)))) {
                assertFalse(r.title, engine.homeMeals(items, limit, mode).any { it.id == r.id })
            }
        }
        val blocked = SafetyFilter.matcher(listOf("海鲜"))
        assertFalse(blocked("贝贝南瓜"))
        assertTrue(blocked("扇贝配贝贝南瓜"))
        assertTrue(blocked("青口"))
        assertTrue(SafetyFilter.matcher(listOf("小麦"))("谷朊粉"))
        assertTrue(SafetyFilter.matcher(listOf("坚果"))("松子"))
        assertEquals("蛤蜊", SafetyFilter.cleanIngredientKey("1盘花甲"))
        assertNotEquals(SafetyFilter.cleanIngredientKey("干鱿鱼"), SafetyFilter.cleanIngredientKey("鱿鱼"))
        val ref = kb.recipes.first { it.id.startsWith("r3_") }
        val forged = RecipeRagEngine(listOf(ref.copy(sourceUrl = "https://www.xiachufang.com.invalid/recipe/12/")))
        assertNull(forged.sourceUrl("测试 #" + ref.id))
    }

}
