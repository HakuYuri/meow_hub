package top.geeks3.meow.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val status: Int, message: String) : Exception(message) {
    val unauthorized get() = status == 401
}

data class LoginResult(val token: String, val username: String)

/** registration: open / invite / closed */
data class ServerInfo(val version: String, val registration: String)
data class MessageCount(val count: Int, val retentionDays: Int)

/** Meow Hub 后端接口，全部为 POST + JSON。 */
class MeowApi(private val apiBase: String) {
    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        val client: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        /** 推送长连接：服务端每 25 秒发心跳，70 秒没收到任何数据就视为断线重连。 */
        val streamClient: OkHttpClient = client.newBuilder()
            .readTimeout(70, TimeUnit.SECONDS)
            .build()

        fun request(apiBase: String, path: String, body: JSONObject): Request =
            Request.Builder().url(apiBase + path).post(body.toString().toRequestBody(JSON)).build()
    }

    /** 确认地址确实是 Meow Hub，并取得注册模式。 */
    suspend fun serverInfo(): ServerInfo = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("$apiBase/server/info").get().build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: Exception) {
            throw ApiException(0, "无法连接到该服务器")
        }
        response.use {
            val o = runCatching { JSONObject(it.body.string()) }.getOrNull()
            if (!it.isSuccessful || o?.optString("name") != "meow-hub") {
                throw ApiException(it.code, "该地址不是 Meow Hub 服务器，或服务器版本过旧")
            }
            ServerInfo(o.optString("version"), o.optString("registration", "open"))
        }
    }

    private suspend fun post(path: String, body: JSONObject): String = withContext(Dispatchers.IO) {
        val response = try {
            client.newCall(request(apiBase, path, body)).execute()
        } catch (e: IOException) {
            throw ApiException(0, "网络连接失败，请检查网络或服务器地址")
        }
        response.use {
            val text = it.body.string()
            if (!it.isSuccessful) {
                val detail = runCatching { JSONObject(text).get("detail") as? String }.getOrNull()
                throw ApiException(it.code, detail ?: when (it.code) {
                    401 -> "用户名或密码不正确"
                    429 -> "请求过于频繁，请稍后再试"
                    else -> "服务器响应异常（${it.code}）"
                })
            }
            text
        }
    }

    private fun auth(s: Session) = JSONObject().put("token", s.token).put("password", s.password)

    // --- 账号 ---

    suspend fun login(username: String, password: String): LoginResult {
        val o = JSONObject(post("/login", JSONObject().put("username", username).put("password", password)))
        return LoginResult(o.getString("token"), o.getString("username"))
    }

    suspend fun register(username: String, password: String, inviteCode: String?): LoginResult {
        val body = JSONObject().put("username", username).put("password", password)
        if (!inviteCode.isNullOrBlank()) body.put("invite_code", inviteCode.trim())
        val o = JSONObject(post("/register", body))
        return LoginResult(o.getString("token"), o.getString("username"))
    }

    suspend fun requestReset(username: String): String =
        JSONObject(post("/password/reset/request", JSONObject().put("username", username))).optString("message")

    suspend fun confirmReset(username: String, code: String, newPassword: String) {
        post("/password/reset/confirm", JSONObject().put("username", username).put("code", code).put("new_password", newPassword))
    }

    suspend fun changeUsername(s: Session, password: String, newUsername: String): String {
        val body = JSONObject().put("token", s.token).put("password", password).put("new_username", newUsername)
        return JSONObject(post("/account/username", body)).getString("username")
    }

    suspend fun changePassword(s: Session, current: String, newPassword: String) {
        post("/password/change", JSONObject().put("token", s.token).put("password", current).put("new_password", newPassword))
    }

    // --- 设备 ---

    /** 返回 (用户名, 设备列表)。 */
    suspend fun config(s: Session): Pair<String?, List<Device>> {
        val o = JSONObject(post("/config", auth(s)))
        val arr = o.optJSONArray("devices") ?: JSONArray()
        val devices = (0 until arr.length()).map { i ->
            val d = arr.getJSONObject(i)
            Device(d.getLong("id"), d.getString("url"), d.str("note"))
        }
        return o.str("username") to devices
    }

    suspend fun addDevice(s: Session, url: String, note: String) {
        post("/config/add", auth(s).put("url", url).put("note", note))
    }

    suspend fun updateDevice(s: Session, id: Long, note: String) {
        post("/config/update", auth(s).put("device_id", id).put("note", note))
    }

    suspend fun deleteDevice(s: Session, id: Long) {
        post("/config/delete", auth(s).put("device_id", id))
    }

    // --- 消息 ---

    suspend fun messages(s: Session, limit: Int, query: String, trash: Boolean): List<Message> {
        val arr = JSONArray(post("/messages", auth(s).put("limit", limit).put("q", query).put("trash", trash)))
        return (0 until arr.length()).map { Message.from(arr.getJSONObject(it)) }
    }

    suspend fun count(s: Session, query: String, trash: Boolean): MessageCount {
        val o = JSONObject(post("/messages/count", auth(s).put("q", query).put("trash", trash)))
        return MessageCount(o.getInt("count"), o.optInt("retention_days", 30))
    }

    /** action 为 delete / restore / purge；ids 为空时作用于当前搜索条件下的全部消息。 */
    suspend fun batch(s: Session, action: String, ids: Collection<Long>?, query: String?): Int {
        val body = auth(s)
        if (ids == null) body.put("all_matching", true).put("q", query ?: JSONObject.NULL)
        else body.put("ids", JSONArray(ids))
        return JSONObject(post("/messages/$action", body)).getInt("count")
    }
}
