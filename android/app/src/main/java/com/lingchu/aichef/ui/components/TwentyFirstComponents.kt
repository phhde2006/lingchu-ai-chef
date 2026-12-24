package com.lingchu.aichef.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lingchu.aichef.R
import com.lingchu.aichef.ui.theme.LingChuDesign

/** 空间紧张时先省装饰和横向留白，保留可读的操作名称。 */
@Composable
internal fun needsCompactControls(): Boolean =
    LocalConfiguration.current.screenWidthDp < 380 || LocalDensity.current.fontScale > 1.2f

/** 21st.dev 标志性顶部环境微光画布，营造层次感而不干扰文字对比度 */
@Composable
fun AmbientMeshBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val t = LingChuDesign.tokens
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(t.canvas)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(t.glowPrimary, Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.06f),
                    radius = w * 0.72f
                ),
                center = Offset(w * 0.88f, h * 0.06f),
                radius = w * 0.72f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(t.glowSecondary, Color.Transparent),
                    center = Offset(w * 0.12f, h * 0.18f),
                    radius = w * 0.65f
                ),
                center = Offset(w * 0.12f, h * 0.18f),
                radius = w * 0.65f
            )
        }
        content()
    }
}

/** 21st.dev 质感 Bento 卡片：1dp 细描边、柔和圆角、可选按压弹性缩放反馈 */
@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = LingChuDesign.tokens.cardSurface,
    borderColor: Color = LingChuDesign.tokens.borderHairline,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed && enabled) 0.982f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "bentoScale"
    )
    val shape = RoundedCornerShape(cornerRadius)

    val cardMod = modifier
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (!LingChuDesign.tokens.isDark) {
                Modifier.shadow(
                    elevation = 2.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.04f),
                    spotColor = Color.Black.copy(alpha = 0.05f)
                )
            } else Modifier
        )
        .clip(shape)
        .background(containerColor, shape)
        .border(BorderStroke(borderWidth, borderColor), shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )

    Column(
        modifier = cardMod.padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** 渐变微光主按钮（21st.dev Primary CTA 胶囊/圆角风格） */
@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    cornerRadius: Dp = 16.dp
) {
    val t = LingChuDesign.tokens
    val compact = needsCompactControls()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "ctaScale"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .heightIn(min = height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = shape,
                ambientColor = t.accentSecondary.copy(alpha = 0.35f),
                spotColor = t.accentSecondary.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(
                brush = if (enabled) t.primaryGradient else SolidColor(t.subtleSurface),
                shape = shape
            )
            .border(
                width = 1.dp,
                color = if (enabled) Color.White.copy(alpha = 0.22f) else t.borderHairline,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = if (compact) 6.dp else 18.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null && !compact) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) Color.White else t.textMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (enabled) Color.White else t.textMuted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

/** 现代无切口输入框（替代生硬的 Material OutlinedTextField，内置密码明暗文眼睛切换） */
@Composable
fun CraftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    isPassword: Boolean = false,
    isError: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    cornerRadius: Dp = 14.dp
) {
    val t = LingChuDesign.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    var passwordVisible by remember { mutableStateOf(false) }

    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> t.danger
            focused -> t.accentPrimary
            else -> t.borderHairline
        },
        animationSpec = tween(180),
        label = "inputBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused) t.cardElevated else t.subtleSurface,
        animationSpec = tween(180),
        label = "inputBg"
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (focused) t.accentPrimary else t.textSecondary
            )
        }
        val shape = RoundedCornerShape(cornerRadius)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(shape)
                .background(bgColor, shape)
                .border(if (focused || isError) 1.5.dp else 1.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (focused) t.accentPrimary else t.textMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = t.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = singleLine,
                    maxLines = maxLines,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = t.textPrimary),
                    cursorBrush = SolidColor(t.accentPrimary),
                    visualTransformation = if (isPassword && !passwordVisible) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    interactionSource = interactionSource
                )
            }
            if (isPassword) {
                IconButton(
                    onClick = { passwordVisible = !passwordVisible },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (passwordVisible) "隐藏密钥" else "查看密钥",
                        tint = t.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

/** 21st.dev 胶囊分段切换器（Segmented Pill Tabs） */
@Composable
fun <T> SegmentedPillSwitch(
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LingChuDesign.tokens
    val outerShape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(outerShape)
            .background(t.subtleSurface, outerShape)
            .border(1.dp, t.borderHairline, outerShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) t.cardSurface else Color.Transparent,
                animationSpec = tween(200, easing = FastOutSlowInEasing),
                label = "segBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) t.textPrimary else t.textSecondary,
                animationSpec = tween(200),
                label = "segText"
            )
            val itemShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .then(
                        if (isSelected && !t.isDark) {
                            Modifier.shadow(2.dp, itemShape, ambientColor = Color.Black.copy(alpha = 0.08f))
                        } else Modifier
                    )
                    .clip(itemShape)
                    .background(pillBg, itemShape)
                    .then(
                        if (isSelected) Modifier.border(1.dp, t.borderStrong, itemShape) else Modifier
                    )
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelProvider(option),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class TagTone {
    ACCENT,
    EMERALD,
    DANGER,
    AMBER,
    NEUTRAL
}

/** 21st.dev 触感交互胶囊标签（替代默认生硬的 FilterChip / AssistChip） */
@Composable
fun InteractiveTagPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: TagTone = TagTone.ACCENT,
    showCheckWhenSelected: Boolean = true,
    leadingPrefix: String? = null
) {
    val t = LingChuDesign.tokens
    val activeFg = when (tone) {
        TagTone.ACCENT -> t.accentPrimary
        TagTone.EMERALD -> t.emerald
        TagTone.DANGER -> t.danger
        TagTone.AMBER -> t.amber
        TagTone.NEUTRAL -> t.textPrimary
    }
    val activeBg = when (tone) {
        TagTone.ACCENT -> t.accentSoftBg
        TagTone.EMERALD -> t.emeraldSoftBg
        TagTone.DANGER -> t.dangerSoftBg
        TagTone.AMBER -> t.amberSoftBg
        TagTone.NEUTRAL -> t.subtleSurface
    }

    val bg by animateColorAsState(
        targetValue = if (selected) activeBg else t.subtleSurface.copy(alpha = 0.72f),
        animationSpec = tween(160),
        label = "pillBg"
    )
    val border by animateColorAsState(
        targetValue = if (selected) activeFg.copy(alpha = 0.55f) else t.borderHairline,
        animationSpec = tween(160),
        label = "pillBorder"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else t.textSecondary,
        animationSpec = tween(160),
        label = "pillFg"
    )

    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, border, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (selected && showCheckWhenSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
        } else if (!leadingPrefix.isNullOrEmpty()) {
            Text(
                text = leadingPrefix,
                style = MaterialTheme.typography.labelMedium,
                color = t.textMuted
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg
        )
    }
}

/** 呼吸灯状态徽章（21st.dev Status Indicator Pill） */
@Composable
fun PulsingStatusPill(
    connected: Boolean?,
    checking: Boolean,
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val t = LingChuDesign.tokens
    val dotColor = when {
        checking -> t.amber
        connected == true -> t.emerald
        connected == false -> t.danger
        else -> t.textMuted
    }
    val pillBg = when {
        checking -> t.amberSoftBg
        connected == true -> t.emeraldSoftBg
        connected == false -> t.dangerSoftBg
        else -> t.subtleSurface
    }

    val infiniteTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(pillBg, shape)
            .border(1.dp, dotColor.copy(alpha = 0.35f), shape)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
            )
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = pulseAlpha * 0.28f))
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = dotColor,
            maxLines = 1
        )
    }
}

