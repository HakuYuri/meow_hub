package top.geeks3.meow.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.geeks3.meow.ui.glass.DialogButtons
import top.geeks3.meow.ui.glass.DialogText
import top.geeks3.meow.ui.glass.DialogTitle
import top.geeks3.meow.ui.glass.ErrorText
import top.geeks3.meow.ui.glass.GlassDialog
import top.geeks3.meow.ui.glass.LocalBackdrop
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.glass

/** 底部悬浮标签栏占用的高度（不含系统导航栏）。 */
val TAB_BAR_SPACE = 96.dp

@Composable
fun MeowTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val accent = if (dark) Color(0xFF3D9BFF) else Color(0xFF0A7CFF)
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(primary = accent) else lightColorScheme(primary = accent),
        content = content,
    )
}

/**
 * 页面骨架：顶部是毛玻璃标题栏（内容从下面滚过时被模糊），内容区预留出标题栏与底部标签栏的位置。
 * [floating] 浮在内容之上（如多选操作栏），和标题栏一样折射下面的内容。
 */
@Composable
fun GlassPage(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    header: @Composable ColumnScope.() -> Unit = {},
    floating: @Composable BoxScope.(bottomInset: androidx.compose.ui.unit.Dp) -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val c = LocalGlassColors.current
    val density = LocalDensity.current
    val page = rememberLayerBackdrop()
    var headerHeight by remember { mutableIntStateOf(0) }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + TAB_BAR_SPACE
    val chromeBackdrop = rememberCombinedBackdrop(LocalBackdrop.current, page)

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(page)) {
            content(PaddingValues(top = with(density) { headerHeight.toDp() } + 12.dp, bottom = bottomInset + 12.dp))
        }
        CompositionLocalProvider(LocalBackdrop provides chromeBackdrop) {
            Column(
                Modifier.fillMaxWidth()
                    .onSizeChanged { headerHeight = it.height }
                    .glass(chromeBackdrop, RectangleShape, c.surface.copy(alpha = c.surface.alpha * 0.6f), blurRadius = 24.dp, shadow = false)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = c.text)
                        if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = c.secondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                }
                Column(Modifier.padding(end = 8.dp), content = header)
            }
            floating(bottomInset)
        }
    }
}

/** 二次确认弹窗。 */
@Composable
fun ConfirmDialog(title: String, text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true) {
    GlassDialog(onDismiss) {
        DialogTitle(title)
        DialogText(text)
        DialogButtons(confirmLabel, onConfirm = { onConfirm(); onDismiss() }, onDismiss = onDismiss, danger = danger)
    }
}

/** 表单弹窗：内容里放输入框，错误信息显示在按钮上方。 */
@Composable
fun FormDialog(
    title: String,
    confirmLabel: String,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassDialog(onDismiss, dismissible = !busy) {
        DialogTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        ErrorText(error)
        DialogButtons(confirmLabel, onConfirm, onDismiss, busy = busy)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LocalGlassColors.current.secondary,
        modifier = Modifier.padding(start = 8.dp, top = 4.dp))
}
