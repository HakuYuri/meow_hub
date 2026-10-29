package top.geeks3.meow.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private enum class AuthMode { Login, Register, ResetRequest, ResetConfirm }

@Composable
fun AuthScreen(vm: AppViewModel) {
    var mode by rememberSaveable { mutableStateOf(AuthMode.Login) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(if (vm.authExpired) "登录已失效，请重新登录" else null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun switchTo(m: AuthMode) {
        mode = m
        error = null
        notice = null
        password = ""
        confirm = ""
        code = ""
    }

    fun submit(validate: () -> String?, action: suspend () -> Unit) {
        validate()?.let { error = it; return }
        scope.launch {
            busy = true
            error = null
            try {
                action()
            } catch (e: Exception) {
                error = e.message ?: "操作失败"
            } finally {
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(64.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Text(
                when (mode) {
                    AuthMode.Login -> "Meow"
                    AuthMode.Register -> "注册 Meow"
                    else -> "找回密码"
                },
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
            Text(
                if (mode == AuthMode.ResetRequest || mode == AuthMode.ResetConfirm) "验证码将推送到该账号已绑定的设备或已登录的客户端"
                else "你的私有通知中转站",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))

            when (mode) {
                AuthMode.Login -> {
                    Field(username, { username = it; error = null }, "用户名", placeholder = "老用户为推送 Token")
                    Field(password, { password = it; error = null }, "密码", password = true)
                    ErrorText(error)
                    Button(
                        onClick = {
                            submit({ if (username.isBlank() || password.isEmpty()) "请填写用户名和密码" else null }) {
                                vm.login(username, password)
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "正在登录…" else "登录") }
                    TextButton(onClick = { switchTo(AuthMode.ResetRequest) }) { Text("忘记密码？") }
                    OutlinedButton(onClick = { switchTo(AuthMode.Register) }, modifier = Modifier.fillMaxWidth()) { Text("注册新账号") }
                }
                AuthMode.Register -> {
                    Field(username, { username = it; error = null }, "用户名", placeholder = "3-32 位字母、数字或 _ . -")
                    Field(password, { password = it; error = null }, "密码（8-128 位）", password = true)
                    Field(confirm, { confirm = it; error = null }, "确认密码", password = true)
                    ErrorText(error)
                    Button(
                        onClick = {
                            submit({
                                when {
                                    !USERNAME_RULE.matches(username.trim()) -> USERNAME_HINT
                                    else -> checkNewPassword(password, confirm)
                                }
                            }) { vm.register(username, password) }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "正在注册…" else "注册并登录") }
                    OutlinedButton(onClick = { switchTo(AuthMode.Login) }, modifier = Modifier.fillMaxWidth()) { Text("已有账号，去登录") }
                }
                AuthMode.ResetRequest -> {
                    Field(username, { username = it; error = null }, "用户名", placeholder = "老用户为推送 Token")
                    ErrorText(error)
                    Button(
                        onClick = {
                            submit({ if (username.isBlank()) "请填写用户名" else null }) {
                                notice = vm.requestReset(username)
                                mode = AuthMode.ResetConfirm
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    ) { Text("发送验证码") }
                    TextButton(onClick = { switchTo(AuthMode.Login) }) { Text("返回登录") }
                }
                AuthMode.ResetConfirm -> {
                    notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                    Field(code, { code = it; error = null }, "6 位验证码", keyboardType = KeyboardType.Number)
                    Field(password, { password = it; error = null }, "新密码（8-128 位）", password = true)
                    Field(confirm, { confirm = it; error = null }, "确认新密码", password = true)
                    ErrorText(error)
                    Button(
                        onClick = {
                            submit({ if (code.isBlank()) "请填写验证码" else checkNewPassword(password, confirm) }) {
                                vm.confirmReset(username, code, password)
                            }
                        },
                        enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    ) { Text("重置密码并登录") }
                    TextButton(
                        enabled = !busy,
                        onClick = { submit({ null }) { notice = vm.requestReset(username) } },
                    ) { Text("没收到？重新发送") }
                    TextButton(onClick = { switchTo(AuthMode.Login) }) { Text("返回登录") }
                }
            }

            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { editingServer = true }) {
                Text("服务器：${vm.apiBase.removePrefix("https://")}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (editingServer) {
        var server by remember { mutableStateOf(vm.apiBase) }
        FormDialog(
            title = "服务器地址", confirmLabel = "保存", busy = false,
            error = if (server.startsWith("http://") || server.startsWith("https://")) null else "需以 https:// 或 http:// 开头",
            onConfirm = {
                if (server.startsWith("http://") || server.startsWith("https://")) {
                    vm.setServer(server)
                    editingServer = false
                }
            },
            onDismiss = { editingServer = false },
        ) {
            Field(server, { server = it }, "后端 API 地址", keyboardType = KeyboardType.Uri)
            Text("自建 Meow Hub 时填写你的后端地址", style = MaterialTheme.typography.bodySmall)
        }
    }
}
