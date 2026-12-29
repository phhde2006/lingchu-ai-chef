package com.lingchu.aichef.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import android.Manifest
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.lingchu.aichef.data.PantryCatalog
import com.lingchu.aichef.data.PantryFood
import com.lingchu.aichef.data.RecommendationLimits
import com.lingchu.aichef.ui.components.BentoCard
import com.lingchu.aichef.ui.components.ContinueCooking
import com.lingchu.aichef.ui.components.needsCompactControls
import com.lingchu.aichef.ui.EditableIngredient
import com.lingchu.aichef.ui.MainViewModel
import com.lingchu.aichef.ui.theme.AppThemeMode
import com.lingchu.aichef.ui.theme.LingChuDesign
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun PantryScanScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val c = pantryColors
    val dark = LingChuDesign.tokens.isDark
    val health by vm.healthState.collectAsStateWithLifecycle()
    val recognizing by vm.recognizing.collectAsStateWithLifecycle()
    val ingredients by vm.ingredients.collectAsStateWithLifecycle()
    val omitted by vm.omitted.collectAsStateWithLifecycle()
    val previewBytes by vm.previewBytes.collectAsStateWithLifecycle()
    val notice by vm.scanNotice.collectAsStateWithLifecycle()
    val progress by vm.cookingProgress.collectAsStateWithLifecycle()
    val shoppingList by vm.shoppingList.collectAsStateWithLifecycle()
    val mealSize = ingredients.count { it.id !in omitted }
    val mealLimit = RecommendationLimits.INGREDIENTS
    val separateBasketActions = needsCompactControls() && ingredients.size >= 2
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var manualPickMode by rememberSaveable { mutableStateOf(false) }
    val selecting = manualPickMode || ingredients.size > mealLimit || omitted.isNotEmpty()
    val selectedNames = remember(ingredients) { ingredients.mapTo(hashSetOf()) { PantryCatalog.identity(it.name) } }

    var showCamera by remember { mutableStateOf(false) }
    var permissionDeniedTip by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.recognizeFromUri(uri)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDeniedTip = !granted
        showCamera = granted
    }

    fun add(raw: String) {
        val value = raw.trim()
        hint = when {
            value.isBlank() -> "请先输入食材名称"
            value.length > 40 -> "食材名不能超过 40 个字"
            vm.addManualIngredient(value) -> {
                name = ""
                null
            }
            else -> "食材篮里已经有了。"
        }
    }

    fun toggle(food: PantryFood) {
        // Both pickers use the current basket, even on consecutive taps before recomposition.
        val key = PantryCatalog.identity(food.name)
        val existing = vm.ingredients.value.firstOrNull { PantryCatalog.identity(it.name) == key }
        if (existing != null) {
            vm.removeIngredient(existing.id)
        } else if (name.isBlank() || PantryCatalog.choices(name).any { it.photo == food.photo }) {
            add(food.name)
            return
        } else {
            // Browsing another food in the catalog should keep an unrelated draft intact.
            vm.addManualIngredient(food.name)
        }
        hint = null
    }

    // Bring the visible result back into view even if the user scrolled while waiting.
    LaunchedEffect(notice, recognizing) {
        if (notice != null && listState.firstVisibleItemIndex > 1) listState.animateScrollToItem(1)
    }

    Column(
        Modifier.fillMaxSize().background(c.paper).imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).widthIn(max = 620.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, top = 5.dp, end = 16.dp, bottom = 8.dp)
        ) {
            item(key = "header") {
                PantryHeader(
                    health, onOpenSettings, vm::openChefSheet,
                    continuation = progress?.let { saved -> { ContinueCooking(vm, saved) } }
                )
                Spacer(Modifier.height(8.dp))
                CaptureBar(
                    enabled = !recognizing,
                    camera = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionDeniedTip = false
                            showCamera = true
                        } else {
                            permission.launch(Manifest.permission.CAMERA)
                        }
                    },
                    album = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                )
                Spacer(Modifier.height(10.dp))
            }
            if (permissionDeniedTip) {
                item(key = "permission") {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("未开启相机权限，可改用相册选图。", Modifier.weight(1f), color = c.warning, fontSize = 14.sp)
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                })
                            }
                        }) { Text("去设置", color = c.active) }
                        IconButton(onClick = { permissionDeniedTip = false }) {
                            Icon(Icons.Default.Close, "关闭权限提示", tint = c.muted)
                        }
                    }
                }
            }
            if (recognizing || previewBytes != null || notice != null) {
                item(key = "recognition") {
                    ScanFeedback(previewBytes, recognizing, notice, vm::dismissScanNotice)
                }
            }
            item(key = "add") {
                QuickPantryPicker(
                    name = name, changeName = { name = it; hint = null },
                    hint = hint, selected = selectedNames,
                    add = ::add, toggle = ::toggle, openCatalog = { showCatalog = true }
                )
                Spacer(Modifier.height(10.dp))
            }
            item(key = "basket") {
                val basketTitle = "食材篮（${ingredients.size}）"
                if (separateBasketActions) PantrySectionTitle(basketTitle)
                Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!separateBasketActions) PantrySectionTitle(basketTitle, Modifier.weight(1f))
                    if (ingredients.size >= 2) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .background(if (selecting) c.wash else Color.Transparent)
                                .clickable(role = Role.Button) {
                                    if (selecting && omitted.isEmpty() && ingredients.size <= mealLimit) {
                                        manualPickMode = false
                                    } else {
                                        manualPickMode = true
                                    }
                                }
                                .heightIn(min = 38.dp).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val pickLabel = if (selecting) "挑今晚用（$mealSize）" else "挑今晚用"
                            Text(
                                pickLabel,
                                color = if (selecting) c.active else c.muted,
                                fontFamily = pantryTextFor(pickLabel),
                                fontSize = 13.5.sp
                            )
                        }
                        Spacer(if (separateBasketActions) Modifier.weight(1f) else Modifier.width(4.dp))
                    }
                    if (ingredients.isNotEmpty()) {
                        Row(
                            Modifier.clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button) { confirmClear = true }
                                .heightIn(min = 42.dp).padding(horizontal = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(19.dp), tint = c.muted)
                            Spacer(Modifier.width(5.dp))
                            Text("清空", color = c.muted, fontFamily = pantryTextFor("清空"), fontSize = 14.sp)
                        }
                    }
                }
            }
            if (ingredients.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "拍照识别，或点选上方食材。", Modifier.fillMaxWidth().padding(vertical = 13.dp),
                        color = c.muted, fontSize = 14.sp
                    )
                }
            }
            if (selecting) {
                item(key = "meal") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (mealSize > mealLimit) "本餐已选 $mealSize 种，最多 $mealLimit 种"
                            else "今晚用 $mealSize / ${ingredients.size} 种，未选留在篮里",
                            Modifier.weight(1f),
                            color = if (mealSize > mealLimit) c.error else c.muted,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = { vm.selectAllIngredients(mealSize < ingredients.size) }) {
                            Text(if (mealSize < ingredients.size) "全选" else "取消全选", color = c.active)
                        }
                    }
                }
            }
            items(ingredients, key = { it.id }) { ingredient ->
                BasketRow(
                    item = ingredient, selecting = selecting, included = ingredient.id !in omitted,
                    toggle = { vm.toggleMealIngredient(ingredient.id) },
                    edit = { editingId = ingredient.id },
                    remove = { vm.removeIngredient(ingredient.id); hint = null }
                )
            }
        }

        Box(Modifier.widthIn(max = 620.dp).fillMaxWidth()) {
            RecommendBar(mealSize, mealLimit, recognizing, vm::selectMeals)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false }, containerColor = c.paper,
            title = { Text("清空食材篮？", color = c.ink, fontWeight = FontWeight.Bold) },
            text = { Text("将移除篮里的全部 ${ingredients.size} 种食材，包括今晚不用的食材。", color = c.ink) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearIngredients()
                    manualPickMode = false
                    hint = null
                    confirmClear = false
                }) { Text("清空", color = c.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消", color = c.muted) } }
        )
    }
    if (showCatalog) {
        PantryCatalogScreen(name, selectedNames, ::toggle) { showCatalog = false }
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
    ingredients.firstOrNull { it.id == editingId }?.let { target ->
        var editName by rememberSaveable(target.id) { mutableStateOf(target.name) }
        val error = when {
            editName.isBlank() -> "请输入食材名"
            editName.trim().length > 40 -> "食材名不能超过 40 个字"
            ingredients.any { it.id != target.id && PantryCatalog.identity(it.name) == PantryCatalog.identity(editName) } ->
                "食材篮里已有这一项"
            else -> null
        }
        AlertDialog(
            onDismissRequest = { editingId = null }, containerColor = c.paper,
            title = { Text("编辑食材", color = c.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PantryField(editName, { editName = it }, "食材名", Modifier.fillMaxWidth())
                    if (error != null) Text(error, color = c.error, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = error == null,
                    onClick = { if (vm.updateIngredient(target.id, editName)) editingId = null }
                ) { Text("保存", color = if (error == null) c.active else c.muted) }
            },
            dismissButton = {
                TextButton(onClick = { editingId = null }) { Text("取消", color = c.muted) }
            }
        )
    }
}

@Composable
private fun ScanFeedback(bytes: ByteArray?, busy: Boolean, notice: String?, dismiss: () -> Unit) {
    val c = pantryColors
    val failure = notice?.contains("失败") == true
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(14.dp))
            .background(c.wash).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (bytes != null) {
            AsyncImage(bytes, "食材照片预览", Modifier.size(54.dp).clip(RoundedCornerShape(11.dp)),
                contentScale = ContentScale.Crop)
        }
        if (busy) CircularProgressIndicator(Modifier.size(19.dp), color = c.active, strokeWidth = 2.dp)
        Text(
            if (busy) "正在识别食材…" else notice.orEmpty(), Modifier.weight(1f),
            color = if (failure) c.error else c.ink, fontSize = 14.sp, lineHeight = 21.sp
        )
        if (!busy) {
            IconButton(onClick = dismiss) { Icon(Icons.Default.Close, "收起识别结果", tint = c.muted) }
        }
    }
}

