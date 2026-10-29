package top.geeks3.meow

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import top.geeks3.meow.push.PushService
import top.geeks3.meow.ui.AppViewModel
import top.geeks3.meow.ui.AuthScreen
import top.geeks3.meow.ui.DevicesScreen
import top.geeks3.meow.ui.MeowTheme
import top.geeks3.meow.ui.MessagesScreen
import top.geeks3.meow.ui.MessagesViewModel
import top.geeks3.meow.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MeowTheme {
                val vm: AppViewModel = viewModel()
                if (vm.session == null) AuthScreen(vm) else MainScreen(vm)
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
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = { text -> scope.launch { snackbar.showSnackbar(text) } }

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
    // 切换标签时刷新，确保删除 / 恢复后两个列表一致
    LaunchedEffect(tab) {
        when (Tab.entries[tab]) {
            Tab.Messages -> inbox.load()
            Tab.Trash -> trash.load()
            else -> {}
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { index, t ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        when (Tab.entries[tab]) {
            Tab.Messages -> MessagesScreen(inbox, toast, modifier)
            Tab.Trash -> MessagesScreen(trash, toast, modifier)
            Tab.Devices -> DevicesScreen(vm, toast, modifier)
            Tab.Me -> SettingsScreen(vm, toast, modifier)
        }
    }
}
