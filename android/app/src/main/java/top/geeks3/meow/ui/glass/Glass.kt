package top.geeks3.meow.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

// ---------- 配色 ----------

@Immutable
data class GlassColors(
    val dark: Boolean,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val danger: Color,
    val success: Color,
    /** 玻璃表面的叠色：亮色模式偏白，暗色模式偏黑，保证文字可读 */
    val surface: Color,
    val surfaceStrong: Color,
    /** 玻璃内的凹陷区域（正文块、输入框） */
    val inset: Color,
    val outline: Color,
    /** 页面背景 */
    val background: Color,
    /** 内容卡片（不透明，不取样背景） */
    val card: Color,
)

val LocalGlassColors = staticCompositionLocalOf {
    GlassColors(false, Color.Black, Color.Gray, Color.Blue, Color.Red, Color.Green, Color.White, Color.White, Color.White, Color.Gray, Color.White, Color.White)
}

@Composable
fun rememberGlassColors(dark: Boolean = isSystemInDarkTheme()): GlassColors = remember(dark) {
    if (dark) GlassColors(
        dark = true,
        text = Color(0xFFF8FAFC),
        secondary = Color(0xFF9AA6B8),
        accent = Color(0xFF3D9BFF),
        danger = Color(0xFFFF6B6B),
        success = Color(0xFF30D158),
        surface = Color(0xFF12161F).copy(alpha = 0.42f),
        surfaceStrong = Color(0xFF12161F).copy(alpha = 0.62f),
        inset = Color(0xFF22262F),
        outline = Color.White.copy(alpha = 0.08f),
        background = Color(0xFF0B0D12),
        card = Color(0xFF16191F),
    ) else GlassColors(
        dark = false,
        text = Color(0xFF0F172A),
        secondary = Color(0xFF5B6678),
        accent = Color(0xFF0A7CFF),
        danger = Color(0xFFE5484D),
        success = Color(0xFF1FA855),
        surface = Color.White.copy(alpha = 0.45f),
        surfaceStrong = Color.White.copy(alpha = 0.7f),
        inset = Color(0xFFF2F4F7),
        outline = Color(0xFF0F172A).copy(alpha = 0.07f),
        background = Color(0xFFF7F8FA),
        card = Color.White,
    )
}

// ---------- 背景与层级 ----------

/** 页面背景层：页面里的玻璃卡片从这里取样。 */
val LocalBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }

/** 整屏内容层（背景 + 页面）：底部标签栏、弹窗等浮在页面之上的玻璃从这里取样。 */
val LocalRootBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }

/** 纯色页面背景。（彩色光斑背景已去掉：卡片不再取样背景，渲染开销更低） */
@Composable
fun GlassBackground(modifier: Modifier = Modifier) {
    val c = LocalGlassColors.current
    Box(modifier.fillMaxSize().background(c.background))
}

class OverlayHost {
    val entries = mutableStateListOf<@Composable () -> Unit>()
}

val LocalOverlayHost = staticCompositionLocalOf { OverlayHost() }

/**
 * 玻璃界面的根布局：
 * - content 画在背景之上并被记录为 [LocalRootBackdrop]；
 * - chrome（标签栏、提示条）和弹窗浮在最上层，可以折射下面的整屏内容。
 */
@Composable
fun GlassRoot(
    chrome: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = rememberGlassColors()
    val background = rememberLayerBackdrop()
    val root = rememberLayerBackdrop()
    val overlays = remember { OverlayHost() }
    CompositionLocalProvider(
        LocalGlassColors provides colors,
        LocalContentColor provides colors.text,
        LocalOverlayHost provides overlays,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(root)) {
                GlassBackground(Modifier.layerBackdrop(background))
                CompositionLocalProvider(LocalBackdrop provides background) { content() }
            }
            CompositionLocalProvider(LocalBackdrop provides root, LocalRootBackdrop provides root) {
                chrome()
                overlays.entries.forEach { it() }
            }
        }
    }
}

// ---------- 玻璃表面 ----------

/**
 * 通用玻璃材质。[refraction] 为边缘折射强度（0 表示只做毛玻璃，列表中的大量卡片用它以节省性能）。
 */