@Composable
private fun BasketRow(
    item: EditableIngredient,
    selecting: Boolean,
    included: Boolean,
    toggle: () -> Unit,
    edit: () -> Unit,
    remove: () -> Unit
) {
    val c = pantryColors
    val food = remember(item.name) { PantryCatalog.photoFor(item.name) }
    val dimmed = selecting && !included
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = selecting, role = Role.Checkbox, onClick = toggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selecting) {
            Checkbox(
                checked = included, onCheckedChange = { toggle() },
                colors = CheckboxDefaults.colors(checkedColor = c.button, checkmarkColor = Color.White)
            )
        }
        if (food != null) {
            PantryThumbnail(food, Modifier.size(50.dp))
        } else {
            Box(Modifier.size(50.dp).background(c.wash, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Eco, null, Modifier.size(25.dp), tint = c.active)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.name, color = if (dimmed) c.muted else c.ink, fontSize = 16.sp, lineHeight = 22.sp,
                fontFamily = pantryTextFor(item.name),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (dimmed) {
                Text("今晚不用（留在篮里）", color = c.muted, fontSize = 12.sp, lineHeight = 16.sp)
            } else if (item.category.isNotBlank()) Text(
                item.category,
                color = c.muted, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (item.needsReview) {
                Text("待核对", fontWeight = FontWeight.Medium, color = c.warning, fontSize = 13.sp)
            }
        }
        IconButton(onClick = edit) {
            Icon(Icons.Outlined.Edit, "修改${item.name}", tint = c.muted, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = remove) {
            Icon(Icons.Default.Close, "移除${item.name}", tint = c.muted, modifier = Modifier.size(21.dp))
        }
    }
    HorizontalDivider(color = c.line.copy(alpha = 0.66f), thickness = 0.75.dp)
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
                            text = "对准食材拍摄",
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
                            capturing -> "拍摄中..."
                            !cameraReady -> "初始化中..."
                            else -> "轻触拍照"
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
