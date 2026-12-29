package com.lingchu.aichef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.*
import com.lingchu.aichef.ui.DishSearchController
import com.lingchu.aichef.ui.DishSearchState
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.theme.LingChuDesign

@Composable
internal fun DishSearchBar(state: DishSearchState, search: DishSearchController) {
    val t = LingChuDesign.tokens
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        if (state.canSubmit) {
            if (!state.useAi) search.toggleAi()
            search.submit()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = state.text, onValueChange = search::edit,
            modifier = Modifier.weight(1f), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            shape = RoundedCornerShape(18.dp),
            leadingIcon = { Icon(Icons.Default.Search, "搜菜", tint = t.accentPrimary) },
            trailingIcon = if (state.text.isEmpty()) null else ({
                IconButton(onClick = { focus.clearFocus(); search.edit("") }) {
                    Icon(Icons.Default.Close, "清空搜索，返回本餐", tint = t.textSecondary)
                }
            }),
            placeholder = {
                Text("搜菜名、主料、做法或口味", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = t.textSecondary, style = MaterialTheme.typography.bodyMedium)
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = t.accentPrimary, unfocusedBorderColor = t.borderStrong,
                focusedContainerColor = t.cardElevated, unfocusedContainerColor = t.cardSurface,
                focusedTextColor = t.textPrimary, unfocusedTextColor = t.textPrimary, cursorColor = t.accentPrimary
            ),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )
        if (state.canSubmit) {
            Button(onClick = submit,
                shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.heightIn(min = 48.dp), colors = ButtonDefaults.buttonColors(containerColor = t.accentPrimary)
            ) { Text("AI 搜索", fontWeight = FontWeight.Bold) }
        }
    }
}

internal fun LazyListScope.dishSearchResults(state: DishSearchState, vm: MainViewModel, favorites: List<Recipe>) {
    val local = state.local
    val cards = local?.cards.orEmpty()
    val other = state.ideas.mapTo(hashSetOf()) { dishKey(it.title) }
    val refs = local?.references.orEmpty().filterNot { dishKey(it.title) in other }
    item("search_status") {
        val t = LingChuDesign.tokens
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val label = when {
                state.searching -> "正在查找本地菜谱"
                state.suggesting -> "AI 正在挑选合适的家常菜"
                state.pending.isNotEmpty() -> "正在补全菜谱，已有的菜可以先做"
                state.message.isNotEmpty() -> state.message
                cards.isEmpty() && state.ideas.isEmpty() && refs.isEmpty() ->
                    if (state.useAi) "本地没找到，可以试试 AI 搜索" else "本地没找到，试试换个词"
                else -> listOfNotNull(
                    if (cards.isNotEmpty()) "本地 " + cards.size + " 道" else null,
                    if (state.generated.isNotEmpty()) "AI 补充 " + state.generated.size + " 道" else null,
                    if (refs.isNotEmpty()) "参考 " + refs.size + " 条" else null
                ).joinToString("  ·  ")
            }
            if (state.busy) CircularProgressIndicator(Modifier.size(16.dp), color = t.accentPrimary, strokeWidth = 2.dp)
            Text(label, color = if (state.error) t.amber else t.textSecondary,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
    }
    fun LazyListScope.localRows(list: List<Recipe>) {
        items(list, key = { "dish_" + it.id }) { card ->
            SearchRecipeRow(card, state.emptyBasket, favorites, vm)
        }
    }
    localRows(cards.take(2))
    items(state.ideas, key = { "idea_" + it.title }) { idea ->
        val ready = state.generated[idea.title]
        if (ready != null) SearchRecipeRow(ready, state.emptyBasket, favorites, vm, idea.reason)
        else IdeaRow(idea, idea.title in state.pending, state.busy, "重试") { vm.dishSearch.complete(idea) }
    }
    localRows(cards.drop(2))
    items(refs, key = { "reference_" + it.id }) { r ->
        val idea = remember(r) {
            val main = r.ingredients.firstOrNull { it !in r.optionalIngredients && !SafetyFilter.isDefaultPantryStaple(it, r.title) }
            DishIdea(r.title, main.orEmpty(), r.methods.firstOrNull() ?: "家常做法",
                "菜谱库参考 · " + r.ingredients.take(3).joinToString("、"))
        }
        val canGenerate = state.useAi && idea.main.isNotBlank() && local != null &&
            local.request.ingredients.size <= 40 && local.request.profile.excludedFoods.size <= 50
        IdeaRow(idea, false, state.busy, if (canGenerate) "AI 补全" else "") { vm.dishSearch.complete(idea) }
    }
}

@Composable
private fun IdeaRow(idea: DishIdea, pending: Boolean, busy: Boolean, action: String, complete: () -> Unit) {
    val t = LingChuDesign.tokens
    BentoCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(idea.title, color = t.textPrimary, style = MaterialTheme.typography.titleMedium)
                Text(idea.reason, color = t.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
            if (pending) Text("AI 编写中", color = t.accentPrimary, style = MaterialTheme.typography.labelMedium)
            else if (action.isNotEmpty()) TextButton(onClick = complete, enabled = !busy) {
                Text(action, color = if (busy) t.textMuted else t.accentPrimary)
            }
        }
    }
}

