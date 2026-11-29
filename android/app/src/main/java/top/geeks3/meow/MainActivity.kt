package top.geeks3.meow

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.geeks3.meow.push.PushService
import top.geeks3.meow.ui.AppViewModel
import top.geeks3.meow.ui.AuthScreen
import top.geeks3.meow.ui.DevicesScreen
import top.geeks3.meow.ui.MeowTheme
import top.geeks3.meow.ui.MessagesScreen
import top.geeks3.meow.ui.MessagesViewModel
import top.geeks3.meow.ui.SettingsScreen
import top.geeks3.meow.ui.glass.GlassRoot
import top.geeks3.meow.ui.glass.LiquidBottomTab
import top.geeks3.meow.ui.glass.LiquidBottomTabs
import top.geeks3.meow.ui.glass.LocalBackdrop
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.glass

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate()
        setContent {
            // 整体缩小界面：同样的屏幕显示更多内容，字号随之等比变小
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * UI_SCALE, density.fontScale)) {
            MeowTheme {
                val vm: AppViewModel = viewModel()
                if (vm.session == null) GlassRoot { AuthScreen(vm) } else MainScreen(vm)
            }
            }
        }
    }

    /**
     * 申请当前分辨率下最高、但不超过系统刷新率上限的显示模式。
     * vivo 等系统默认把不在其名单里的应用限制在 60Hz，需要应用自己声明想要高刷新率。
     */
    private fun requestHighRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        display ?: return
        val current = display.mode
        val limit = listOf("peak_refresh_rate", "vivo_screen_refresh_rate_mode")
            .mapNotNull { key -> runCatching { Settings.System.getString(contentResolver, key)?.toFloat() }.getOrNull() }
            .filter { it >= 60f }
            .minOrNull() ?: Float.MAX_VALUE
        val best = display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight && it.refreshRate <= limit + 0.5f }
            .maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }
}

/** 界面整体缩放比例（相对系统默认密度）。 */
private const val UI_SCALE = 0.88f

private enum class Tab(val label: String, val icon: ImageVector) {
    Messages("消息", Icons.Filled.Notifications),
    Trash("回收站", Icons.Filled.Delete),
    Devices("设备", Icons.Filled.Smartphone),
    Me("我的", Icons.Filled.Person),
}

@Composable
private fun MainScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val session = vm.session ?: return
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    // 点按标签触发的翻页期间为 true：此时指示器自己做弹性动画，不跟随页面位置
    var tabDriven by remember { mutableStateOf(false) }
    fun goTo(index: Int) {
        scope.launch {
            tabDriven = true
            try {
                pager.animateScrollToPage(index)
            } finally {
                tabDriven = false
            }
        }
    }
    var toastText by remember { mutableStateOf<String?>(null) }
    var toastSeq by remember { mutableIntStateOf(0) }
    val toast: (String) -> Unit = { toastText = it; toastSeq++ }
    LaunchedEffect(toastSeq) {
        if (toastText != null) {
            delay(2600)
            toastText = null
        }
    }

    // 按账号区分，切换账号后列表从头加载
    val inbox = viewModel(key = "inbox-${session.token}") { MessagesViewModel(vm, trash = false) }
    val trash = viewModel(key = "trash-${session.token}") { MessagesViewModel(vm, trash = true) }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(session.token) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (vm.pushEnabled) PushService.start(context)
        runCatching { vm.refreshDevices() }
    }
    // 不在消息页时，返回键先回到消息页
    BackHandler(enabled = pager.targetPage != 0) { goTo(0) }
    // 切换标签时刷新，确保删除 / 恢复后两个列表一致
    LaunchedEffect(pager.settledPage) {
        // 离开某页时退出该页的多选，避免看不见的页面拦截返回键
        if (Tab.entries[pager.settledPage] != Tab.Messages) inbox.stopSelecting()
        if (Tab.entries[pager.settledPage] != Tab.Trash) trash.stopSelecting()
        when (Tab.entries[pager.settledPage]) {
            Tab.Messages -> inbox.load()
            Tab.Trash -> trash.load()
            else -> {}
        }
    }

    GlassRoot(
        chrome = {
            val c = LocalGlassColors.current
            LiquidBottomTabs(
                selectedTabIndex = { pager.targetPage },
                onTabSelected = ::goTo,
                // 手指滑动页面（含松手后的惯性）期间，指示器实时跟随页面位置
                followPosition = { if (pager.isScrollInProgress && !tabDriven) pager.currentPage + pager.currentPageOffsetFraction else null },
                tabsCount = Tab.entries.size,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp).widthIn(max = 480.dp),
            ) {
                Tab.entries.forEachIndexed { index, t ->
                    LiquidBottomTab({ goTo(index) }) {
                        Icon(t.icon, t.label, Modifier.size(24.dp), tint = c.text)
                        Text(t.label, fontSize = 11.sp, color = c.text)
                    }
                }
            }
            AnimatedVisibility(
                toastText != null,
                Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp, start = 24.dp, end = 24.dp),
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
            ) {
                Text(
                    toastText.orEmpty(), fontSize = 14.sp, color = c.text,
                    modifier = Modifier.glass(LocalBackdrop.current, Capsule(), c.surfaceStrong, blurRadius = 20.dp, refraction = 16.dp)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        },
    ) {
        // 四个页面横向连成一排，可左右滑动切换；beyondViewportPageCount 让全部页面常驻，切换时不重建、不闪白
        HorizontalPager(
            state = pager,
            beyondViewportPageCount = Tab.entries.size - 1,
            key = { Tab.entries[it].name },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val modifier = Modifier.fillMaxSize()
            when (Tab.entries[page]) {
                Tab.Messages -> MessagesScreen(inbox, toast, modifier)
                Tab.Trash -> MessagesScreen(trash, toast, modifier)
                Tab.Devices -> DevicesScreen(vm, toast, modifier)
                Tab.Me -> SettingsScreen(vm, toast, modifier)
            }
        }
    }
}
