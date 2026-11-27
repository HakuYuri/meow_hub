package top.geeks3.meow.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import top.geeks3.meow.MeowApp
import top.geeks3.meow.data.ApiException
import top.geeks3.meow.data.Device
import top.geeks3.meow.data.LoginResult
import top.geeks3.meow.data.MeowApi
import top.geeks3.meow.data.ServerInfo
import top.geeks3.meow.data.normalizeBase
import top.geeks3.meow.data.Session
import top.geeks3.meow.push.PushService

val USERNAME_RULE = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{2,31}$")
const val USERNAME_HINT = "用户名需为 3-32 位字母、数字或 _ . -，且以字母或数字开头"

fun checkNewPassword(password: String, confirm: String): String? = when {
    password.length !in 8..128 -> "密码长度需为 8-128 位"
    password != confirm -> "两次输入的密码不一致"
    else -> null
}

/** 全局状态：登录会话、设备列表、账号操作。 */
class AppViewModel(private val app: Application) : AndroidViewModel(app) {
    private val store = MeowApp.store

    var session by mutableStateOf(store.session())
        private set
    var apiBase by mutableStateOf(store.apiBase)
        private set
    var devices by mutableStateOf<List<Device>>(emptyList())
        private set
    var pushEnabled by mutableStateOf(store.pushEnabled)
        private set
    /** 因密码在别处被修改等原因被动退出时，在登录页提示。 */
    var authExpired by mutableStateOf(false)
        private set

    /** 当前服务器的信息；null 表示尚未确认（未填写或连接失败）。 */
    var serverInfo by mutableStateOf<ServerInfo?>(null)
        private set
    var serverError by mutableStateOf<String?>(null)
        private set
    var checkingServer by mutableStateOf(false)
        private set

    /** 检查服务器地址是否为 Meow Hub，成功后保存。 */
    suspend fun connectServer(value: String = apiBase): Boolean {
        val base = normalizeBase(value)
        if (!base.startsWith("https://") && !base.startsWith("http://")) {
            serverError = "地址需以 https:// 或 http:// 开头"
            return false
        }
        checkingServer = true
        serverError = null
        return try {
            serverInfo = MeowApi(base).serverInfo()
            store.apiBase = base
            apiBase = base
            true
        } catch (e: Exception) {
            serverInfo = null
            serverError = e.message
            false
        } finally {
            checkingServer = false
        }
    }

    suspend fun login(username: String, password: String) =
        onLoggedIn(MeowApi(apiBase).login(username.trim(), password), password)

    suspend fun register(username: String, password: String, inviteCode: String?) =
        onLoggedIn(MeowApi(apiBase).register(username.trim(), password, inviteCode), password)

    suspend fun requestReset(username: String) = MeowApi(apiBase).requestReset(username.trim())

    suspend fun confirmReset(username: String, code: String, newPassword: String) {
        MeowApi(apiBase).confirmReset(username.trim(), code.trim(), newPassword)
        login(username, newPassword)
    }

    private fun onLoggedIn(result: LoginResult, password: String) {
        val s = Session(apiBase, result.token, result.username, password)
        store.saveSession(s)
        session = s
        authExpired = false
        if (store.pushEnabled) PushService.start(app)
    }

    fun logout(expired: Boolean = false) {
        PushService.stop(app)
        store.clearSession()
        session = null
        devices = emptyList()
        authExpired = expired
    }

    /** 调用需要登录的接口；凭据失效时自动退出登录。 */
    suspend fun <T> call(block: suspend (MeowApi, Session) -> T): T {
        val s = session ?: throw ApiException(401, "未登录")
        try {
            return block(MeowApi(s.apiBase), s)
        } catch (e: ApiException) {
            if (e.unauthorized) logout(expired = true)
            throw e
        }
    }

    private fun updateSession(s: Session) {
        store.saveSession(s)
        session = s
    }

    suspend fun refreshDevices() {
        val (username, list) = call { api, s -> api.config(s) }
        devices = list
        val s = session
        if (s != null && username != null && username != s.username) updateSession(s.copy(username = username))
    }

    suspend fun addDevice(url: String, note: String) {
        call { api, s -> api.addDevice(s, url.trim(), note.trim()) }
        refreshDevices()
    }

    suspend fun updateDevice(id: Long, note: String) {
        call { api, s -> api.updateDevice(s, id, note.trim()) }
        refreshDevices()
    }

    suspend fun deleteDevice(id: Long) {
        call { api, s -> api.deleteDevice(s, id) }
        refreshDevices()
    }

    // 修改用户名 / 密码时 401 表示输入的当前密码不对，不能当成登录失效处理
    private suspend fun <T> withCurrentPassword(block: suspend (MeowApi, Session) -> T): T {
        val s = session ?: throw ApiException(401, "未登录")
        try {
            return block(MeowApi(s.apiBase), s)
        } catch (e: ApiException) {
            throw if (e.unauthorized) ApiException(401, "当前密码不正确") else e
        }
    }

    suspend fun changeUsername(currentPassword: String, newUsername: String) {
        val name = withCurrentPassword { api, s -> api.changeUsername(s, currentPassword, newUsername.trim()) }
        session?.let { updateSession(it.copy(username = name)) }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        withCurrentPassword { api, s -> api.changePassword(s, currentPassword, newPassword) }
        session?.let { updateSession(it.copy(password = newPassword)) }
        // 推送长连接用的是旧密码，重新连接
        if (store.pushEnabled) {
            PushService.stop(app)
            PushService.start(app)
        }
    }

    fun togglePush(enabled: Boolean) {
        store.pushEnabled = enabled
        pushEnabled = enabled
        if (enabled) PushService.start(app) else PushService.stop(app)
    }
}