@Composable
private fun SearchRecipeRow(
    recipe: Recipe, emptyBasket: Boolean, favorites: List<Recipe>, vm: MainViewModel, reason: String = ""
) {
    val t = LingChuDesign.tokens
    val saved = RecipeFavoritesMutations.isFavorite(favorites, recipe)
    val main = remember(recipe) { (recipe.matchedIngredients + recipe.missingIngredients)
        .filterNot(recipe::isSeasoning).map(SafetyFilter::bareName) }
    val food = remember(main) { main.firstNotNullOfOrNull(PantryCatalog::photoFor) }
    val missing = recipe.missingIngredients
    val cart by vm.shoppingList.collectAsStateWithLifecycle()
    val addedToCart = remember(cart, recipe) { ShoppingListMutations.alreadyAdded(cart, recipe) }
    val portions = remember(recipe) { RecipePortions.forRecipe(recipe) }
    val local = recipe.ragSource.startsWith("离线")
    val badge = when {
        !local -> "AI 生成"
        "原创" in recipe.ragSource -> "本地 AI 原创"
        else -> "本地"
    }
    BentoCard(onClick = { vm.openRecipeDetail(recipe) }, contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (food != null) Box(Modifier.size(54.dp).background(t.subtleSurface, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center) { PantryThumbnail(food, Modifier.size(44.dp)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(recipe.title, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = t.textPrimary)
                Text("$badge  ·  约" + recipe.cookMinutes + "分钟  ·  " + recipe.difficulty,
                    style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
            }
            IconButton(onClick = { vm.toggleFavoriteRecipe(recipe) }) {
                Icon(if (saved) Icons.Default.Star else Icons.Default.StarBorder,
                    if (saved) "取消收藏" else "收藏菜谱", tint = if (saved) t.amber else t.textSecondary)
            }
        }
        val info = if (emptyBasket) "所需主料  " + missing.joinToString("、", transform = portions::ingredient)
            else recipe.mainIngredientLabel()
        if (info.isNotBlank()) Text(info, style = MaterialTheme.typography.bodyMedium, color = t.accentPrimary)
        if (!emptyBasket && missing.isNotEmpty()) {
            Text("还缺" + missing.joinToString("、", transform = portions::ingredient),
                color = t.amber, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val source = recipe.ragSource.substringBefore(" #").removePrefix("AI 生成 · ")
            Text(if (source == "AI 生成") reason else source, Modifier.weight(1f),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = t.textSecondary, style = MaterialTheme.typography.labelSmall)
            if (missing.isNotEmpty()) {
                TextButton(
                    onClick = {
                        if (addedToCart) {
                            vm.openShoppingSheet()
                        } else {
                            vm.addMissingIngredientsToShoppingList(recipe)
                        }
                    }
                ) {
                    Text(
                        text = when {
                            addedToCart -> "已入清单 · 查看"
                            emptyBasket -> "主料入清单"
                            else -> "加入清单"
                        },
                        color = if (addedToCart) t.emerald else t.accentPrimary,
                        fontWeight = if (addedToCart) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
            Text("跟做 ›", style = MaterialTheme.typography.labelLarge, color = t.accentPrimary)
        }
    }
}
