package com.lingchu.aichef.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.DirectReasoningEffort
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.BuildConfig
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.FeatureGuideItem
import com.lingchu.aichef.ui.components.FeatureInfoButton
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.IconSquircle
import com.lingchu.aichef.ui.components.InteractiveTagPill
import com.lingchu.aichef.ui.components.PulsingStatusPill
import com.lingchu.aichef.ui.components.SectionHeaderRow
import com.lingchu.aichef.ui.components.SegmentedPillSwitch
import com.lingchu.aichef.ui.components.TagTone
import com.lingchu.aichef.ui.theme.AppThemeMode
import com.lingchu.aichef.ui.theme.LingChuDesign

private val commonAllergens = listOf("花生", "海鲜", "牛奶", "鸡蛋", "坚果", "大豆", "麸质", "芝麻")
private val commonExclusions = listOf("香菜", "折耳根", "葱", "姜", "蒜", "内脏", "肥肉")
private val spiceLevels = listOf("免辣", "微辣", "中辣", "特辣")
private val cuisineOptions = listOf("家常菜", "川湘风味", "粤式清淡", "减脂轻食", "空气炸锅懒人菜", "快手下饭")
private val goalOptions = listOf("美味均衡", "减脂低卡", "高蛋白", "控糖低GI", "养胃温和")
private val equipmentOptions = com.lingchu.aichef.data.SafetyFilter.rules.equipment.keys.toList()
private val timeOptions = listOf(15, 30, 45, 60, 90, 120, 180, 240)