fun Modifier.glass(
    backdrop: Backdrop,
    shape: androidx.compose.ui.graphics.Shape,
    surface: Color,
    blurRadius: Dp = 16.dp,
    refraction: Dp = 0.dp,
    tint: Color = Color.Unspecified,
    shadow: Boolean = true,
    /** 把这块玻璃自身导出为取样层，供里面的玻璃按钮折射 */
    exported: LayerBackdrop? = null,
): Modifier = drawBackdrop(
    backdrop = backdrop,
    exportedBackdrop = exported,
    shape = { shape },
    effects = {
        vibrancy()
        blur(blurRadius.toPx())
        if (refraction > 0.dp) lens(refraction.toPx() / 2f, refraction.toPx())
    },
    shadow = if (shadow) ({ Shadow(radius = 16.dp, color = Color.Black.copy(alpha = 0.08f)) }) else null,
    onDrawSurface = {
        if (tint.isSpecified) {
            drawRect(tint, blendMode = BlendMode.Hue)
            drawRect(tint.copy(alpha = 0.78f))
        } else {
            drawRect(surface)
        }
    },
)

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    padding: Dp = 16.dp,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.card(corner).padding(padding), content = content)
}

/**
 * 内容卡片：不透明表面 + 细描边 + 很淡的投影。
 * 卡片背后只有纯色背景，取样折射没有视觉收益，用普通表面省下每张卡片的模糊开销。
 */
@Composable
fun Modifier.card(corner: Dp = 24.dp, color: Color = Color.Unspecified): Modifier {
    val c = LocalGlassColors.current
    val shape = RoundedRectangle(corner)
    return this
        .shadow(if (c.dark) 0.dp else 3.dp, shape, ambientColor = Color(0x14000000), spotColor = Color(0x1F000000))
        .clip(shape)
        .background(if (color.isSpecified) color else c.card)
        .border(0.5.dp, c.outline, shape)
}

/** 轻量圆形图标按钮：不取样背景，用在列表卡片里。 */
@Composable
fun PlainIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color = Color.Unspecified,
    size: Dp = 34.dp,
) {
    val c = LocalGlassColors.current
    Box(
        modifier.size(size).clip(Capsule()).background(c.inset)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(size * 0.5f),
            tint = (if (iconTint.isSpecified) iconTint else c.secondary).copy(alpha = if (enabled) 1f else 0.4f))
    }
}

/** 玻璃内的凹陷块，用来放正文、验证码等。 */
fun Modifier.inset(color: Color, corner: Dp = 16.dp) = clip(RoundedRectangle(corner)).background(color)

// ---------- 按钮 ----------

/** 液态玻璃按钮：按下时放大、随手指形变并出现高光（改编自 Backdrop Catalog 的 LiquidButton）。 */
@Composable
fun LiquidButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.Unspecified,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 18.dp,
    backdrop: Backdrop = LocalBackdrop.current,
    content: @Composable RowScope.() -> Unit,
) {
    val c = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    Row(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    blur(2.dp.toPx())
                    lens(12.dp.toPx(), 24.dp.toPx())
                },
                layerBlock = {
                    val width = size.width
                    val h = size.height
                    val progress = highlight.pressProgress
                    val scale = lerp(1f, 1f + 4.dp.toPx() / h, progress)
                    val maxOffset = size.minDimension
                    val offset = highlight.offset
                    translationX = maxOffset * tanh(0.05f * offset.x / maxOffset)
                    translationY = maxOffset * tanh(0.05f * offset.y / maxOffset)
                    val maxDragScale = 4.dp.toPx() / h
                    val angle = atan2(offset.y, offset.x)
                    scaleX = scale + maxDragScale * abs(cos(angle) * offset.x / size.maxDimension) * (width / h).fastCoerceAtMost(1f)
                    scaleY = scale + maxDragScale * abs(sin(angle) * offset.y / size.maxDimension) * (h / width).fastCoerceAtMost(1f)
                    alpha = if (enabled) 1f else 0.5f
                },
                onDrawSurface = {
                    if (tint.isSpecified) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.78f))
                    } else {
                        drawRect(c.surface)
                    }
                },
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .then(if (enabled) highlight.modifier.then(highlight.gestureModifier) else Modifier)
            .height(height)
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (tint.isSpecified) Color.White else c.text) { content() }
    }
}