/** 21st.dev 流光骨架条（Shimmer Skeleton Box） */
@Composable
fun ShimmerBlock(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp
) {
    val t = LingChuDesign.tokens
    val transition = rememberInfiniteTransition(label = "shimmer")
    val offsetX by transition.animateFloat(
        initialValue = -400f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    val base = t.subtleSurface
    val highlight = if (t.isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.75f)
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(offsetX, 0f),
        end = Offset(offsetX + 320f, 120f)
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

/** 小型装饰圆角图标底座 */
@Composable
fun IconSquircle(
    icon: ImageVector,
    tint: Color = LingChuDesign.tokens.accentPrimary,
    containerColor: Color = LingChuDesign.tokens.accentSoftBg,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp
) {
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(containerColor, shape)
            .border(1.dp, tint.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/** 专属 Q 版 Gemini 平底锅煎蛋品牌/主厨头像组件 */
@Composable
fun GeminiChefAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
    showOnlineDot: Boolean = false
) {
    val t = LingChuDesign.tokens
    val shape = RoundedCornerShape(cornerRadius)
    Box(modifier = modifier.size(size)) {
        Image(
            painter = painterResource(id = R.drawable.img_gemini_chef),
            contentDescription = "灵厨",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .border(1.2.dp, t.accentPrimary.copy(alpha = 0.45f), shape)
        )
        if (showOnlineDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(t.canvas)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(t.emerald)
            )
        }
    }
}

/** 区域微标头（Micro Eyebrow + Title） */
@Composable
fun SectionHeaderRow(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val t = LingChuDesign.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = t.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textSecondary
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}
