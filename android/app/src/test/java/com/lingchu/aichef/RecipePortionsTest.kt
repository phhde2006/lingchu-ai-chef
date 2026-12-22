package com.lingchu.aichef

import com.lingchu.aichef.data.*
import com.lingchu.aichef.ui.EditableIngredient
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RecipePortionsTest {
    private companion object {
        val format = Json { ignoreUnknownKeys = true }
        val home by lazy {
            format.decodeFromString<List<Recipe>>(File("src/main/assets/home-recipes.json").readText())
        }
    }

    @Test fun everyHomeRecipeShowsAYieldAndAtLeastOneMainWeight() {
        val rows = home.map { recipe ->
            val info = RecipePortions.forRecipe(recipe)
            assertTrue(recipe.title, "人份" in info.heading || "一锅" in info.heading)
            assertFalse(recipe.title, "人份" in info.description)
            val main = recipe.matchedIngredients.filterNot(recipe::isSeasoning)
            val labels = main.map(info::ingredient)
            assertTrue(recipe.title, labels.any { Regex("""\d+千?克""").containsMatchIn(it) })
            assertTrue(recipe.title, labels.none { it.contains("约约") })
            listOf(recipe.id, recipe.title, info.heading, labels.joinToString("、")).joinToString("\t")
        }
        File("build/reports/portion-guide.tsv").apply {
            requireNotNull(parentFile).mkdirs()
            writeText(rows.joinToString("\n") + "\n")
        }
    }

    @Test fun unitsAreHouseholdExamplesAndNeverChangeShoppingOrMatching() {
        val dish = home.single { it.title == "西红柿炒鸡蛋" }
        val missing = MealRules.reconcile(dish, setOf("鸡蛋"))
        val info = RecipePortions.forRecipe(missing)
        assertEquals("约2人份 · 用量参考", info.heading)
        assertEquals("酸甜多汁", info.description)
        assertEquals("西红柿 2个（约300克）", info.ingredient(missing.missingIngredients.single()))
        assertEquals("鸡蛋 3个（约150克）", info.ingredient("鸡蛋 3个"))
        assertEquals("鸡胸肉 约200克", info.ingredient("鸡胸肉 200克"))
        assertEquals("鸡胸肉 约200克", info.ingredient("鸡胸肉 约200克"))
        assertEquals("扇贝 4-5个", info.ingredient("扇贝 4-5个"))
        assertEquals("盐 少许", info.ingredient("盐 少许"))
        assertEquals("洋葱 半个（约100克）", info.ingredient("洋葱 0.5个"))
        val cart = ShoppingListMutations.mergeItems(emptyList(), missing.missingIngredients, dish.title)
        assertEquals("西红柿 2个", cart.first.single().name)
        for (name in listOf("西红柿", "番茄", "西红柿 1克")) {
            val basket = listOf(name, "鸡蛋").mapTo(hashSetOf(), SafetyFilter::cleanIngredientKey)
            val ready = MealRules.reconcile(dish, basket)
            assertEquals(100, ready.matchPercent)
            assertTrue(ready.missingIngredients.isEmpty())
        }
        assertEquals("约1人份 · 用量参考", RecipePortions.forRecipe(home.single { it.title == "太阳蛋" }).heading)
    }

    @Test fun estimatesFollowLocalFavoritesWithoutRewritingOtherRecipes() {
        val base = home.single { it.title == "清炒佛手瓜" }
        val local = base.copy(ragSource = "离线家庭改编 #" + base.id)
        val saved = RecipeFavoritesMutations.toggleFavorite(emptyList(), local).single()
        val hint = RecipePortions.forRecipe(saved)
        assertEquals("约2人份 · 用量参考", hint.heading)
        assertEquals("佛手瓜 1个（约300克）", hint.ingredient("佛手瓜"))
        assertEquals("佛手瓜 约150克", hint.ingredient("佛手瓜 150克"))
        val other = RecipePortions.forRecipe(local.copy(ragSource = "AI 生成 · 同菜参考 #" + base.id,
            summary = "约3人份 · 清香"))
        assertEquals("佛手瓜", other.ingredient("佛手瓜"))
        assertEquals("约3人份 · 用量参考", other.heading)
        val unknown = RecipePortions.forRecipe(base.copy(id = "unrelated", summary = "清香"))
        assertEquals("用量参考", unknown.heading)
        assertEquals("佛手瓜", unknown.ingredient("佛手瓜"))
        assertEquals("一锅用量 · 分次取用", RecipePortions.forRecipe(home.single { it.title == "冰糖金桔酱" }).heading)
        val bread = RecipePortions.forRecipe(home.single { it.title == "香葱肉松面包" })
        assertEquals("高筋面粉 211克", bread.ingredient("高筋面粉 211克"))
    }

    @Test fun oldAmountIsKeptLocallyAndNotSentToEitherGateway() {
        val item = EditableIngredient(name = "西红柿", amount = "1g", category = "蔬菜", needsReview = true)
        val corrected = item.renamed("西红柿")
        assertEquals("1g", corrected.amount)
        assertEquals("蔬菜", corrected.category)
        assertFalse(corrected.needsReview)
        assertEquals(IngredientInput("西红柿"), corrected.forRecommendation())
        val changed = item.renamed("鸡蛋")
        assertEquals("", changed.amount)
        assertEquals("手动", changed.category)
        assertEquals(IngredientInput("鸡蛋"), changed.forRecommendation())
    }
}
