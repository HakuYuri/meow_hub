package top.geeks3.meow.data

import android.content.Context

const val DEFAULT_API_BASE = "https://meowapi.3geeks.top"

/** 登录凭据。管理接口每次请求都需要 token + 密码（与网页端一致）。 */
data class Session(val apiBase: String, val token: String, val username: String, val password: String) {
    val pushUrl get() = "$apiBase/$token"
}

/** 本地持久化：登录信息、服务器地址、推送开关、已收到的最大消息 id。 */
class Store(context: Context) {
    private val sp = context.getSharedPreferences("meow", Context.MODE_PRIVATE)

    var apiBase: String
        get() = sp.getString("api_base", null) ?: DEFAULT_API_BASE
        set(value) = sp.edit().putString("api_base", value.trim().trimEnd('/')).apply()

    fun session(): Session? {
        val token = sp.getString("token", null) ?: return null
        val password = sp.getString("password", null) ?: return null
        return Session(apiBase, token, sp.getString("username", "") ?: "", password)
    }

    fun saveSession(session: Session) {
        val switchingAccount = sp.getString("token", null) != session.token
        sp.edit()
            .putString("token", session.token)
            .putString("username", session.username)
            .putString("password", session.password)
            .apply {
                // 换了账号就从最新消息开始，避免把另一个账号的历史当作新消息通知
                if (switchingAccount) remove("last_message_id")
            }
            .apply()
    }

    fun clearSession() {
        sp.edit().remove("token").remove("username").remove("password").remove("last_message_id").apply()
    }

    /** 推送长连接已收到的最大消息 id；-1 表示还没连上过，此时不补发历史消息。 */
    var lastMessageId: Long
        get() = sp.getLong("last_message_id", -1)
        set(value) = sp.edit().putLong("last_message_id", value).apply()

    var pushEnabled: Boolean
        get() = sp.getBoolean("push_enabled", true)
        set(value) = sp.edit().putBoolean("push_enabled", value).apply()
}