private fun mergeDisplayOptions(defaults: List<String>, saved: List<String>): List<String> {
    val out = ArrayList<String>()
    val seen = HashSet<String>()
    for (item in defaults + saved) {
        if (seen.add(item.trim().lowercase())) {
            out.add(item.trim())
        }
    }
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(vm: MainViewModel) {
    val t = LingChuDesign.tokens
    val profState by vm.profileState.collectAsStateWithLifecycle()
    val draft by vm.connectionDraft.collectAsStateWithLifecycle()
    val health by vm.healthState.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val profileSection by vm.profileSection.collectAsStateWithLifecycle()
    val cookedDishes by vm.cookedDishes.collectAsStateWithLifecycle()
    val galleryBusy by vm.galleryBusy.collectAsStateWithLifecycle()
    val galleryUnreadable by vm.galleryUnreadable.collectAsStateWithLifecycle()
    val galleryStatus by vm.galleryStatus.collectAsStateWithLifecycle()
    val chefSessions by vm.chefSessions.collectAsStateWithLifecycle()
    val exportGallery = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { it?.let(vm::exportCookedDishes) }
    val largeText = LocalDensity.current.fontScale > 1.15f

    var customAllergen by remember { mutableStateOf("") }
    var customExclusion by remember { mutableStateOf("") }
    // 日常以“吃”为先：AI 服务配置默认折叠，仅在用户主动点开或存储出错时展开
    var showGatewayPanel by remember { mutableStateOf(false) }
    val gatewayExpanded = showGatewayPanel || health.storageError

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (profileSection == 0) "我的厨房" else "作品展柜",
                        style = MaterialTheme.typography.headlineMedium,
                        color = t.textPrimary
                    )
                    FeatureInfoButton(
                        title = "安全与隐私说明",
                        items = remember {
                            listOf(
                                FeatureGuideItem(
                                    title = "过敏原与忌口硬拦截",
                                    detail = "所有已选过敏原（含花生油、蚝油、黄油、酪蛋白等衍生酱料）与个人忌口均在双端程序化硬剔除"
                                ),
                                FeatureGuideItem(
                                    title = "凭据硬件加密",
                                    detail = "整套连接配置由 Android Keystore 加密保存在本机，仅在请求对应服务时使用。"
                                ),
                                FeatureGuideItem(
                                    title = "作品展柜留存",
                                    detail = "本机可存 60 件打卡作品，导出 ZIP 包含照片、菜谱、评分与心得，不含对话。"
                                )
                            )
                        }
                    )
                }

                SegmentedPillSwitch(
                    options = listOf(0, 1),
                    selected = profileSection,
                    labelProvider = { idx ->
                        if (idx == 0) "口味与设置" else "作品展柜 (${cookedDishes.size})"
                    },
                    onSelect = { vm.setProfileSection(it) }
                )
            }
        }

        if (profileSection == 1) {
            item {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("本机 ${cookedDishes.size} / 60 件", color = t.textSecondary)
                        androidx.compose.material3.TextButton(
                            enabled = !galleryBusy && !galleryUnreadable && cookedDishes.isNotEmpty(),
                            onClick = { exportGallery.launch("LingChu-gallery.zip") }
                        ) { Text("导出作品 ZIP", color = t.accentPrimary) }
                    }
                    if (galleryUnreadable) Text("原展柜暂时无法读取，已保留原始记录。", color = t.danger)
                    if (galleryStatus.isNotEmpty()) Text(galleryStatus, color = t.textSecondary)
                    if (cookedDishes.size >= 60) Text("展柜已满，请先导出再自行移除旧作品。", color = t.amber)
                }
            }
            if (cookedDishes.isEmpty() && !galleryUnreadable) {
                item {
                    BentoCard(
                        contentPadding = PaddingValues(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconSquircle(
                            icon = Icons.Default.EmojiEvents,
                            tint = t.accentPrimary,
                            containerColor = t.accentSoftBg,
                            size = 48.dp,
                            iconSize = 24.dp
                        )
                        Text(
                            text = "暂无打卡作品",
                            style = MaterialTheme.typography.titleLarge,
                            color = t.textPrimary
                        )
                        Text(
                            text = "跟做完菜品后可拍照记录评分与心得",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textSecondary
                        )
                    }
                }
            } else {
                val currentProfile = (profState as? ProfileLoadState.Ready)?.profile
                items(cookedDishes, key = { it.id }) { record ->
                    val hasLinkedSession = record.chatSessionId != null &&
                        chefSessions.any { it.id == record.chatSessionId }
                    val conflicts = remember(record.recipeSnapshot, currentProfile) {
                        RecipeFavoritesMutations.findConflictingRestrictions(record.recipeSnapshot, currentProfile)
                    }
                    CookedDishShowcaseCard(
                        record = record,
                        hasLinkedSession = hasLinkedSession,
                        conflictRestrictions = conflicts,
                        profileReady = currentProfile != null,
                        onCookAgain = {
                            if (vm.openRecipeDetail(record.recipeSnapshot)) {
                                vm.selectTab(com.lingchu.aichef.ui.AppTab.RECIPES)
                            }
                        },
                        onOpenChat = {
                            record.chatSessionId?.let { vm.selectChatSession(it) }
                        },
                        onDelete = { vm.deleteCookedDish(record) }
                    )
                }
            }
            return@LazyColumn
        }

        // 1. 优先展示与做饭直接相关的：个人过敏原、忌口、口味与厨具
        when (val st = profState) {
            is ProfileLoadState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = t.accentPrimary)
                    }
                }
            }

            is ProfileLoadState.Error -> {
                item {
                    BentoCard(
                        containerColor = t.dangerSoftBg,
                        borderColor = t.danger.copy(alpha = 0.45f)
                    ) {
                        Text(st.message, color = t.danger)
                        GradientPrimaryButton(
                            text = "重置并恢复默认档案",
                            onClick = { vm.resetCorruptedProfile() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            is ProfileLoadState.Ready -> {
                val profile = st.profile

                // 过敏原硬性排除
                item {
                    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconSquircle(
                                icon = Icons.Default.Security,
                                tint = t.danger,
                                containerColor = t.dangerSoftBg,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Text(
                                text = "过敏原 (${profile.allergens.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = t.textPrimary
                            )
                        }

                        val allAllergens = mergeDisplayOptions(commonAllergens, profile.allergens)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allAllergens.forEach { item ->
                                val sel = profile.allergens.any { it.equals(item, ignoreCase = true) }
                                InteractiveTagPill(
                                    text = item,
                                    selected = sel,
                                    tone = TagTone.DANGER,
                                    onClick = { vm.toggleAllergen(item) }
                                )
                            }
                        }

                        InlineAddRow(
                            value = customAllergen,
                            onValueChange = { if (it.length <= 30) customAllergen = it },
                            placeholder = "自定义过敏原",
                            onAdd = {
                                val c = customAllergen.trim()
                                if (c.isNotEmpty()) {
                                    vm.addCustomAllergen(c)
                                    customAllergen = ""
                                }
                            }
                        )
                    }
                }

                // 个人忌口
                item {
                    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(
                            title = "个人忌口 (${profile.excludedFoods.size})"
                        )

                        val allExclusions = mergeDisplayOptions(commonExclusions, profile.excludedFoods)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allExclusions.forEach { item ->
                                val sel = profile.excludedFoods.any { it.equals(item, ignoreCase = true) }
                                InteractiveTagPill(
                                    text = item,
                                    selected = sel,
                                    tone = TagTone.AMBER,
                                    onClick = { vm.toggleExcludedFood(item) }
                                )
                            }
                        }

                        InlineAddRow(
                            value = customExclusion,
                            onValueChange = { if (it.length <= 30) customExclusion = it },
                            placeholder = "自定义忌口",
                            onAdd = {
                                val c = customExclusion.trim()
                                if (c.isNotEmpty()) {
                                    vm.addCustomExcludedFood(c)
                                    customExclusion = ""
                                }
                            }
                        )
                    }
                }

                // 辣度 & 时长分段胶囊
                item {
                    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconSquircle(
                                icon = Icons.Default.Restaurant,
                                tint = t.accentPrimary,
                                containerColor = t.accentSoftBg,
                                size = 36.dp,
                                iconSize = 18.dp
                            )
                            Text("口味与时长", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                        }

                        Text("辣度", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        SegmentedPillSwitch(
                            options = spiceLevels,
                            selected = profile.spiceLevel,
                            labelProvider = { it },
                            onSelect = { vm.setSpiceLevel(it) }
                        )

                        Text("耗时上限", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            timeOptions.forEach { minutes ->
                                InteractiveTagPill(
                                    text = if (minutes > 60 && minutes % 60 == 0)
                                        "${minutes / 60}小时" else "${minutes}分钟",
                                    selected = profile.maxMinutes == minutes,
                                    tone = TagTone.ACCENT,
                                    onClick = { vm.setMaxMinutes(minutes) }
                                )
                            }
                        }
                    }
                }

                // 偏好菜系、饮食目标与现有厨具
                item {
                    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(
                            title = "偏好与厨具"
                        )

                        Text("偏好菜系", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            cuisineOptions.forEach { c ->
                                val sel = profile.cuisines.any { it.equals(c, ignoreCase = true) }
                                InteractiveTagPill(
                                    text = c,
                                    selected = sel,
                                    tone = TagTone.ACCENT,
                                    onClick = { vm.toggleCuisine(c) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text("饮食目标", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            goalOptions.forEach { g ->
                                val sel = profile.goals.any { it.equals(g, ignoreCase = true) }
                                InteractiveTagPill(
                                    text = g,
                                    selected = sel,
                                    tone = TagTone.EMERALD,
                                    onClick = { vm.toggleGoal(g) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Text("现有厨具（不选则不限）", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            equipmentOptions.forEach { eq ->
                                val sel = profile.equipment.any { it.equals(eq, ignoreCase = true) }
                                InteractiveTagPill(
                                    text = eq,
                                    selected = sel,
                                    tone = TagTone.ACCENT,
                                    onClick = { vm.toggleEquipment(eq) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. 界面外观（低频项，下沉到饮食档案之后）
        item {
            BentoCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconSquircle(
                        icon = Icons.Default.Palette,
                        tint = t.accentPrimary,
                        containerColor = t.accentSoftBg,
                        size = 36.dp,
                        iconSize = 18.dp
                    )
                    Text("界面外观", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                }
                SegmentedPillSwitch(
                    options = AppThemeMode.entries,
                    selected = themeMode,
                    labelProvider = { mode ->
                        if (largeText) when (mode) {
                            AppThemeMode.SYSTEM -> "系统"
                            AppThemeMode.DARK -> "深色"
                            AppThemeMode.LIGHT -> "浅色"
                        } else mode.label
                    },
                    onSelect = { vm.setThemeMode(it) }
                )
            }
        }

        // 3. 高级：AI 服务配置（一次配好后默认折叠，日常不打扰家人）
        item {
            val modeSummary = if (draft.mode == ConnectionMode.DIRECT_API) "API 直连" else "本地后端"
            val statusLabel = health.labelFor(draft)
            BentoCard(
                borderColor = if (gatewayExpanded && health.connected == true) t.emerald.copy(alpha = 0.4f) else t.borderStrong,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { showGatewayPanel = !gatewayExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconSquircle(
                            icon = Icons.Default.CloudSync,
                            tint = t.emerald,
                            containerColor = t.emeraldSoftBg,
                            size = 36.dp,
                            iconSize = 18.dp
                        )
                        Column {
                            Text("AI 服务配置", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                            Text(
                                text = "$modeSummary · $statusLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (health.connected == false) t.danger else t.textSecondary
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (gatewayExpanded) {
                            FeatureInfoButton(
                                title = "AI 服务配置指南",
                                items = remember {
                                    listOf(
                                        FeatureGuideItem(
                                            title = "电脑本地后端",
                                            detail = if (BuildConfig.DEBUG) "USB 使用默认回环地址。调试版也可填电脑局域网 IP 和访问口令。"
                                            else "USB 使用默认回环地址，其他网络请填写 HTTPS 地址和访问口令。"
                                        ),
                                        FeatureGuideItem(
                                            title = "自定义 API 直连",
                                            detail = "填写服务商提供的 HTTPS 地址，可以用基础地址或完整的 /responses、/chat/completions 地址。完整地址保留原路径。"
                                        ),
                                        FeatureGuideItem(
                                            title = "思考深度",
                                            detail = DirectReasoningEffort.entries.joinToString("；") { "${it.label}：${it.subtitle}" }
                                        )
                                    )
                                }
                            )
                        }
                        Icon(
                            imageVector = if (gatewayExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (gatewayExpanded) "收起 AI 服务配置" else "展开 AI 服务配置",
                            tint = t.textSecondary
                        )
                    }
                }

                if (gatewayExpanded) {
                    PulsingStatusPill(
                        connected = health.connected,
                        checking = health.checking,
                        text = when {
                            health.checking -> "检测中"
                            health.modelVerified -> "模型已验证"
                            health.connected == true -> "服务已连接"
                            health.connected == false -> "连接未通过"
                            else -> "本地可用"
                        }
                    )

                    SegmentedPillSwitch(
                        options = listOf(ConnectionMode.LOCAL_BACKEND, ConnectionMode.DIRECT_API),
                        selected = draft.mode,
                        labelProvider = {
                            if (it == ConnectionMode.LOCAL_BACKEND) "本地后端" else "API 直连"
                        },
                        onSelect = { selectedMode ->
                            vm.updateConnectionDraft { it.copy(mode = selectedMode) }
                        }
                    )

                    if (draft.mode == ConnectionMode.LOCAL_BACKEND) {
                        CraftTextField(
                            value = draft.backendUrl,
                            onValueChange = { value ->
                                vm.updateConnectionDraft { it.copy(backendUrl = value) }
                            },
                            label = "后端地址",
                            placeholder = "http://127.0.0.1:18790",
                            leadingIcon = Icons.Default.Link
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickPresetChip(
                                text = "USB 默认",
                                onClick = {
                                    vm.updateConnectionDraft {
                                        it.copy(backendUrl = "http://127.0.0.1:18790", lanToken = "")
                                    }
                                }
                            )
                            if (BuildConfig.DEBUG) QuickPresetChip(
                                text = "局域网示例",
                                onClick = {
                                    vm.updateConnectionDraft {
                                        it.copy(backendUrl = "http://192.168.1.100:18790")
                                    }
                                }
                            )
                        }

                        CraftTextField(
                            value = draft.lanToken,
                            onValueChange = { value ->
                                vm.updateConnectionDraft { it.copy(lanToken = value) }
                            },
                            label = "访问口令",
                            placeholder = "USB 模式留空",
                            isPassword = true,
                            leadingIcon = Icons.Default.Key,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false
                            )
                        )
                    } else {
                        CraftTextField(
                            value = draft.directBaseUrl,
                            onValueChange = { value ->
                                vm.updateConnectionDraft { it.copy(directBaseUrl = value) }
                            },
                            label = "接口地址 (HTTPS)",
                            placeholder = "https://example.com/v1",
                            leadingIcon = Icons.Default.Link
                        )
                        CraftTextField(
                            value = draft.directApiKey,
                            onValueChange = { value ->
                                vm.updateConnectionDraft { it.copy(directApiKey = value) }
                            },
                            label = "API Key",
                            placeholder = "sk-...",
                            isPassword = true,
                            leadingIcon = Icons.Default.Key,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false
                            )
                        )
                        CraftTextField(
                            value = draft.directModel,
                            onValueChange = { value ->
                                vm.updateConnectionDraft { it.copy(directModel = value) }
                            },
                            label = "模型名称",
                            placeholder = "如 gpt-6.2-sol / deepseek-chat",
                            leadingIcon = Icons.Default.Tune
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "思考深度",
                                style = MaterialTheme.typography.labelMedium,
                                color = t.textSecondary
                            )
                            SegmentedPillSwitch(
                                options = DirectReasoningEffort.entries,
                                selected = draft.directReasoningEffort,
                                labelProvider = { it.label },
                                onSelect = { effort ->
                                    vm.updateConnectionDraft { it.copy(directReasoningEffort = effort) }
                                }
                            )
                        }
                    }

                    // 实时测活反馈条
                    val statusBg = when (health.connected) {
                        true -> t.emeraldSoftBg
                        false -> t.dangerSoftBg
                        null -> t.subtleSurface
                    }
                    val statusColor = when (health.connected) {
                        true -> t.emerald
                        false -> t.danger
                        null -> t.textSecondary
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(statusBg)
                            .border(1.dp, statusColor.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = health.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = statusColor
                        )
                    }

                    if (health.storageError) {
                        GradientPrimaryButton(text = "重试读取配置", onClick = vm::reloadConnection, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(if (draft.mode == ConnectionMode.DIRECT_API)
                            "验证会发送简短请求，协议或参数不兼容时可能重试并计费。改地址后请重填密钥。"
                        else "测试后端只检查服务、授权和配置，不调用模型。修改地址后需重新填写口令。",
                            style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            maxItemsInEachRow = if (largeText) 1 else 2
                        ) {
                            androidx.compose.material3.TextButton(
                                modifier = if (largeText) Modifier.fillMaxWidth() else Modifier.align(Alignment.CenterVertically),
                                enabled = draft.initialized && !health.checking,
                                onClick = { vm.saveConnectionDraft() }
                            ) { Text("仅保存", color = t.accentPrimary) }
                            GradientPrimaryButton(
                                text = when {
                                    health.checking -> "处理中…"
                                    draft.mode == ConnectionMode.DIRECT_API -> "保存并验证模型"
                                    else -> "保存并测试后端"
                                },
                                icon = Icons.Default.NetworkCheck,
                                enabled = draft.initialized && !health.checking,
                                onClick = { vm.saveConnectionDraft(verify = true) },
                                modifier = if (largeText) Modifier.fillMaxWidth() else Modifier.weight(1f),
                                height = 48.dp,
                                cornerRadius = 14.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPresetChip(text: String, onClick: () -> Unit) {
    val t = LingChuDesign.tokens
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(t.subtleSurface, shape)
            .border(1.dp, t.borderStrong, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = t.textPrimary
        )
    }
}

@Composable
private fun InlineAddRow(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onAdd: () -> Unit
) {
    val t = LingChuDesign.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CraftTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            modifier = Modifier.weight(1f)
        )
        val btnShape = RoundedCornerShape(14.dp)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(btnShape)
                .background(t.subtleSurface, btnShape)
                .border(1.dp, t.borderStrong, btnShape)
                .clickable(role = Role.Button, onClick = onAdd),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = "添加",
                tint = t.textPrimary
            )
        }
    }
}
