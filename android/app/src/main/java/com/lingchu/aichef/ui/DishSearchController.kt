package com.lingchu.aichef.ui

import com.lingchu.aichef.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SearchKitchen(
    val profile: UserProfile?, val basket: List<IngredientInput>,
    val taste: TastePreferenceSummary?, val config: ConnectionConfig?
)

internal data class DishSearchState(
    val text: String = "",
    val useAi: Boolean = true,
    val local: DishResults? = null,
    val searching: Boolean = false,
    val suggesting: Boolean = false,
    val ideas: List<DishIdea> = emptyList(),
    val pending: Set<String> = emptySet(),
    val generated: Map<String, Recipe> = emptyMap(),
    val message: String = "",
    val error: Boolean = false
) {
    val busy get() = searching || suggesting || pending.isNotEmpty()
    val emptyBasket get() = local?.request?.ingredients.isNullOrEmpty()

    // 输入期间始终先查本地。已有候选时只重试单道菜，避免重复请求整批。
    val canSubmit: Boolean get() = text.isNotBlank() && !suggesting && pending.isEmpty() &&
        ideas.isEmpty() && generated.isEmpty() && local?.run {
            !conflict && !exactCard && request.query.isNotBlank() &&
                request.ingredients.size <= 40 && request.profile.excludedFoods.size <= 50
        } != false
}

/** All state transitions happen on the ViewModel scope. Editing cancels both HTTP stages. */
internal class DishSearchController(
    private val scope: CoroutineScope,
    private val engine: () -> RecipeRagEngine,
    private val kitchen: () -> SearchKitchen,
    private val gateway: suspend (ConnectionConfig) -> ChefGateway,
    private val describe: (Throwable) -> String
) {
    private val current = MutableStateFlow(DishSearchState())
    val state = current.asStateFlow()
    private var job: Job? = null

    fun edit(text: String) {
        if (text == current.value.text || text.length > 80) return
        run(text, current.value.useAi, submit = false)
    }

    fun refresh() {
        val old = current.value
        if (old.text.isNotBlank()) run(old.text, old.useAi, submit = false)
    }

    fun toggleAi() = run(current.value.text, !current.value.useAi, submit = false)

    fun submit() {
        val old = current.value
        if (!old.canSubmit) return
        run(old.text, old.useAi, submit = true)
    }

    private fun run(text: String, useAi: Boolean, submit: Boolean) {
        job?.cancel()
        val fresh = DishSearchState(text, useAi)
        if (text.isBlank()) {
            current.value = fresh
            return
        }
        val ctx = kitchen()
        val profile = ctx.profile
        if (profile == null) {
            current.value = fresh.copy(message = "请先确认厨房档案已加载", error = true)
            return
        }
        // Submitting the same query should not briefly erase the offline rows already on screen.
        current.value = fresh.copy(searching = true, local = if (submit) current.value.local else null)
        job = scope.launch {
            if (!submit) delay(130)
            try {
                val local = withContext(Dispatchers.Default) {
                    engine().dishSearch.find(text, ctx.basket, profile, ctx.taste)
                }
                val shown = fresh.copy(local = local)
                current.value = shown
                val hint = when {
                    local.conflict -> "与忌口或过敏设置冲突，请换个词"
                    local.request.query.isBlank() -> "再加一个菜名、口味或主料试试"
                    local.exactCard -> "已找到同款菜谱，可直接跟做"
                    !submit || !useAi -> ""
                    ctx.basket.size > 40 -> "本餐超过 40 种食材，暂时只查本地"
                    local.request.profile.excludedFoods.size > 50 -> "忌口项过多，暂时只查本地"
                    else -> null
                }
                if (hint != null) {
                    current.value = shown.copy(message = hint)
                    return@launch
                }
                current.value = shown.copy(suggesting = true)
                val api = gateway(checkNotNull(ctx.config) { "请先检查 AI 连接配置" })
                val ideas = withContext(Dispatchers.Default) {
                    engine().dishSearch.choose(local, api.suggestDishes(local.request))
                }
                if (ideas.isEmpty()) {
                    current.value = shown.copy(message = "AI 暂无其他合适的菜")
                    return@launch
                }
                current.value = shown.copy(ideas = ideas, pending = ideas.mapTo(hashSetOf()) { it.title })
                generate(api, local, ideas, ctx.taste)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    fun complete(idea: DishIdea) {
        val old = current.value
        val local = old.local ?: return
        if (old.busy || !old.useAi || local.conflict || idea.title in old.generated) return
        val ctx = kitchen()
        if (ctx.basket.size > 40 || local.request.profile.excludedFoods.size > 50) return
        if (idea !in old.ideas && local.references.none { it.title == idea.title }) return
        job?.cancel()
        current.value = old.copy(ideas = (old.ideas + idea).distinctBy { it.title },
            pending = setOf(idea.title), message = "", error = false)
        job = scope.launch {
            try {
                val api = gateway(checkNotNull(ctx.config) { "请先检查 AI 连接配置" })
                generate(api, local, listOf(idea), ctx.taste)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    private suspend fun generate(api: ChefGateway, local: DishResults, ideas: List<DishIdea>, taste: TastePreferenceSummary?) {
        val batch = DishGenerationRequest(local.request, ideas)
        val cards = withContext(Dispatchers.Default) {
            val rag = engine()
            rag.dishSearch.finish(rag, batch, api.generateDishes(batch), taste)
        }
        val missing = ideas.size - cards.size
        current.value = current.value.copy(pending = emptySet(),
            generated = current.value.generated + cards.associateBy { it.title },
            message = if (missing > 0) "有 $missing 道未通过检查，可单独重试" else "")
    }

    private fun failed(e: Exception) {
        current.value = current.value.copy(searching = false, suggesting = false, pending = emptySet(),
            error = true, message = describe(e))
    }
}
