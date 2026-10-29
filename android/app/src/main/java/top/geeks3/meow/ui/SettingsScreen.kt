package top.geeks3.meow.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.geeks3.meow.push.PushService
import top.geeks3.meow.push.PushState

private fun notificationsAllowed(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun ignoringBatteryOptimizations(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@Composable
fun SettingsScreen(vm: AppViewModel, toast: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val session = vm.session ?: return
    val pushState by PushService.state.collectAsState()
    var notifyOk by remember { mutableStateOf(notificationsAllowed(context)) }
    var batteryOk by remember { mutableStateOf(ignoringBatteryOptimizations(context)) }
    // 从系统设置返回时刷新权限状态
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifyOk = notificationsAllowed(context)
        batteryOk = ignoringBatteryOptimizations(context)
    }
    var dialog by remember { mutableStateOf<String?>(null) }

    Column(modifier) {
        TopAppBar(title = { Text("我的") })
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("账号") {
                Text("用户名", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(session.username, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(Modifier.padding(2.dp))
                Text("推送 URL", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CopyRow(session.pushUrl) { toast("已复制推送 URL") }
                Text("填到 SMSForwarder、Bark 兼容工具里即可向本账号推送", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Section("推送接收") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("在本机接收推送通知")
                        Text(
                            if (vm.pushEnabled) pushState.label else "已关闭",
                            style = MaterialTheme.typography.bodySmall,
                            color = when (pushState) {
                                PushState.Connected -> Color(0xFF16A34A)
                                PushState.AuthFailed -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Switch(checked = vm.pushEnabled, onCheckedChange = vm::togglePush)
                }
                HorizontalDivider()
                StatusRow("通知权限", notifyOk, "去开启") {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                StatusRow("不受电池优化限制", batteryOk, "去允许") { requestIgnoreBattery(context) }
                Text(
                    "vivo / iQOO 等系统还需在「设置 → 电池 → 后台耗电管理」中允许 Meow 后台高耗电，并允许自启动，否则锁屏后可能收不到推送。",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }) { Text("打开应用详情设置") }
            }

            Section("账号安全") {
                TextButton(onClick = { dialog = "username" }) { Text("修改用户名") }
                TextButton(onClick = { dialog = "password" }) { Text("修改密码") }
            }

            Section("服务器") {
                Text(session.apiBase, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedButton(onClick = { dialog = "logout" }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text("退出登录", color = MaterialTheme.colorScheme.error)
            }
            Text("Meow for Android 1.0.0", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }

    when (dialog) {
        "username" -> ChangeUsernameDialog(vm, toast) { dialog = null }
        "password" -> ChangePasswordDialog(vm, toast) { dialog = null }
        "logout" -> ConfirmDialog("退出登录", "退出后本机将不再接收推送。", "退出", onConfirm = { vm.logout() }, onDismiss = { dialog = null })
    }
}

@SuppressLint("BatteryLife")
private fun requestIgnoreBattery(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(direct) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        if (ok) Text("已开启", color = Color(0xFF16A34A), style = MaterialTheme.typography.bodySmall)
        else TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun CopyRow(text: String, onCopied: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2000); copied = false } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        IconButton(onClick = {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(android.content.ClipData.newPlainText("推送 URL", text))
            copied = true
            onCopied()
        }) {
            if (copied) Icon(Icons.Filled.Check, "已复制", tint = Color(0xFF16A34A)) else Icon(Icons.Filled.ContentCopy, "复制")
        }
    }
}

@Composable
private fun ChangeUsernameDialog(vm: AppViewModel, toast: (String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    FormDialog(
        title = "修改用户名", confirmLabel = "保存", busy = busy, error = error,
        onConfirm = {
            error = when {
                !USERNAME_RULE.matches(name.trim()) -> USERNAME_HINT
                password.isEmpty() -> "请填写当前密码"
                else -> null
            }
            if (error == null) scope.launch {
                busy = true
                try {
                    vm.changeUsername(password, name)
                    toast("用户名已修改，下次请用新用户名登录")
                    onDismiss()
                } catch (e: Exception) {
                    error = e.message
                } finally {
                    busy = false
                }
            }
        },
        onDismiss = onDismiss,
    ) {
        Field(name, { name = it; error = null }, "新用户名")
        Field(password, { password = it; error = null }, "当前密码", password = true)
        Text("推送 URL 不受影响", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ChangePasswordDialog(vm: AppViewModel, toast: (String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    FormDialog(
        title = "修改密码", confirmLabel = "保存", busy = busy, error = error,
        onConfirm = {
            error = if (current.isEmpty()) "请填写当前密码" else checkNewPassword(newPassword, confirm)
            if (error == null) scope.launch {
                busy = true
                try {
                    vm.changePassword(current, newPassword)
                    toast("密码已修改")
                    onDismiss()
                } catch (e: Exception) {
                    error = e.message
                } finally {
                    busy = false
                }
            }
        },
        onDismiss = onDismiss,
    ) {
        Field(current, { current = it; error = null }, "当前密码", password = true)
        Field(newPassword, { newPassword = it; error = null }, "新密码（8-128 位）", password = true)
        Field(confirm, { confirm = it; error = null }, "确认新密码", password = true)
    }
}
