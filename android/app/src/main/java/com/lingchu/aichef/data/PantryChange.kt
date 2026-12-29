package com.lingchu.aichef.data

/** 每个窗口只提交它亲自编辑过的行。旧窗口看不到的分享、新购项不能被整篮覆盖。 */
internal class PantryChange(before: List<PersistedIngredient>, after: List<PersistedIngredient>) {
    private val original = before.associateBy { it.id }
    private val desired = after.associateBy { it.id }
    private val additions = after.filter { it.id !in original }

    fun applyTo(stored: List<PersistedIngredient>): List<PersistedIngredient> {
        val result = stored.mapNotNullTo(mutableListOf()) { row ->
            val old = original[row.id] ?: return@mapNotNullTo row
            val new = desired[row.id]
            // 若同一行在别处换了食材，旧页的删除、改名和勾选均已失效。
            if (row.name != old.name) return@mapNotNullTo row
            if (new == null) return@mapNotNullTo null
            val edited = if (old.name != new.name) {
                val key = PantryCatalog.identity(new.name)
                if (stored.any { it.id != row.id && PantryCatalog.identity(it.name) == key }) return@mapNotNullTo row
                new
            } else row
            edited.copy(omitted = if (old.omitted != new.omitted) new.omitted else row.omitted)
        }
        if (additions.isEmpty()) return result
        val names = result.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) }
        val ids = result.mapTo(hashSetOf()) { it.id }
        for (item in additions) {
            if (ids.add(item.id) && names.add(PantryCatalog.identity(item.name))) result.add(item)
        }
        return result
    }
}

internal data class PantrySnapshot(val revision: Long, val rows: List<PersistedIngredient>)

/** DataStore 回调与事务返回顺序不固定。叠加尚在排队的点击，避免快速连点时短暂回退。 */
internal class PantryProjection {
    private var stored = PantrySnapshot(-1, emptyList())
    private val pending = mutableListOf<PantryChange>()
    var visible: List<PersistedIngredient> = emptyList()
        private set

    fun enqueue(next: List<PersistedIngredient>): PantryChange {
        val change = PantryChange(visible, next)
        pending.add(change)
        visible = next
        return change
    }

    fun accept(snapshot: PantrySnapshot?, completed: PantryChange? = null): List<PersistedIngredient> {
        if (completed != null) pending.remove(completed)
        if (snapshot != null && snapshot.revision >= stored.revision) stored = snapshot
        visible = pending.fold(stored.rows) { rows, edit -> edit.applyTo(rows) }
        return visible
    }
}
