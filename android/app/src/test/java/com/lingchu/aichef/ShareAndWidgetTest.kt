package com.lingchu.aichef

import com.lingchu.aichef.data.PersistedIngredient
import com.lingchu.aichef.data.SharedIngredients
import com.lingchu.aichef.data.ShoppingItem
import com.lingchu.aichef.data.ShoppingListMutations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareAndWidgetTest {
    @Test fun plainTextKeepsShoppingQuantitiesButOnlyNamesGoInBasket() {
        val input = """
            西红柿炒鸡蛋（家庭版）
            主料：1. 西红柿 2个，2. 鸡蛋３个，番茄2个
            辅料：• 小葱、盐适量；2瓣大蒜
            做法：西红柿切块，另起锅
            生抽
        """.trimIndent()
        val parsed = SharedIngredients.parse(input)
        assertEquals(listOf("西红柿", "鸡蛋", "小葱", "盐", "大蒜"), parsed.rows.map { it.name })
        assertEquals(listOf("西红柿 2个", "鸡蛋3个", "小葱", "盐适量", "大蒜 2瓣"), parsed.rows.map { it.text })
        val old = PersistedIngredient("tomato", "番茄", omitted = true)
        val basket = parsed.addToBasket(listOf(old))
        assertEquals(old, basket.first())
        assertEquals(listOf("番茄", "鸡蛋", "小葱", "盐", "大蒜"), basket.map { it.name })
        assertEquals(basket, parsed.addToBasket(basket))
    }

    @Test fun importingTheAppsOwnListLeavesOutRecipeNamesAndPurchasedRows() {
        val list = listOf(ShoppingItem("id", "鸡蛋 3个", listOf("蒸蛋", "炒蛋")),
            ShoppingItem("other", "盐", checked = true))
        val parsed = SharedIngredients.parse(ShoppingListMutations.formatForShare(list))
        assertEquals(listOf("鸡蛋 3个"), parsed.rows.map { it.text })
        assertEquals(list, parsed.addToShopping(list))
        val bought = list.map { it.copy(checked = true) }
        assertEquals(list, parsed.addToShopping(bought))
        assertTrue(SharedIngredients.parse("【灵厨买菜清单】待买 0 项\n已备齐 2 项：盐、鸡蛋").rows.isEmpty())
    }

    @Test fun reviewIsBoundedAndDoesNotTreatLinksOrInstructionsAsFood() {
        assertTrue(SharedIngredients.parse("https://example.test/鸡蛋\n打入鸡蛋，炒至金黄。\n☑ 生抽\n- [x] 牛奶").rows.isEmpty())
        val safe = SharedIngredients.parse("□ 鸡蛋\n- [ ] 西红柿\n" + " ".repeat(4200) + "盐")
        assertTrue(safe.truncated)
        assertEquals(listOf("鸡蛋", "西红柿"), safe.rows.map { it.name })
        assertNull(safe.addToShopping(listOf(ShoppingItem("one", "辣椒")), maxItems = 2))
        val small = safe.copy(rows = safe.rows.take(1))
        assertEquals(listOf("鸡蛋"), small.addToShopping(emptyList())!!.map { it.name })
    }

    @Test fun sameUnitSharesDoNotDoubleQuantitiesAndExistingRowsArePreserved() {
        val parsed = SharedIngredients.parse("番茄 2个、番茄 1斤、鸡蛋")
        val existing = listOf(ShoppingItem("old", "西红柿 1个", listOf("拌番茄")))
        val updated = requireNotNull(parsed.addToShopping(existing))
        assertEquals(listOf("番茄 1斤", "鸡蛋", "西红柿 1个"), updated.map { it.name })
        assertEquals(existing.single(), updated.last())
        assertEquals(updated, parsed.addToShopping(updated))
    }

    @Test fun delayedWidgetClicksNeverToggleOrMarkAChangedRow() {
        val egg = ShoppingItem("egg", "鸡蛋2个")
        val other = ShoppingItem("milk", "牛奶")
        val rows = listOf(egg, other)
        fun mark(list: List<ShoppingItem>) = ShoppingListMutations.markPurchased(list, egg.id, egg.name)
        val marked = listOf(other, egg.copy(checked = true))
        assertEquals(marked, mark(rows))
        assertEquals(marked, mark(marked))
        val edited = listOf(egg.copy(name = "鸡蛋5个"), other)
        assertEquals(edited, mark(edited))
        assertEquals(listOf(other), mark(listOf(other)))
    }
}
