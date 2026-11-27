package top.geeks3.meow.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.geeks3.meow.BuildConfig
import top.geeks3.meow.push.PushService
import top.geeks3.meow.push.PushState
import top.geeks3.meow.ui.glass.GlassCard
import top.geeks3.meow.ui.glass.GlassField
import top.geeks3.meow.ui.glass.GlassIconButton
import top.geeks3.meow.ui.glass.LiquidToggle
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.SecondaryButton
import top.geeks3.meow.ui.glass.TextLink
import top.geeks3.meow.ui.glass.inset

private fun notificationsAllowed(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun ignoringBatteryOptimizations(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

@Composable
fun SettingsScreen(vm: AppViewModel, toast: (String) -> Unit, modifier: Modifier) {
    val c = LocalGlassColors.current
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

    GlassPage(title = "我的", subtitle = session.username, modifier = modifier) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("推送地址")
            GlassCard(Modifier.fillMaxWidth()) {
                CopyRow(session.pushUrl) { toast("推送地址已复制") }
                Text("填到 SMSForwarder 或其他兼容 Bark 的工具里，就能向这个账号推送。", fontSize = 13.sp, color = c.secondary,
                    modifier = Modifier.padding(top = 8.dp))
            }

            SectionTitle("推送接收")
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("在本机接收通知", fontSize = 16.sp)
                        Text(
                            if (vm.pushEnabled) pushState.label else "已关闭",
                            fontSize = 13.sp,
                            color = when {
                                !vm.pushEnabled -> c.secondary
                                pushState == PushState.Connected -> c.success
                                pushState == PushState.AuthFailed -> c.danger
                                else -> c.secondary
                            },
                        )
                    }
                    LiquidToggle(vm.pushEnabled, vm::togglePush)
                }
                Divider()
                StatusRow("通知权限", notifyOk, "去开启") {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                Divider()
                StatusRow("不受电池优化限制", batteryOk, "去允许") { requestIgnoreBattery(context) }
                Divider()
                ActionRow("应用详情设置") {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
                Text(
                    "vivo、OPPO、小米等系统还需要允许 Meow 后台运行和自启动，否则锁屏久了可能收不到推送。",
                    fontSize = 12.sp, color = c.secondary, modifier = Modifier.padding(top = 6.dp),
                )
            }

            SectionTitle("账号")
            GlassCard(Modifier.fillMaxWidth(), padding = 6.dp) {
                ActionRow("修改用户名", Modifier.padding(horizontal = 10.dp)) { dialog = "username" }
                Divider(Modifier.padding(horizontal = 10.dp))
                ActionRow("修改密码", Modifier.padding(horizontal = 10.dp)) { dialog = "password" }
            }

            SectionTitle("服务器")
            GlassCard(Modifier.fillMaxWidth()) {
                Text(session.apiBase, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Text("更换服务器需要先退出登录", fontSize = 12.sp, color = c.secondary, modifier = Modifier.padding(top = 4.dp))
            }

            SecondaryButton("退出登录", { dialog = "logout" }, Modifier.padding(top = 8.dp), color = c.danger)
            Text("Meow for Android ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = c.secondary,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
        }
    }

    when (dialog) {
        "username" -> ChangeUsernameDialog(vm, toast) { dialog = null }
        "password" -> ChangePasswordDialog(vm, toast) { dialog = null }
        "logout" -> ConfirmDialog("退出登录", "退出后这台手机将不再接收推送。", "退出", onConfirm = { vm.logout() }, onDismiss = { dialog = null })
    }
}

@SuppressLint("BatteryLife")
private fun requestIgnoreBattery(context: Context) {
    val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
    runCatching { context.startActivity(direct) }
        .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}

@Composable
private fun Divider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier.padding(vertical = 6.dp), thickness = 0.5.dp, color = LocalGlassColors.current.outline)
}

@Composable
private fun StatusRow(label: String, ok: Boolean, action: String, onClick: () -> Unit) {
    val c = LocalGlassColors.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (ok) Text("已开启", color = c.success, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
        else TextLink(action, onClick)
    }
}

@Composable
private fun ActionRow(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalGlassColors.current
    Row(
        modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.secondary)
    }
}

@Composable
private fun ColumnScope.CopyRow(text: String, onCopied: () -> Unit) {
    val c = LocalGlassColors.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2000); copied = false } }
    Row(Modifier.fillMaxWidth().inset(c.inset).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, modifier = Modifier.weight(1f))
        GlassIconButton(
            if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy, if (copied) "已复制" else "复制",
            {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("推送地址", text))
                copied = true
                onCopied()
            },
            size = 40.dp, iconTint = if (copied) c.success else Color.Unspecified,
        )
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
                password.isEmpty() -> "请输入当前密码"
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
        GlassField(name, { name = it; error = null }, "3–32 位字母、数字或 _ . -", label = "新用户名")
        GlassField(password, { password = it; error = null }, "当前密码", label = "当前密码", password = true)
        Text("推送地址不会改变", fontSize = 12.sp, color = LocalGlassColors.current.secondary)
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
            error = if (current.isEmpty()) "请输入当前密码" else checkNewPassword(newPassword, confirm)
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
        GlassField(current, { current = it; error = null }, "当前密码", label = "当前密码", password = true)
        GlassField(newPassword, { newPassword = it; error = null }, "至少 8 位", label = "新密码", password = true)
        GlassField(confirm, { confirm = it; error = null }, "再输入一次", label = "确认新密码", password = true)
    }
}
