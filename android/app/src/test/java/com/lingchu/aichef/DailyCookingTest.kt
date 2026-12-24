package com.lingchu.aichef

import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.MealRules
import com.lingchu.aichef.data.PersistedIngredient
import com.lingchu.aichef.data.PurchasedTransfer
import com.lingchu.aichef.data.ShoppingItem
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeStep
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.SavedTimer
import com.lingchu.aichef.data.timerLabel
import com.lingchu.aichef.ui.ConnectionConfigDraft
import com.lingchu.aichef.ui.CookedInventoryMutations
import com.lingchu.aichef.ui.HealthBadgeState
import com.lingchu.aichef.ui.EditableIngredient
import org.junit.Assert.assertEquals
import org.junit.Test

class DailyCookingTest {
    @Test fun finishingOnlySelectsMainIngredientsChosenForThisMeal() {
        val basket = listOf(
            EditableIngredient("tomato", "番茄"),
            EditableIngredient("eggs", "鸡蛋"),
            EditableIngredient("salt", "盐")
        )
        val recipe = Recipe("dish", "西红柿炒鸡蛋", "", 10, "简单",
            matchedIngredients = listOf("西红柿 2个", "鸡蛋 3个", "盐 2克"))

        // 今晚只选了番茄。菜谱提示缺鸡蛋，不能把留给下一餐的鸡蛋一并移走。
        val selected = setOf(SafetyFilter.cleanIngredientKey("番茄"))
        val tonight = MealRules.reconcile(recipe, selected)
        assertEquals(listOf("鸡蛋 3个"), tonight.missingIngredients)
        assertEquals(listOf("tomato"),
            CookedInventoryMutations.findUsedBasketIngredients(tonight, basket).map { it.id })
        val none = MealRules.reconcile(recipe, emptySet())
        assertEquals(emptyList<EditableIngredient>(),
            CookedInventoryMutations.findUsedBasketIngredients(none, basket))
    }

    @Test fun finishOnlyClosesTimersForTheCookedStepsEvenWhenRecipeIdsAreReused() {
        val dish = Recipe("recipe", "蒸蛋", "", 10, "简单", steps = listOf(RecipeStep(1, "蒸", "隔水蒸熟")))
        val timer = SavedTimer(dish, 1, 60, 60000, null, 1)
        assertEquals(true, timer.belongsTo(dish.copy(id = "favorite")))
        assertEquals(false, timer.belongsTo(dish.copy(title = "蒸鱼")))
        assertEquals(false, timer.belongsTo(dish.copy(steps = listOf(RecipeStep(1, "蒸", "小火慢蒸")))))
    }

    @Test fun reloadingASavedConnectionDoesNotClaimItsGoneOrVerified() {
        val saved = ConnectionConfigDraft(initialized = true, mode = ConnectionMode.DIRECT_API, directApiKey = "fixture")
        val ready = HealthBadgeState(connected = true, modelVerified = true)
        assertEquals("待验证", HealthBadgeState().labelFor(saved))
        assertEquals("未配置", HealthBadgeState().labelFor(saved.copy(directApiKey = "")))
        assertEquals("已就绪", ready.labelFor(saved))
        assertEquals("未保存", ready.labelFor(saved.copy(dirty = true)))
        assertEquals("读取失败", HealthBadgeState(storageError = true).labelFor(saved))
        assertEquals("未连接", HealthBadgeState(connected = false).labelFor(saved))
    }

    @Test fun collapsedTimerTitlesIdentifyTheirStepBeforeTheRecipe() {
        assertEquals("炒蛋 · 西红柿炒鸡蛋", timerLabel("西红柿炒鸡蛋", "炒蛋"))
        assertEquals("合炒 · 西红柿炒鸡蛋", timerLabel("西红柿炒鸡蛋", "合炒"))
        assertEquals("蒸蛋", timerLabel("蒸蛋", "  "))
    }

    private val eggs = ShoppingItem("eggs", "鸡蛋 3个", listOf("蒸蛋"), checked = true)
    private val tomato = ShoppingItem("tomato", "西红柿 2个", checked = true)
    private val unbought = ShoppingItem("greens", "青菜")

    @Test fun transferOnlyMovesItemsStillCheckedFromTheDisplayedBatch() {
        val basket = listOf(PersistedIngredient("old", "番茄", omitted = true))
        val displayed = listOf(eggs, tomato, unbought)
        val stored = listOf(eggs, tomato, unbought.copy(checked = true))
        val change = PurchasedTransfer.plan(basket, stored, displayed)
        assertEquals(listOf(eggs, tomato), change.purchased)
        assertEquals(listOf("番茄", "鸡蛋"), change.addTo(basket).map { it.name })
        assertEquals(basket, change.undoBasket(change.addTo(basket)))
        assertEquals(listOf(unbought, eggs, tomato), change.restoreList(listOf(unbought)))
        assertEquals(emptyList<ShoppingItem>(),
            PurchasedTransfer.plan(basket, listOf(eggs.copy(checked = false)), displayed).purchased)
        assertEquals(emptyList<ShoppingItem>(), PurchasedTransfer.plan(basket, emptyList(), displayed).purchased)
    }

    @Test fun undoProtectsLaterEditsAndReaddedShoppingRows() {
        val transfer = PurchasedTransfer.plan(emptyList(), listOf(eggs, tomato), listOf(eggs, tomato))
        val edited = transfer.added.first().copy(name = "鸭蛋")
        val kept = transfer.added.last().copy(omitted = true)
        assertEquals(listOf(edited, kept), transfer.undoBasket(listOf(edited, kept)))
        val again = ShoppingItem("new", "番茄 5个")
        assertEquals(listOf(again, eggs), transfer.restoreList(listOf(again)))
        assertEquals(null, transfer.restoreList(listOf(unbought), maxItems = 2))
        assertEquals(transfer.added, transfer.addTo(transfer.added))
    }
}
