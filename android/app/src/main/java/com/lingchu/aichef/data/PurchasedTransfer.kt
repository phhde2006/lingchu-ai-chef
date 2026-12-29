package com.lingchu.aichef.data

import java.util.UUID

/** 保留入篮时的完整行，撤销时才能分辨原有食材和之后的修改。 */
internal data class PurchasedTransfer(
    val purchased: List<ShoppingItem>,
    val added: List<PersistedIngredient>,
    private val original: List<ShoppingItem>
) {
    companion object {
        fun plan(
            basket: List<PersistedIngredient>,
            stored: List<ShoppingItem>,
            displayed: List<ShoppingItem>
        ): PurchasedTransfer {
            val checked = displayed.filter { it.checked }.toSet()
            val purchased = stored.filter { it in checked }
            val seen = basket.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) }
            val added = purchased.mapNotNull {
                val item = ShoppingAmount.parse(it.name)
                if (item.name.isBlank() || !seen.add(item.key)) null
                else PersistedIngredient(UUID.randomUUID().toString(), item.name, category = "已购")
            }
            return PurchasedTransfer(purchased, added, stored)
        }
    }

    fun addTo(basket: List<PersistedIngredient>): List<PersistedIngredient> {
        val existing = basket.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) }
        return basket + added.filter { existing.add(PantryCatalog.identity(it.name)) }
    }

    fun undoBasket(basket: List<PersistedIngredient>) = basket - added.toSet()

    /** 同类同单位的后续补买优先。空间不够时整次保留，避免只恢复半张清单。 */
    fun restoreList(current: List<ShoppingItem>, maxItems: Int = 100): List<ShoppingItem>? {
        fun identity(item: ShoppingItem) = ShoppingAmount.parse(item.name).let { it.key to it.unit }
        val keys = current.mapTo(hashSetOf(), ::identity)
        val ids = current.mapTo(hashSetOf()) { it.id }
        val restore = purchased.filter { ids.add(it.id) && keys.add(identity(it)) }
        if (current.size + restore.size > maxItems && restore.isNotEmpty()) return null
        if (restore == purchased && current == original - purchased.toSet()) return original
        return current + restore
    }
}
