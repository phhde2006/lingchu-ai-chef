package com.lingchu.aichef.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lingchu.aichef.data.ConnectionConfig
import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.ProfileLoadState
import com.lingchu.aichef.ui.MainViewModel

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
    val profState by vm.profileState.collectAsStateWithLifecycle()
    val connConfig by vm.connectionConfig.collectAsStateWithLifecycle()
    val health by vm.healthState.collectAsStateWithLifecycle()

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

    // 仅在首次加载完成或草稿未被用户改动时同步持久化配置，绝不冲掉用户正在输入的内容
    LaunchedEffect(connConfig) {
        val loaded = connConfig ?: return@LaunchedEffect
        if (!draftInitialized || !draftDirty) {
            mode = loaded.mode
            backendUrl = loaded.backendUrl
            lanToken = loaded.lanToken
            directUrl = loaded.directBaseUrl
            directKey = loaded.directApiKey
            directModel = loaded.directModel
            draftInitialized = true
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "个人口味与厨房档案",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "已选过敏原与忌口将作为硬过滤条件；使用市售复合调味酱料前仍请核对配料表",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when (val st = profState) {
            is ProfileLoadState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            is ProfileLoadState.Error -> {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(st.message, color = MaterialTheme.colorScheme.onErrorContainer)
                            Button(onClick = { vm.resetCorruptedProfile() }) {
                                Text("重置并重新设置口味档案")
                            }
                        }
                    }
                }
            }
            is ProfileLoadState.Ready -> {
                val profile = st.profile

                // 过敏原
                item {
                    SectionCard(title = "过敏原（硬性排除）") {
                        val allItems = mergeDisplayOptions(commonAllergens, profile.allergens)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            allItems.forEach { item ->
                                val selected = profile.allergens.any { it.equals(item, ignoreCase = true) }
                                FilterChip(
                                    selected = selected,
                                    onClick = { vm.toggleAllergen(item) },
                                    label = { Text(item) },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Default.Check, contentDescription = null) }
                                    } else null
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customAllergen,
                                onValueChange = { if (it.length <= 30) customAllergen = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("自定义过敏原") }
                            )
                            IconButton(onClick = {
                                val c = customAllergen.trim()
                                if (c.isNotEmpty()) {
                                    vm.addCustomAllergen(c)
                                    customAllergen = ""
                                }
                            }) {
                                Icon(Icons.Default.Add, contentDescription = "添加过敏原")
                            }
                        }
                    }
                }

                // 忌口
                item {
                    SectionCard(title = "个人忌口") {
                        val allItems = mergeDisplayOptions(commonExclusions, profile.excludedFoods)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            allItems.forEach { item ->
                                val selected = profile.excludedFoods.any { it.equals(item, ignoreCase = true) }
                                FilterChip(
                                    selected = selected,
                                    onClick = { vm.toggleExcludedFood(item) },
                                    label = { Text(item) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customExclusion,
                                onValueChange = { if (it.length <= 30) customExclusion = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("自定义忌口") }
                            )
                            IconButton(onClick = {
                                val c = customExclusion.trim()
                                if (c.isNotEmpty()) {
                                    vm.addCustomExcludedFood(c)
                                    customExclusion = ""
                                }
                            }) {
                                Icon(Icons.Default.Add, contentDescription = "添加忌口")
                            }
                        }
                    }
                }

                // 辣度与时长
                item {
                    SectionCard(title = "辣度与单道菜时长上限") {
                        Text("辣度接受度", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            spiceLevels.forEach { level ->
                                FilterChip(
                                    selected = profile.spiceLevel == level,
                                    onClick = { vm.setSpiceLevel(level) },
                                    label = { Text(level) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("期望时长", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            timeOptions.forEach { min ->
                                FilterChip(
                                    selected = profile.maxMinutes == min,
                                    onClick = { vm.setMaxMinutes(min) },
                                    label = { Text("${min}分钟内") }
                                )
                            }
                        }
                    }
                }

                // 菜系、目标、厨具
                item {
                    SectionCard(title = "偏好菜系 · 饮食目标 · 现有厨具") {
                        Text("偏好菜系（不选表示不限）", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cuisineOptions.forEach { c ->
                                val sel = profile.cuisines.any { it.equals(c, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = { vm.toggleCuisine(c) },
                                    label = { Text(c) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("健康目标（不选表示常规家常）", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            goalOptions.forEach { g ->
                                val sel = profile.goals.any { it.equals(g, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = { vm.toggleGoal(g) },
                                    label = { Text(g) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("现有厨具", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            equipmentOptions.forEach { eq ->
                                val sel = profile.equipment.any { it.equals(eq, ignoreCase = true) }
                                FilterChip(
                                    selected = sel,
                                    onClick = { vm.toggleEquipment(eq) },
                                    label = { Text(eq) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { HorizontalDivider() }

        // 双模后端连接配置
        item {
            SectionCard(title = "AI 后端连接设置（双模式）") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == ConnectionMode.LOCAL_BACKEND,
                        onClick = {
                            mode = ConnectionMode.LOCAL_BACKEND
                            draftDirty = true
                        },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("电脑本地后端 (推荐)") }
                    SegmentedButton(
                        selected = mode == ConnectionMode.DIRECT_API,
                        onClick = {
                            mode = ConnectionMode.DIRECT_API
                            draftDirty = true
                        },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("自定义 API 直连") }
                }

                if (mode == ConnectionMode.LOCAL_BACKEND) {
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = {
                            backendUrl = it
                            draftDirty = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("后端地址（USB 用 127.0.0.1，Wi-Fi 填电脑局域网 IP）") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            backendUrl = "http://127.0.0.1:18790"
                            lanToken = ""
                            draftDirty = true
                        }) {
                            Text("USB 联调默认")
                        }
                        OutlinedButton(onClick = {
                            backendUrl = "http://192.168.1.100:18790"
                            draftDirty = true
                        }) {
                            Text("局域网示例")
                        }
                    }
                    OutlinedTextField(
                        value = lanToken,
                        onValueChange = {
                            lanToken = it
                            draftDirty = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        label = { Text("局域网访问口令（USB 模式留空，局域网模式必填）") }
                    )
                    Text(
                        text = "安全说明：正式包默认仅放行 USB 回环 (127.0.0.1) 与 HTTPS 隧道；如需家庭 Wi-Fi 明文局域网连接，请安装「局域网版」并运行电脑上的局域网模式脚本。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = directUrl,
                        onValueChange = {
                            directUrl = it
                            draftDirty = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Responses API Base URL（强制要求 https://）") }
                    )
                    OutlinedTextField(
                        value = directKey,
                        onValueChange = {
                            directKey = it
                            draftDirty = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                        label = { Text("API Key（Android Keystore 硬件加密存储，禁系统备份）") }
                    )
                    OutlinedTextField(
                        value = directModel,
                        onValueChange = {
                            directModel = it
                            draftDirty = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("模型名称（默认 gpt-6.2-sol）") }
                    )
                }

                Text(
                    text = "当前状态：${health.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = when (health.connected) {
                        true -> MaterialTheme.colorScheme.secondary
                        false -> MaterialTheme.colorScheme.error
                        null -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                Button(
                    onClick = {
                        draftDirty = false
                        vm.updateConnectionConfig(
                            ConnectionConfig(
                                mode = mode,
                                backendUrl = backendUrl,
                                lanToken = lanToken,
                                directBaseUrl = directUrl,
                                directApiKey = directKey,
                                directModel = directModel
                            )
                        )
                    },
                    enabled = draftInitialized,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (mode == ConnectionMode.LOCAL_BACKEND) "保存配置并测试后端连通性" else "保存直连配置并校验格式")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}
