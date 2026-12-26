package com.lingchu.aichef.ui.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.CheckboxDefaults
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.lingchu.aichef.MainActivity
import com.lingchu.aichef.data.PreferencesRepository
import com.lingchu.aichef.data.ShoppingItem
import com.lingchu.aichef.data.ShoppingListMutations
import com.lingchu.aichef.ui.theme.AppThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import java.io.IOException

class ShoppingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ShoppingWidget()
}

class ShoppingWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // 先读取持久化清单，冷启动时避免短暂显示“全部买齐”。
        val prefs = PreferencesRepository(context.applicationContext)
        val state = combine(prefs.shoppingList, prefs.themeMode) { rows, theme ->
            val (pending, bought) = rows.partition { !it.checked }
            Triple(pending, bought.size, theme)
        }.distinctUntilChanged()
        val initial = state.first()
        provideContent {
            val current by state.collectAsState(initial)
            ShoppingList(current.first, current.second, current.third)
        }
    }

    companion object {
        const val OPEN = "com.lingchu.aichef.OPEN_SHOPPING"

        suspend fun refresh(context: Context) {
            try {
                val ids = AppWidgetManager.getInstance(context)
                    .getAppWidgetIds(ComponentName(context, ShoppingWidgetReceiver::class.java))
                if (ids.isNotEmpty()) ShoppingWidget().updateAll(context)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 桌面被停用或更新失败时，不影响已经保存的买菜清单。
            }
        }
    }
}

private val itemId = ActionParameters.Key<String>("id")
private val itemName = ActionParameters.Key<String>("displayed_name")

class MarkPurchased : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[itemId] ?: return
        val name = parameters[itemName] ?: return
        try {
            PreferencesRepository(context.applicationContext).updateShoppingListAtomic {
                ShoppingListMutations.markPurchased(it, id, name)
            }
        } catch (_: IOException) {
            // 保存失败后按实际清单重绘，撤回系统控件的临时选中态。
        }
        ShoppingWidget.refresh(context)
    }
}

private fun AppThemeMode.widgetColor(light: Color, dark: Color) = ColorProvider(
    day = if (this == AppThemeMode.DARK) dark else light,
    night = if (this == AppThemeMode.LIGHT) light else dark
)

/** 生成 63 位非负 FNV-1a 稳定 ID，避开 Glance LazyColumn 负数保留区间并降低 32 位 hashCode 碰撞风险。 */
internal fun stableWidgetItemId(id: String): Long {
    var hash = -3750763034362895579L // 0xcbf29ce484222325UL
    for (ch in id) {
        hash = (hash xor ch.code.toLong()) * 1099511628211L
    }
    return hash and Long.MAX_VALUE
}

@Composable
private fun ShoppingList(pending: List<ShoppingItem>, checkedCount: Int, theme: AppThemeMode) {
    val context = LocalContext.current
    val open = actionStartActivity(Intent(context, MainActivity::class.java).setAction(ShoppingWidget.OPEN)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    val paper = theme.widgetColor(Color(0xFFFBF7EE), Color(0xFF122B24))
    val accent = theme.widgetColor(Color(0xFF17603E), Color(0xFF97E1BB))
    val ink = theme.widgetColor(Color(0xFF142D23), Color(0xFFF2F6EF))
    val compact = LocalSize.current.width < 240.dp || context.resources.configuration.fontScale > 1.3f
    Column(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(paper)
            .cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().height(42.dp).clickable(open),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (compact) "买菜 · ${pending.size}" else "买菜清单 · ${pending.size}",
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Text(if (compact) "打开" else "打开清单 ›", style = TextStyle(color = accent, fontSize = 13.sp), maxLines = 1)
        }
        if (pending.isEmpty()) {
            val emptyHint = if (checkedCount > 0) {
                "已买齐 $checkedCount 项，点此一键入篮 ›"
            } else {
                "暂无待买，点这里添加"
            }
            Text(
                emptyHint,
                modifier = GlanceModifier.fillMaxSize().clickable(open).padding(vertical = 6.dp),
                style = TextStyle(
                    color = if (checkedCount > 0) accent else ink,
                    fontSize = 14.sp,
                    fontWeight = if (checkedCount > 0) FontWeight.Bold else FontWeight.Normal
                )
            )
        } else {
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(pending, itemId = { stableWidgetItemId(it.id) }) { item ->
                    CheckBox(
                        checked = false,
                        onCheckedChange = actionRunCallback<MarkPurchased>(
                            actionParametersOf(itemId to item.id, itemName to item.name)
                        ),
                        modifier = GlanceModifier.fillMaxWidth().height(46.dp),
                        text = item.name,
                        maxLines = 1,
                        style = TextStyle(color = ink, fontSize = 15.sp),
                        colors = CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = accent)
                    )
                }
            }
        }
    }
}
