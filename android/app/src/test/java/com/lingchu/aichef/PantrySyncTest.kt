package com.lingchu.aichef

import com.lingchu.aichef.data.*
import org.junit.Assert.*
import org.junit.Test

class PantrySyncTest {
    @Test fun threeConsecutiveChecksStayInPlaceThroughTransferAndUndo() {
        val names = listOf("鸡蛋", "牛奶", "土豆", "香菇", "鸡胸肉", "黄瓜")
        var list = names.map { ShoppingItem(it, it) }
        for (index in 2..4) {
            list = ShoppingListMutations.toggleChecked(list, list[index].id)
            assertEquals(names, list.map { it.name })
        }
        val change = PurchasedTransfer.plan(emptyList(), list, list)
        assertEquals(names.subList(2, 5), change.added.map { it.name })
        assertEquals(list, change.restoreList(list.filterNot { it.checked }))
    }

    private fun row(name: String) = PersistedIngredient("id-$name", name)
    private val first = listOf("鸡蛋", "西红柿", "土豆").map(::row)
    private val share = SharedIngredients.parse("小葱、黄瓜、茄子")
    private val imported = share.addToBasket(first)

    @Test fun oldWindowAddingChickenAfterShareDoesNotLoseAnyOfSevenIngredients() {
        val edited = PantryChange(first, first + row("鸡胸肉")).applyTo(imported)
        assertEquals(listOf("鸡蛋", "西红柿", "土豆", "小葱", "黄瓜", "茄子", "鸡胸肉"), edited.map { it.name })
        assertEquals(edited, share.addToBasket(edited))
        assertEquals(edited, PantryChange(first, first + row("黄瓜")).applyTo(edited))
        assertEquals(edited, PantryChange(first, first + row("番茄")).applyTo(edited))
    }

    @Test fun oldWindowCannotResurrectDeletedRowsOrRemoveUnseenImports() {
        val stored = imported.drop(1)
        val omitted = first.map { it.copy(omitted = true) }
        val result = PantryChange(first, omitted).applyTo(stored)
        assertEquals(omitted.drop(1) + imported.drop(3), result)
        assertEquals(imported.drop(3), PantryChange(first, emptyList()).applyTo(stored))
        val renamed = listOf(first.first().copy(name = "豆腐")) + stored
        assertEquals(renamed, PantryChange(first, first.drop(1)).applyTo(renamed))
    }

    @Test fun aConcurrentAliasImportCannotTurnARenameIntoDuplicates() {
        val row = row("黄瓜")
        val stored = listOf(row, row("西红柿"))
        val rename = PantryChange(listOf(row), listOf(row.copy(name = "番茄")))
        assertEquals(stored, rename.applyTo(stored))
        assertEquals(listOf("番茄"), rename.applyTo(listOf(row)).map { it.name })
    }

    @Test fun observerAndOutOfOrderAcknowledgementsKeepFastEditsAndIncomingRows() {
        val view = PantryProjection()
        val egg = view.enqueue(first.take(1))
        val tomato = view.enqueue(first.take(2))
        val external = imported.drop(3)
        assertEquals(external + first.take(2), view.accept(PantrySnapshot(3, external)))
        val latest = PantrySnapshot(5, external + first.take(2))
        view.accept(latest)
        view.accept(PantrySnapshot(4, external + first.take(1)), egg)
        assertEquals(latest.rows, view.accept(latest, tomato))
        assertEquals(latest.rows, view.accept(PantrySnapshot(2, emptyList())))
        assertTrue(view.accept(PantrySnapshot(6, emptyList())).isEmpty())
    }

    @Test fun failedEditAndUndoOnlyRollBackTheirOwnRows() {
        val view = PantryProjection()
        view.accept(PantrySnapshot(1, imported))
        val edit = view.enqueue(imported + row("牛肉"))
        assertEquals(imported, view.accept(null, edit))
        val list = listOf(ShoppingItem("1", "鸡胸肉", checked = true), ShoppingItem("2", "土豆", checked = true))
        val transfer = PurchasedTransfer.plan(imported, list, list)
        val later = transfer.addTo(imported) + row("胡萝卜")
        assertEquals(imported + row("胡萝卜"), transfer.undoBasket(later))
        assertEquals(list, transfer.restoreList(emptyList()))
    }
}
