package top.geeks3.meow.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.launch
import top.geeks3.meow.ui.glass.ErrorText
import top.geeks3.meow.ui.glass.GlassCard
import top.geeks3.meow.ui.glass.GlassField
import top.geeks3.meow.ui.glass.LiquidButton
import top.geeks3.meow.ui.glass.LocalBackdrop
import top.geeks3.meow.ui.glass.LocalGlassColors
import top.geeks3.meow.ui.glass.PrimaryButton
import top.geeks3.meow.ui.glass.TextLink
import top.geeks3.meow.ui.glass.glass

private enum class AuthMode { Login, Register, ResetRequest, ResetConfirm }

@Composable
fun AuthScreen(vm: AppViewModel) {
    val c = LocalGlassColors.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf(AuthMode.Login) }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(if (vm.authExpired) "登录已失效，请重新登录" else null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    // 还没确认服务器时先填服务器地址
    var editingServer by rememberSaveable { mutableStateOf(vm.apiBase.isEmpty()) }
    var serverInput by rememberSaveable { mutableStateOf(vm.apiBase) }

    LaunchedEffect(Unit) {
        if (vm.apiBase.isNotEmpty() && vm.serverInfo == null) {
            if (!vm.connectServer()) editingServer = true
        }
    }
    val registration = vm.serverInfo?.registration ?: "open"
    if (registration == "closed" && mode == AuthMode.Register) mode = AuthMode.Login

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
            Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(76.dp).glass(LocalBackdrop.current, RoundedRectangle(24.dp), c.surface, refraction = 20.dp, tint = c.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Text(
                when (mode) {
                    AuthMode.Login -> "Meow"
                    AuthMode.Register -> "创建账号"
                    else -> "找回密码"
                },
                fontSize = 32.sp, fontWeight = FontWeight.Bold, color = c.text,
            )
            Text(
                when (mode) {
                    AuthMode.ResetRequest, AuthMode.ResetConfirm -> "验证码会推送到这个账号绑定的 Bark 设备或已登录的客户端"
                    else -> "你的私人通知中转站"
                },
                fontSize = 15.sp, color = c.secondary, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))

            if (editingServer) {
                GlassCard(Modifier.fillMaxWidth(), corner = 28.dp, padding = 20.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("连接服务器", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Text("填写你部署的 Meow Hub 后端地址", fontSize = 14.sp, color = c.secondary)
                        GlassField(
                            serverInput, { serverInput = it }, "https://meow.example.com",
                            keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go,
                            onImeAction = { scope.launch { if (vm.connectServer(serverInput)) editingServer = false } },
                        )
                        ErrorText(vm.serverError)
                        PrimaryButton(if (vm.checkingServer) "正在连接…" else "连接", enabled = !vm.checkingServer, onClick = {
                            scope.launch { if (vm.connectServer(serverInput)) editingServer = false }
                        })
                        if (vm.serverInfo != null) {
                            TextLink("取消", { serverInput = vm.apiBase; editingServer = false }, Modifier.align(Alignment.CenterHorizontally), color = c.secondary)
                        }
                    }
                }
                return@Column
            }

            ServerChip(vm.apiBase, connected = vm.serverInfo != null, checking = vm.checkingServer) {
                serverInput = vm.apiBase
                editingServer = true
            }

            if ((mode == AuthMode.Login || mode == AuthMode.Register) && registration != "closed") {
                ModeSwitch(mode == AuthMode.Register) { register -> switchTo(if (register) AuthMode.Register else AuthMode.Login) }
            }

            GlassCard(Modifier.fillMaxWidth(), corner = 28.dp, padding = 20.dp) {
                AnimatedContent(mode, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "auth") { m ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (m) {
                            AuthMode.Login -> {
                                val doLogin = {
                                    submit({ if (username.isBlank() || password.isEmpty()) "请输入用户名和密码" else null }) {
                                        vm.login(username, password)
                                    }
                                }
                                GlassField(username, { username = it; error = null }, "早期账号的用户名就是推送 Token", label = "用户名")
                                GlassField(password, { password = it; error = null }, "密码", label = "密码", password = true,
                                    imeAction = ImeAction.Done, onImeAction = doLogin)
                                ErrorText(error)
                                PrimaryButton(if (busy) "正在登录…" else "登录", enabled = !busy, onClick = doLogin)
                                TextLink("忘记密码？", { switchTo(AuthMode.ResetRequest) }, Modifier.align(Alignment.CenterHorizontally))
                            }
                            AuthMode.Register -> {
                                GlassField(username, { username = it; error = null }, "3–32 位字母、数字或 _ . -", label = "用户名")
                                GlassField(password, { password = it; error = null }, "至少 8 位", label = "密码", password = true)
                                GlassField(confirm, { confirm = it; error = null }, "再输入一次", label = "确认密码", password = true)
                                if (registration == "invite") {
                                    GlassField(invite, { invite = it; error = null }, "该服务器需要邀请码才能注册", label = "邀请码")
                                }
                                ErrorText(error)
                                PrimaryButton(if (busy) "正在注册…" else "创建账号", enabled = !busy, onClick = {
                                    submit({
                                        when {
                                            !USERNAME_RULE.matches(username.trim()) -> USERNAME_HINT
                                            registration == "invite" && invite.isBlank() -> "请填写邀请码"
                                            else -> checkNewPassword(password, confirm)
                                        }
                                    }) { vm.register(username, password, invite) }
                                })
                            }
                            AuthMode.ResetRequest -> {
                                GlassField(username, { username = it; error = null }, "早期账号的用户名就是推送 Token", label = "用户名",
                                    imeAction = ImeAction.Done)
                                ErrorText(error)
                                PrimaryButton("发送验证码", enabled = !busy, onClick = {
                                    submit({ if (username.isBlank()) "请输入用户名" else null }) {
                                        notice = vm.requestReset(username)
                                        mode = AuthMode.ResetConfirm
                                    }
                                })
                                TextLink("返回登录", { switchTo(AuthMode.Login) }, Modifier.align(Alignment.CenterHorizontally))
                            }
                            AuthMode.ResetConfirm -> {
                                notice?.let { Text(it, fontSize = 14.sp, color = c.accent) }
                                GlassField(code, { code = it; error = null }, "6 位验证码", label = "验证码", keyboardType = KeyboardType.Number)
                                GlassField(password, { password = it; error = null }, "至少 8 位", label = "新密码", password = true)
                                GlassField(confirm, { confirm = it; error = null }, "再输入一次", label = "确认新密码", password = true)
                                ErrorText(error)
                                PrimaryButton("重置密码并登录", enabled = !busy, onClick = {
                                    submit({ if (code.isBlank()) "请输入验证码" else checkNewPassword(password, confirm) }) {
                                        vm.confirmReset(username, code, password)
                                    }
                                })
                                Row(Modifier.align(Alignment.CenterHorizontally)) {
                                    TextLink("重新发送", { submit({ null }) { notice = vm.requestReset(username) } }, enabled = !busy)
                                    TextLink("返回登录", { switchTo(AuthMode.Login) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 当前服务器：小圆点表示连接状态，点按可更换。 */
@Composable
private fun ServerChip(apiBase: String, connected: Boolean, checking: Boolean, onClick: () -> Unit) {
    val c = LocalGlassColors.current
    LiquidButton(onClick, height = 40.dp, horizontalPadding = 14.dp) {
        Icon(Icons.Filled.Dns, null, Modifier.size(16.dp), tint = c.secondary)
        Text(apiBase.removePrefix("https://").removePrefix("http://"), fontSize = 13.sp, color = c.secondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
        Box(
            Modifier.size(8.dp).clip(CircleShape).background(
                when {
                    checking -> c.secondary
                    connected -> c.success
                    else -> c.danger
                },
            ),
        )
        Text("更换", fontSize = 13.sp, color = c.accent, fontWeight = FontWeight.Medium)
    }
}

/** 登录 / 注册切换：两个玻璃胶囊，选中的一个带强调色。 */
@Composable
private fun ModeSwitch(register: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalGlassColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false to "登录", true to "注册").forEach { (value, label) ->
            val selected = register == value
            LiquidButton({ onChange(value) }, Modifier.weight(1f), height = 44.dp,
                tint = if (selected) c.accent else Color.Unspecified) {
                Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
