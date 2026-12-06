package com.lingchu.aichef.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.ConnectionConfig
import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.DirectReasoningEffort
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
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
private val equipmentOptions = listOf("炒锅", "空气炸锅", "电饭煲", "微波炉", "汤锅", "烤箱")
private val timeOptions = listOf(15, 30, 45, 60)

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
    val connConfig by vm.connectionConfig.collectAsStateWithLifecycle()
    val health by vm.healthState.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()

    var customAllergen by remember { mutableStateOf("") }
    var customExclusion by remember { mutableStateOf("") }

    var draftInitialized by remember { mutableStateOf(false) }
    var draftDirty by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(ConnectionMode.LOCAL_BACKEND) }
    var backendUrl by remember { mutableStateOf("http://127.0.0.1:18790") }
    var lanToken by remember { mutableStateOf("") }
    var directUrl by remember { mutableStateOf("https://api.openai.com/v1") }
    var directKey by remember { mutableStateOf("") }
    var directModel by remember { mutableStateOf("gpt-6.2-sol") }
    var directEffort by remember { mutableStateOf(DirectReasoningEffort.LOW) }

    LaunchedEffect(connConfig) {
        val loaded = connConfig ?: return@LaunchedEffect
        if (!draftInitialized || !draftDirty) {
            mode = loaded.mode
            backendUrl = loaded.backendUrl
            lanToken = loaded.lanToken
            directUrl = loaded.directBaseUrl
            directKey = loaded.directApiKey
            directModel = loaded.directModel
            directEffort = loaded.directReasoningEffort
            draftInitialized = true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "口味档案与 AI 网关",
                    style = MaterialTheme.typography.headlineMedium,
                    color = t.textPrimary
                )
                Text(
                    text = "过敏原与忌口均在双端执行程序化硬拦截；凭据经 Android Keystore 硬件加密存储",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textSecondary
                )
            }
        }

        // 1. 界面外观主题 Bento 卡（21st.dev 曜石暗色 / 纯净浅色 / 跟随系统）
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
                    Column {
                        Text("界面视觉外观", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                        Text("适配 OriginOS 6 高刷屏深浅双色体系", style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                    }
                }
                SegmentedPillSwitch(
                    options = AppThemeMode.entries,
                    selected = themeMode,
                    labelProvider = { it.label },
                    onSelect = { vm.setThemeMode(it) }
                )
            }
        }

        // 2. AI 后端双模连接中心（提前到靠上位置，方便用户直连调试）
        item {
            BentoCard(
                borderColor = if (health.connected == true) t.emerald.copy(alpha = 0.4f) else t.borderStrong,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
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
                            Text("AI 模型网关", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                            Text("支持电脑本地后端或手机独立 API 直连", style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                        }
                    }
                    PulsingStatusPill(
                        connected = health.connected,
                        checking = health.checking,
                        text = when {
                            health.checking -> "检测中"
                            health.connected == true -> "已连通"
                            else -> "未连通"
                        }
                    )
                }

                SegmentedPillSwitch(
                    options = listOf(ConnectionMode.LOCAL_BACKEND, ConnectionMode.DIRECT_API),
                    selected = mode,
                    labelProvider = {
                        if (it == ConnectionMode.LOCAL_BACKEND) "电脑本地后端 (推荐)" else "自定义 API 直连"
                    },
                    onSelect = {
                        mode = it
                        draftDirty = true
                    }
                )

                if (mode == ConnectionMode.LOCAL_BACKEND) {
                    CraftTextField(
                        value = backendUrl,
                        onValueChange = {
                            backendUrl = it
                            draftDirty = true
                        },
                        label = "本地后端地址（USB 填 127.0.0.1，Wi-Fi 填电脑局域网 IP）",
                        placeholder = "http://127.0.0.1:18790",
                        leadingIcon = Icons.Default.Link
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickPresetChip(
                            text = "一键填 USB 回环默认",
                            onClick = {
                                backendUrl = "http://127.0.0.1:18790"
                                lanToken = ""
                                draftDirty = true
                            }
                        )
                        QuickPresetChip(
                            text = "局域网地址示例",
                            onClick = {
                                backendUrl = "http://192.168.1.100:18790"
                                draftDirty = true
                            }
                        )
                    }

                    CraftTextField(
                        value = lanToken,
                        onValueChange = {
                            lanToken = it
                            draftDirty = true
                        },
                        label = "局域网访问口令（USB 模式留空，Wi-Fi 模式填电脑窗口显示的口令）",
                        placeholder = "USB 回环模式无需填写",
                        isPassword = true,
                        leadingIcon = Icons.Default.Key,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        )
                    )
                } else {
                    CraftTextField(
                        value = directUrl,
                        onValueChange = {
                            directUrl = it
                            draftDirty = true
                        },
                        label = "API 接口地址（强制 https://，自动兼容 /v1/chat/completions 与 /v1/responses）",
                        placeholder = "例如 https://api.deepseek.com 或中转站地址",
                        leadingIcon = Icons.Default.Link
                    )
                    CraftTextField(
                        value = directKey,
                        onValueChange = {
                            directKey = it
                            draftDirty = true
                        },
                        label = "API Key（点击右侧眼睛可核对输入，本地硬件加密保存）",
                        placeholder = "sk-...",
                        isPassword = true,
                        leadingIcon = Icons.Default.Key,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        )
                    )
                    CraftTextField(
                        value = directModel,
                        onValueChange = {
                            directModel = it
                            draftDirty = true
                        },
                        label = "模型名称",
                        placeholder = "如 gpt-6.2-sol / deepseek-chat / gpt-4o",
                        leadingIcon = Icons.Default.Tune
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "响应速度与思考深度（${directEffort.subtitle}）",
                            style = MaterialTheme.typography.labelMedium,
                            color = t.textSecondary
                        )
                        SegmentedPillSwitch(
                            options = DirectReasoningEffort.entries,
                            selected = directEffort,
                            labelProvider = { it.label },
                            onSelect = {
                                directEffort = it
                                draftDirty = true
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

                GradientPrimaryButton(
                    text = when {
                        health.checking -> "正在发包检测连通性..."
                        mode == ConnectionMode.LOCAL_BACKEND -> "保存配置并测试后端连通性"
                        else -> "保存直连配置并测试 API 连通性"
                    },
                    icon = Icons.Default.NetworkCheck,
                    enabled = draftInitialized && !health.checking,
                    onClick = {
                        draftDirty = false
                        vm.updateConnectionConfig(
                            ConnectionConfig(
                                mode = mode,
                                backendUrl = backendUrl,
                                lanToken = lanToken,
                                directBaseUrl = directUrl,
                                directApiKey = directKey,
                                directModel = directModel,
                                directReasoningEffort = directEffort
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    height = 48.dp,
                    cornerRadius = 14.dp
                )
            }
        }

        // 3. 个人过敏原、忌口与厨房偏好 Bento 组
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
                            Column {
                                Text(
                                    text = "过敏原红线（已选 ${profile.allergens.size} 项）",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = t.textPrimary
                                )
                                Text(
                                    text = "包含衍生酱料（花生油、蚝油、黄油等）整道菜硬性剔除",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textSecondary
                                )
                            }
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
                            placeholder = "输入自定义过敏原（如：芒果、奇异果）",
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
                            title = "个人忌口（已选 ${profile.excludedFoods.size} 项）",
                            subtitle = "不爱吃的食材与调料同样不会出现在推荐菜谱中"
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
                            placeholder = "输入自定义忌口（如：苦瓜、芹菜）",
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
                            Column {
                                Text("口味强度与烹饪时长", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                                Text("定制单道菜辣度等级与最长耗时预算", style = MaterialTheme.typography.bodySmall, color = t.textSecondary)
                            }
                        }

                        Text("辣度偏好", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        SegmentedPillSwitch(
                            options = spiceLevels,
                            selected = profile.spiceLevel,
                            labelProvider = { it },
                            onSelect = { vm.setSpiceLevel(it) }
                        )

                        Text("单道菜耗时上限", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                        SegmentedPillSwitch(
                            options = timeOptions,
                            selected = profile.maxMinutes,
                            labelProvider = { "${it}分钟" },
                            onSelect = { vm.setMaxMinutes(it) }
                        )
                    }
                }

                // 偏好菜系、饮食目标与现有厨具
                item {
                    BentoCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeaderRow(
                            title = "偏好菜系 · 健康目标 · 厨房设备",
                            subtitle = "仅推荐你现有厨具即可完成的菜式"
                        )

                        Text("偏好菜系（可多选）", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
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
                        Text("饮食目标（可多选）", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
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
                        Text("现有厨具", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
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
            fontWeight = FontWeight.SemiBold,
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