/** 主要操作按钮：带强调色的通栏玻璃按钮。 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    val c = LocalGlassColors.current
    LiquidButton(onClick, modifier.fillMaxWidth(), enabled = enabled, tint = if (danger) c.danger else c.accent, height = 52.dp) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Color.Unspecified) {
    LiquidButton(onClick, modifier.fillMaxWidth(), enabled = enabled, height = 52.dp) {
        Text(text, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = if (color.isSpecified) color else LocalContentColor.current)
    }
}

/** 圆形玻璃图标按钮。 */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconTint: Color = Color.Unspecified,
    size: Dp = 44.dp,
) {
    LiquidButton(onClick, modifier, enabled = enabled, height = size, horizontalPadding = 0.dp) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription, Modifier.size(20.dp), tint = if (iconTint.isSpecified) iconTint else LocalContentColor.current)
        }
    }
}

/** 文字链接样式的轻量按钮。 */
@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Color.Unspecified, enabled: Boolean = true) {
    val c = LocalGlassColors.current
    Text(
        text,
        color = (if (color.isSpecified) color else c.accent).copy(alpha = if (enabled) 1f else 0.4f),
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier
            .clip(Capsule())
            .clickable(enabled = enabled, interactionSource = null, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}

// ---------- 输入框 ----------

@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    capsule: Boolean = false,
) {
    val c = LocalGlassColors.current
    val focus = LocalFocusManager.current
    Column(modifier) {
        if (label != null) {
            Text(label, color = c.secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = c.text, fontSize = 16.sp),
            cursorBrush = SolidColor(c.accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType, imeAction = imeAction),
            // 「下一项」跳到下一个输入框；其他动作优先执行调用方的回调，否则收起键盘
            keyboardActions = KeyboardActions(
                onNext = { if (onImeAction != null) onImeAction() else focus.moveFocus(FocusDirection.Down) },
                onDone = { onImeAction?.invoke() ?: focus.clearFocus() },
                onGo = { onImeAction?.invoke() ?: focus.clearFocus() },
                onSearch = { onImeAction?.invoke() ?: focus.clearFocus() },
            ),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth()
                        .inset(c.inset, if (capsule) 26.dp else 16.dp)
                        .height(50.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    leading?.invoke()
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, color = c.secondary.copy(alpha = 0.75f), fontSize = 16.sp, maxLines = 1)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
    }
}

@Composable
fun ErrorText(text: String?) {
    if (text != null) Text(text, color = LocalGlassColors.current.danger, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
}

// ---------- 弹窗 ----------

/**
 * 玻璃弹窗：画在同一窗口的顶层，以折射下方内容（系统 Dialog 在独立窗口中，取不到背后的画面）。
 */
@Composable
fun GlassDialog(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val host = LocalOverlayHost.current
    val latestContent by rememberUpdatedState(content)
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestDismissible by rememberUpdatedState(dismissible)
    DisposableEffect(host) {
        val entry: @Composable () -> Unit = {
            DialogFrame({ if (latestDismissible) latestDismiss() }) { latestContent() }
        }
        host.entries += entry
        onDispose { host.entries -= entry }
    }
}

@Composable
private fun DialogFrame(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalGlassColors.current
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val panel = rememberLayerBackdrop()
    BackHandler(onBack = onDismiss)
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = if (c.dark) 0.45f else 0.22f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            .safeDrawingPadding()
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(visible, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut()) {
            Column(
                Modifier.widthIn(max = 420.dp).fillMaxWidth()
                    .glass(LocalRootBackdrop.current, RoundedRectangle(32.dp), c.surfaceStrong, blurRadius = 24.dp, refraction = 24.dp, exported = panel)
                    .clickable(interactionSource = null, indication = null) {} // 吃掉点击，避免穿透到遮罩关闭弹窗
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CompositionLocalProvider(LocalBackdrop provides panel) { content() }
            }
        }
    }
}

@Composable
fun DialogTitle(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LocalGlassColors.current.text)
}

@Composable
fun DialogText(text: String) {
    Text(text, fontSize = 15.sp, color = LocalGlassColors.current.secondary, style = LocalTextStyle.current.copy(lineHeight = 22.sp))
}

/** 弹窗底部的「取消 / 确认」按钮行。 */
@Composable
fun DialogButtons(confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false, busy: Boolean = false) {
    val c = LocalGlassColors.current
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LiquidButton(onDismiss, Modifier.weight(1f), enabled = !busy, height = 50.dp) {
            Text("取消", fontWeight = FontWeight.Medium)
        }
        LiquidButton(onConfirm, Modifier.weight(1f), enabled = !busy, tint = if (danger) c.danger else c.accent, height = 50.dp) {
            Text(if (busy) "请稍候…" else confirm, fontWeight = FontWeight.SemiBold)
        }
    }
}
