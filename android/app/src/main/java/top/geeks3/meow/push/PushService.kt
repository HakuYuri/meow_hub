package top.geeks3.meow.push

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import org.json.JSONObject
import top.geeks3.meow.MeowApp
import top.geeks3.meow.data.MeowApi
import top.geeks3.meow.data.Message
import top.geeks3.meow.data.Session
import top.geeks3.meow.data.str
import java.io.IOException

enum class PushState(val label: String) {
    Stopped("未开启"),
    Connecting("正在连接…"),
    Connected("已连接，实时接收中"),
    Waiting("连接断开，稍后自动重连"),
    AuthFailed("登录已失效"),
}

/**
 * 前台服务：通过 /stream 长连接接收推送，断线后指数退避重连，网络恢复时立即重连。
 * 重连时带上已收到的最大消息 id，服务端会补发离线期间的消息。
 */
class PushService : Service() {
    companion object {
        private const val TAG = "MeowPush"
        private const val MAX_INDIVIDUAL_BACKLOG = 3

        private val _state = MutableStateFlow(PushState.Stopped)
        val state: StateFlow<PushState> = _state

        /** 新到的消息，供打开中的消息列表实时插入。 */
        private val _incoming = MutableSharedFlow<Message>(extraBufferCapacity = 64)
        val incoming: SharedFlow<Message> = _incoming

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, PushService::class.java))
            } catch (e: Exception) {
                // 后台启动前台服务可能被系统拒绝，下次打开 App 时会再启动
                Log.w(TAG, "start failed", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PushService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    @Volatile private var currentCall: Call? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val store get() = MeowApp.store

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            // 网络恢复：跳过退避等待立即重连
            if (_state.value != PushState.Connected) wake.trySend(Unit)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        ServiceCompat.startForeground(this, Notifier.SERVICE_NOTIFICATION_ID,
            Notifier.serviceNotification(this, PushState.Connecting.label), type)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (store.session() == null || !store.pushEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback) }
        scope.cancel()
        currentCall?.cancel()
        if (_state.value != PushState.AuthFailed) setState(PushState.Stopped, notify = false)
        super.onDestroy()
    }

    private fun setState(state: PushState, notify: Boolean = true) {
        _state.value = state
        if (notify) Notifier.updateServiceNotification(this, state.label)
    }

    private suspend fun run() {
        var backoffMs = 2_000L
        while (scope.isActive) {
            val session = store.session()
            if (session == null || !store.pushEnabled) break
            setState(PushState.Connecting)
            try {
                if (connect(session)) {
                    setState(PushState.AuthFailed, notify = false)
                    Notifier.showAuthExpired(this)
                    break
                }
                backoffMs = 2_000L // 正常连上过，下次从短间隔开始重连
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "stream error: ${e.message}")
            }
            if (!scope.isActive) break
            setState(PushState.Waiting)
            withTimeoutOrNull(backoffMs) { wake.receive() }
            backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
        }
        stopSelf()
    }

    /** 建立一次长连接并读取事件直到断开。返回 true 表示认证失败、不应再重连。 */
    private fun connect(session: Session): Boolean {
        val body = JSONObject().put("token", session.token).put("password", session.password)
        store.lastMessageId.takeIf { it >= 0 }?.let { body.put("since_id", it) }
        val call = MeowApi.streamClient.newCall(MeowApi.request(session.apiBase, "/stream", body))
        currentCall = call
        call.execute().use { response ->
            if (response.code == 401) return true
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            setState(PushState.Connected)
            val source = response.body.source()
            var event: String? = null
            val data = StringBuilder()
            while (true) {
                val line = source.readUtf8Line() ?: break
                when {
                    line.isEmpty() -> {
                        if (event != null) handle(event, data.toString())
                        event = null
                        data.setLength(0)
                    }
                    line.startsWith("event:") -> event = line.substring(6).trim()
                    line.startsWith("data:") -> {
                        if (data.isNotEmpty()) data.append('\n')
                        data.append(line.substring(5).trimStart())
                    }
                    // 以冒号开头的是心跳注释，忽略
                }
            }
        }
        return false
    }

    private fun handle(event: String, data: String) {
        val o = runCatching { JSONObject(data) }.getOrNull() ?: return
        when (event) {
            "hello" -> {
                // 首次连接：从当前最新消息开始，不把历史当成新消息
                if (store.lastMessageId < 0) store.lastMessageId = o.optLong("latest_id", 0)
            }
            "message" -> deliver(listOf(Message.from(o)), 1)
            "backlog" -> {
                val arr = o.getJSONArray("messages")
                deliver((0 until arr.length()).map { Message.from(arr.getJSONObject(it)) }, o.optInt("total", arr.length()))
            }
            "notice" -> Notifier.showNotice(this, o.str("title") ?: "Meow", o.str("body").orEmpty())
        }
    }

    private fun deliver(messages: List<Message>, total: Int) {
        val fresh = messages.filter { it.id > store.lastMessageId }
        if (fresh.isEmpty()) return
        store.lastMessageId = fresh.maxOf { it.id }
        fresh.forEach { _incoming.tryEmit(it) }
        if (fresh.size <= MAX_INDIVIDUAL_BACKLOG) fresh.forEach { Notifier.showMessage(this, it) }
        else Notifier.showSummary(this, maxOf(total, fresh.size), fresh.last())
    }
}
