package top.geeks3.meow

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
        setContent {
            MeowTheme {
                val vm: AppViewModel = viewModel()
                if (vm.session == null) GlassRoot { AuthScreen(vm) } else MainScreen(vm)
            }
        }
    }
}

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
    var tab by rememberSaveable { mutableIntStateOf(0) }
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
    BackHandler(enabled = tab != 0) { tab = 0 }
    // 切换标签时刷新，确保删除 / 恢复后两个列表一致
    LaunchedEffect(tab) {
        when (Tab.entries[tab]) {
            Tab.Messages -> inbox.load()
            Tab.Trash -> trash.load()
            else -> {}
        }
    }

    GlassRoot(
        chrome = {
            val c = LocalGlassColors.current
            LiquidBottomTabs(
                selectedTabIndex = { tab },
                onTabSelected = { tab = it },
                tabsCount = Tab.entries.size,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp).widthIn(max = 480.dp),
            ) {
                Tab.entries.forEachIndexed { index, t ->
                    LiquidBottomTab({ tab = index }) {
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
        val modifier = Modifier.fillMaxSize()
        when (Tab.entries[tab]) {
            Tab.Messages -> MessagesScreen(inbox, toast, modifier)
            Tab.Trash -> MessagesScreen(trash, toast, modifier)
            Tab.Devices -> DevicesScreen(vm, toast, modifier)
            Tab.Me -> SettingsScreen(vm, toast, modifier)
        }
    }
}
