package com.lingchu.aichef.ui.screens

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.lingchu.aichef.data.PantryCatalog
import com.lingchu.aichef.data.PantryFood

@Composable
internal fun PantryField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    search: Boolean = false,
    onSubmit: () -> Unit = {}
) {
    val c = pantryColors
    val shape = RoundedCornerShape(12.dp)
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    BasicTextField(
        value, onValueChange = onChange, singleLine = true,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = placeholder }
            .background(c.field, shape)
            .border(1.dp, if (focused) c.active else c.line, shape),
        textStyle = TextStyle(color = c.ink, fontSize = 16.sp, lineHeight = 21.sp),
        cursorBrush = SolidColor(c.active),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit(); focus.clearFocus() }),
        decorationBox = { input ->
            Row(
                Modifier.heightIn(min = 46.dp).padding(start = 13.dp, end = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (search) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = c.muted)
                    Spacer(Modifier.width(7.dp))
                }
                Box(Modifier.weight(1f).padding(vertical = 9.dp), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder, color = c.muted, fontFamily = if (search) null else pantryTextFor(placeholder),
                            fontSize = if (search) 14.sp else 15.sp,
                            lineHeight = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    input()
                }
                if (search && value.isNotEmpty()) {
                    IconButton(onClick = { onChange("") }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, "清除搜索", tint = c.muted, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
    )
}

@Composable
internal fun PantryThumbnail(food: PantryFood, modifier: Modifier = Modifier) {
    AsyncImage(
        model = food.asset, contentDescription = null, contentScale = ContentScale.Fit,
        modifier = modifier
    )
}

@Composable
private fun FoodTile(
    food: PantryFood,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val c = pantryColors
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).toggleable(
            value = selected, role = Role.Checkbox, onValueChange = { onToggle() }
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.widthIn(max = 100.dp).fillMaxWidth().aspectRatio(1.18f)
                .background(if (selected) c.wash else Color.Transparent, shape)
        ) {
            PantryThumbnail(food, Modifier.fillMaxSize().padding(2.dp))
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(19.dp).background(c.button, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(15.dp), tint = Color.White)
                }
            }
        }
        Text(
            food.name,
            Modifier.padding(top = 2.dp, bottom = 1.dp),
            color = if (selected) c.active else c.ink,
            fontFamily = pantryTextFor(food.name), fontSize = if (food.name.length >= 5) 12.sp else 13.5.sp,
            lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun QuickPantryPicker(
    name: String,
    changeName: (String) -> Unit,
    hint: String?,
    selected: Set<String>,
    add: (String) -> Unit,
    toggle: (PantryFood) -> Unit,
    openCatalog: () -> Unit
) {
    val c = pantryColors
    val focus = LocalFocusManager.current
    val suggestions = remember(name) {
        if (name.isBlank()) PantryCatalog.favorites else PantryCatalog.choices(name).take(10)
    }
    val submit = { add(name); focus.clearFocus() }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PantrySectionTitle("添加食材", Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { focus.clearFocus(); openCatalog() }
                    .heightIn(min = 38.dp).padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("全部食材", fontFamily = pantryTextFor("全部食材"), color = c.active, fontSize = 13.sp)
                Icon(Icons.Default.ChevronRight, null, Modifier.size(18.dp), tint = c.active)
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PantryField(
                name, changeName, "食材名或拼音", Modifier.weight(1f),
                search = true, onSubmit = submit
            )
            Box(
                Modifier.width(50.dp).height(46.dp).clip(RoundedCornerShape(12.dp))
                    .background(c.button).clickable(role = Role.Button, onClick = submit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, "添加食材", Modifier.size(27.dp), tint = Color.White)
            }
        }
        if (hint != null) {
            Text(hint, Modifier.padding(top = 8.dp), fontSize = 13.sp, color = c.error)
        }
        Spacer(Modifier.height(12.dp))
        if (suggestions.isEmpty()) {
            Text("图库里还没有这项，点 ＋ 仍可加入食材篮。", color = c.muted, fontSize = 13.sp)
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = when {
                    LocalDensity.current.fontScale >= 1.55f -> 3
                    maxWidth < 268.dp || LocalDensity.current.fontScale > 1.22f -> 4
                    else -> 5
                }
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    suggestions.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { food ->
                                val checked = PantryCatalog.identity(food.name) in selected
                                FoodTile(food, checked, Modifier.weight(1f)) {
                                    focus.clearFocus()
                                    if (name.isNotBlank()) {
                                        add(food.name)
                                    } else {
                                        toggle(food)
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PantryCatalogScreen(
    initialSearch: String,
    selected: Set<String>,
    toggle: (PantryFood) -> Unit,
    dismiss: () -> Unit
) {
    val c = pantryColors
    var query by rememberSaveable { mutableStateOf(initialSearch) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    val foods = remember(query, group) { PantryCatalog.choices(query, group) }
    val state = rememberLazyGridState()
    fun filter(text: String, category: String?) {
        if (text == query && category == group) return
        query = text
        group = category
        // Reset with the next layout, never on a tap, IME resize or restored composition.
        state.requestScrollToItem(0)
    }

    // A separate full-screen window keeps the grid out of the sheet's nested drag chain.
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(decorFitsSystemWindows = false)
    ) {
        // Let Android constrain the grid to the actual window. Compose 1.7's non-default
        // width mode measures against the whole display, including space behind system bars.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.setLayout(MATCH_PARENT, MATCH_PARENT)
        }
        val focus = LocalFocusManager.current
        Column(
            Modifier.fillMaxSize().background(c.paper)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = dismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回食材篮", tint = c.ink)
                }
                PantrySectionTitle("全部食材", Modifier.weight(1f))
                val doneText = "完成（${selected.size}）"
                TextButton(onClick = dismiss) { Text(doneText, color = c.active, fontFamily = pantryTextFor(doneText)) }
            }
            Spacer(Modifier.height(6.dp))
            PantryField(
                query, { filter(it.take(40), null) }, "食材名、拼音或首字母",
                Modifier.fillMaxWidth(), search = true
            )
            LazyRow(
                contentPadding = PaddingValues(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(listOf("全部") + PantryCatalog.groups) { label ->
                    val key = label.takeUnless { it == "全部" }
                    val active = group == key
                    Text(
                        label, Modifier.clip(RoundedCornerShape(14.dp))
                            .background(if (active) c.wash else Color.Transparent)
                            .clickable(role = Role.Tab) {
                                focus.clearFocus()
                                filter(query, key)
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        fontSize = 15.sp, color = if (active) c.active else c.muted, fontFamily = pantryTextFor(label)
                    )
                }
            }
            val totalText = "共 ${foods.size} 项"
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(totalText, Modifier.weight(1f), color = c.muted, fontSize = 13.sp, fontFamily = pantryTextFor(totalText))
                if (query.isNotBlank() || group != null) {
                    TextButton(onClick = { focus.clearFocus(); filter("", null) }) {
                        Text("清除筛选", color = c.active, fontFamily = pantryTextFor("清除筛选"))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (foods.isEmpty()) {
                Text(
                    if (group != null) "这个分类没有匹配的食材，试试全部分类。" else "没有匹配的图片，可返回首页手动添加。",
                    Modifier.padding(vertical = 20.dp), color = c.muted
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.2f) 92.dp else 70.dp),
                state = state, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                items(foods, key = { it.photo }) { food ->
                    FoodTile(food, PantryCatalog.identity(food.name) in selected) { toggle(food) }
                }
            }
        }
    }
}
