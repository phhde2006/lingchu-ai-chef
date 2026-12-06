package com.lingchu.aichef.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lingchu.aichef.ui.EditableIngredient
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.CraftTextField
import com.lingchu.aichef.ui.components.GeminiChefAvatar
import com.lingchu.aichef.ui.components.GradientPrimaryButton
import com.lingchu.aichef.ui.components.IconSquircle
import com.lingchu.aichef.ui.components.InteractiveTagPill
import com.lingchu.aichef.ui.components.PulsingStatusPill
import com.lingchu.aichef.ui.components.SectionHeaderRow
import com.lingchu.aichef.ui.components.ShimmerBlock
import com.lingchu.aichef.ui.components.TagTone
import com.lingchu.aichef.ui.theme.AppThemeMode
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

private val quickStaples = listOf("鸡蛋", "西红柿", "土豆", "鸡胸肉", "嫩豆腐", "青椒", "洋葱", "大蒜", "五花肉", "生菜")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantryScanScreen(
    vm: MainViewModel,
    onOpenSettings: () -> Unit
) {
    val t = LingChuDesign.tokens
    val context = LocalContext.current
    val health by vm.healthState.collectAsStateWithLifecycle()
    val recognizing by vm.recognizing.collectAsStateWithLifecycle()
    val ingredients by vm.ingredients.collectAsStateWithLifecycle()
    val previewBytes by vm.previewBytes.collectAsStateWithLifecycle()
    val notice by vm.scanNotice.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val shoppingList by vm.shoppingList.collectAsStateWithLifecycle()
    val uncheckedShopCount = shoppingList.count { !it.checked }

    var showCamera by remember { mutableStateOf(false) }
    var permissionDeniedTip by remember { mutableStateOf(false) }
    var manualName by remember { mutableStateOf("") }
    var manualAmount by remember { mutableStateOf("") }
    var manualHint by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<EditableIngredient?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            vm.recognizeFromUri(uri, tempCaptureFile = null)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedTip = false
            showCamera = true
        } else {
            permissionDeniedTip = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 顶部 21st.dev 品牌栏（专属 Gemini 煎蛋徽标） + 买菜清单 + 主题切换 + 呼吸灯连接胶囊
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        GeminiChefAvatar(size = 44.dp, cornerRadius = 14.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(t.accentSoftBg)
                                        .border(1.dp, t.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "LINGCHU AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = t.accentPrimary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "今天想吃点什么？",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = t.textPrimary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        // 买菜清单入口图标（带待买角标）
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (uncheckedShopCount > 0) t.accentSoftBg else t.subtleSurface, CircleShape)
                                .border(
                                    1.dp,
                                    if (uncheckedShopCount > 0) t.accentPrimary.copy(alpha = 0.45f) else t.borderHairline,
                                    CircleShape
                                )
                                .clickable(role = Role.Button) { vm.openShoppingSheet() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = "打开买菜清单",
                                tint = if (uncheckedShopCount > 0) t.accentPrimary else t.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                            if (uncheckedShopCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 5.dp, end = 5.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(t.accentPrimary)
                                )
                            }
                        }

                        // 一键切换明暗模式
                        val iconShape = CircleShape
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(iconShape)
                                .background(t.subtleSurface, iconShape)
                                .border(1.dp, t.borderHairline, iconShape)
                                .clickable(role = Role.Button) {
                                    vm.setThemeMode(
                                        if (t.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (t.isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (t.isDark) "切换浅色模式" else "切换暗色模式",
                                tint = t.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        val badgeLabel = when {
                            health.checking -> "测活中"
                            health.connected == true -> "已就绪"
                            else -> "配网关"
                        }
                        PulsingStatusPill(
                            connected = health.connected,
                            checking = health.checking,
                            text = badgeLabel,
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            // 2. 21st.dev 非对称 Bento 双核心入口卡片（拍照主卡 + 相册副卡）
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 主视觉 Bento 卡：拍照识食材
                    val heroShape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .weight(1.22f)
                            .height(136.dp)
                            .clip(heroShape)
                            .background(t.heroCardGradient, heroShape)
                            .border(1.dp, t.accentPrimary.copy(alpha = 0.42f), heroShape)
                            .clickable(enabled = !recognizing, role = Role.Button) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    showCamera = true
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconSquircle(
                                icon = Icons.Default.CameraAlt,
                                tint = t.accentPrimary,
                                containerColor = t.accentSoftBg,
                                size = 42.dp,
                                iconSize = 22.dp
                            )
                            Column {
                                Text(
                                    text = "拍照识食材",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = t.textPrimary
                                )
                                Text(
                                    text = "拍冰箱或菜篮 · 秒级多物识别",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = t.textSecondary
                                )
                            }
                        }
                    }

                    // 副视觉 Bento 卡：相册选图
                    BentoCard(
                        modifier = Modifier
                            .weight(0.95f)
                            .height(136.dp),
                        enabled = !recognizing,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconSquircle(
                            icon = Icons.Default.PhotoLibrary,
                            tint = t.emerald,
                            containerColor = t.emeraldSoftBg,
                            size = 42.dp,
                            iconSize = 21.dp
                        )
                        Column {
                            Text(
                                text = "相册选图",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = t.textPrimary
                            )
                            Text(
                                text = "零存储权限安全选图",
                                style = MaterialTheme.typography.labelSmall,
                                color = t.textSecondary
                            )
                        }
                    }
                }
            }

            if (permissionDeniedTip) {
                item {
                    BentoCard(
                        containerColor = t.dangerSoftBg,
                        borderColor = t.danger.copy(alpha = 0.4f),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = "尚未授予相机权限。你可以直接使用右侧「相册选图」，或前往系统设置开启相机权限。",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.danger
                        )
                        TextButton(
                            onClick = {
                                runCatching {
                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                    }
                                    context.startActivity(intent)
                                }
                            },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("前往系统设置开启", color = t.danger, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. 视觉识别实时状态 / 流光骨架反馈卡
            if (recognizing || previewBytes != null || notice != null) {
                item {
                    val isErrorNotice = notice?.startsWith("识别失败") == true || notice?.startsWith("图片处理失败") == true
                    BentoCard(
                        containerColor = if (isErrorNotice) t.dangerSoftBg else t.cardElevated,
                        borderColor = when {
                            isErrorNotice -> t.danger.copy(alpha = 0.45f)
                            recognizing -> t.accentPrimary.copy(alpha = 0.5f)
                            else -> t.borderHairline
                        },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (previewBytes != null) {
                                AsyncImage(
                                    model = previewBytes,
                                    contentDescription = "食材照片预览",
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, t.borderStrong, RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (recognizing) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = t.accentPrimary
                                        )
                                        Text(
                                            text = "多模态视觉引擎正在解析食材...",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = t.accentPrimary
                                        )
                                    }
                                    ShimmerBlock(
                                        modifier = Modifier
                                            .fillMaxWidth(0.82f)
                                            .height(10.dp),
                                        cornerRadius = 5.dp
                                    )
                                } else if (!notice.isNullOrBlank()) {
                                    Text(
                                        text = notice!!,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isErrorNotice) t.danger else t.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. 手动补充与厨房常备快选 Bento 面板
            item {
                BentoCard(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SectionHeaderRow(
                        title = "手动添菜 · 常备快选",
                        subtitle = "点选常备食材或补充具体克重/个数"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CraftTextField(
                            value = manualName,
                            onValueChange = {
                                manualName = it
                                manualHint = null
                            },
                            placeholder = "食材名称（如：牛腩）",
                            modifier = Modifier.weight(1.35f)
                        )
                        CraftTextField(
                            value = manualAmount,
                            onValueChange = { manualAmount = it },
                            placeholder = "份量(选填)",
                            modifier = Modifier.weight(0.85f)
                        )
                        val addBtnShape = RoundedCornerShape(14.dp)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(addBtnShape)
                                .background(t.accentSoftBg, addBtnShape)
                                .border(1.dp, t.accentPrimary.copy(alpha = 0.45f), addBtnShape)
                                .clickable(role = Role.Button) {
                                    if (manualName.isBlank()) {
                                        manualHint = "请先输入食材名称"
                                    } else if (vm.addManualIngredient(manualName, manualAmount)) {
                                        manualName = ""
                                        manualAmount = ""
                                        manualHint = null
                                    } else {
                                        manualHint = "该食材已在清单中"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "添加食材",
                                tint = t.accentPrimary
                            )
                        }
                    }

                    if (!manualHint.isNullOrBlank()) {
                        Text(
                            text = manualHint!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = t.danger
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickStaples.forEach { staple ->
                            val alreadyIn = ingredients.any { it.name.equals(staple, ignoreCase = true) }
                            InteractiveTagPill(
                                text = staple,
                                selected = alreadyIn,
                                leadingPrefix = "+",
                                tone = TagTone.EMERALD,
                                onClick = {
                                    if (alreadyIn) {
                                        ingredients.firstOrNull { it.name.equals(staple, ignoreCase = true) }
                                            ?.let { vm.removeIngredient(it.id) }
                                    } else {
                                        vm.addManualIngredient(staple)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 5. 待用食材篮标题栏
            item {
                SectionHeaderRow(
                    title = "当前食材篮 (${ingredients.size})",
                    subtitle = if (ingredients.isEmpty()) "至少添加 1 样食材即可生成菜谱" else "点击铅笔可补充份量或修正名称",
                    trailing = {
                        if (ingredients.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { vm.clearIngredients() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = t.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "清空",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = t.textMuted
                                )
                            }
                        }
                    }
                )
            }

            if (ingredients.isEmpty()) {
                item {
                    BentoCard(
                        containerColor = t.subtleSurface.copy(alpha = 0.55f),
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            IconSquircle(
                                icon = Icons.Default.Kitchen,
                                tint = t.textSecondary,
                                containerColor = t.cardSurface,
                                size = 44.dp
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "食材篮还是空的",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = t.textPrimary
                                )
                                Text(
                                    text = "拍一张食材照，或点几枚上方常备菜标签马上开始",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                items(ingredients, key = { it.id }) { item ->
                    BentoCard(
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 分类色点底座
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(t.accentSoftBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item.name.take(1),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = t.accentPrimary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = t.textPrimary
                                    )
                                    if (item.amount.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(t.emeraldSoftBg)
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = item.amount,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = t.emerald
                                            )
                                        }
                                    }
                                    if (item.needsReview) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(t.amberSoftBg)
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.WarningAmber,
                                                contentDescription = null,
                                                tint = t.amber,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "待核对",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = t.amber
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textMuted
                                )
                            }
                            IconButton(
                                onClick = { editingItem = item },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "修改",
                                    tint = t.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { vm.removeIngredient(item.id) },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "移除",
                                    tint = t.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 底部主操作栏（悬浮胶囊上方）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            val ctaText = if (ingredients.isEmpty()) {
                "请先添加食材以生成菜谱"
            } else {
                "生成专属美味菜谱 · ${ingredients.size} 样食材"
            }
            GradientPrimaryButton(
                text = ctaText,
                icon = Icons.Default.AutoAwesome,
                enabled = ingredients.isNotEmpty() && !recognizing,
                onClick = { vm.recommendRecipes() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCamera) {
        CameraCaptureDialog(
            onDismiss = { showCamera = false },
            onCaptured = { uri, file ->
                showCamera = false
                vm.recognizeFromUri(uri, tempCaptureFile = file)
            }
        )
    }

    editingItem?.let { target ->
        var editName by remember(target.id) { mutableStateOf(target.name) }
        var editAmount by remember(target.id) { mutableStateOf(target.amount) }
        val nameValid = editName.trim().isNotEmpty()
        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = t.cardSurface,
            title = {
                Text("编辑食材明细", fontWeight = FontWeight.Bold, color = t.textPrimary)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CraftTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = "食材名称（必填）",
                        isError = !nameValid
                    )
                    CraftTextField(
                        value = editAmount,
                        onValueChange = { editAmount = it },
                        label = "份量（可选，如 2个 / 250g）",
                        placeholder = "例如：2个"
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nameValid,
                    onClick = {
                        if (vm.updateIngredient(target.id, editName, editAmount)) {
                            editingItem = null
                        }
                    }
                ) {
                    Text("保存修改", fontWeight = FontWeight.Bold, color = t.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) {
                    Text("取消", color = t.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun CameraCaptureDialog(
    onDismiss: () -> Unit,
    onCaptured: (Uri, File) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val sessionActive = remember { AtomicBoolean(true) }

    var cameraReady by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, previewView) {
        sessionActive.set(true)
        var boundProvider: ProcessCameraProvider? = null
        var boundPreview: Preview? = null
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)

        future.addListener({
            runCatching {
                val provider = future.get()
                if (!sessionActive.get()) return@runCatching
                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> throw IllegalStateException("未检测到可用摄像头，请返回使用「相册选图」")
                }
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                provider.unbind(preview, imageCapture)
                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                boundProvider = provider
                boundPreview = preview
                cameraReady = true
            }.onFailure { err ->
                if (sessionActive.get()) {
                    cameraReady = false
                    cameraError = err.message ?: "相机初始化失败，请改用「相册选图」"
                }
            }
        }, executor)

        onDispose {
            sessionActive.set(false)
            runCatching {
                boundPreview?.let { p -> boundProvider?.unbind(p, imageCapture) }
                    ?: boundProvider?.unbind(imageCapture)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { previewView }
            )

            // 取景框四角辅助准星 HUD
            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(260.dp)
            ) {
                val stroke = 3.dp.toPx()
                val arm = 28.dp.toPx()
                val c = Color.White.copy(alpha = 0.75f)
                // Top-left
                drawLine(c, Offset(0f, 0f), Offset(arm, 0f), stroke, StrokeCap.Round)
                drawLine(c, Offset(0f, 0f), Offset(0f, arm), stroke, StrokeCap.Round)
                // Top-right
                drawLine(c, Offset(size.width, 0f), Offset(size.width - arm, 0f), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width, 0f), Offset(size.width, arm), stroke, StrokeCap.Round)
                // Bottom-left
                drawLine(c, Offset(0f, size.height), Offset(arm, size.height), stroke, StrokeCap.Round)
                drawLine(c, Offset(0f, size.height), Offset(0f, size.height - arm), stroke, StrokeCap.Round)
                // Bottom-right
                drawLine(c, Offset(size.width, size.height), Offset(size.width - arm, size.height), stroke, StrokeCap.Round)
                drawLine(c, Offset(size.width, size.height), Offset(size.width, size.height - arm), stroke, StrokeCap.Round)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                // 顶部半透明胶囊提示栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "关闭相机", tint = Color.White)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "将食材置于取景框内，支持一次拍多种食材",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(42.dp))
                }

                if (cameraError != null) {
                    BentoCard(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        containerColor = Color(0xEB1F1214),
                        borderColor = Color(0xFFF87171)
                    ) {
                        Text(cameraError!!, color = Color.White)
                        TextButton(onClick = onDismiss) {
                            Text("返回使用相册选图", color = Color(0xFFFB923C), fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 底部专业快门环按钮
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = when {
                            capturing -> "正在捕捉高清画面..."
                            !cameraReady -> "相机初始化中..."
                            else -> "轻触快门识别"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(3.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFFF97316), Color(0xFFEA580C))
                                ),
                                shape = CircleShape
                            )
                            .clickable(enabled = cameraReady && !capturing, role = Role.Button) {
                                capturing = true
                                cameraError = null
                                val photoFile = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                                imageCapture.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            capturing = false
                                            if (!sessionActive.get()) {
                                                runCatching { photoFile.delete() }
                                                return
                                            }
                                            onCaptured(Uri.fromFile(photoFile), photoFile)
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            capturing = false
                                            runCatching { photoFile.delete() }
                                            if (sessionActive.get()) {
                                                cameraError = "拍照失败：${exception.message ?: "请重试或改用相册选图"}"
                                            }
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "拍照识别",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}
