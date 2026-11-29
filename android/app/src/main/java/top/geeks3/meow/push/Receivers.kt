package top.geeks3.meow.push

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import top.geeks3.meow.MeowApp
import top.geeks3.meow.data.Message

/** 通知上的「复制验证码」按钮。 */
class CopyCodeReceiver : BroadcastReceiver() {
    companion object {
        private const val EXTRA_CODE = "code"

        fun pendingIntent(context: Context, msg: Message, code: String): PendingIntent {
            val intent = Intent(context, CopyCodeReceiver::class.java)
                .putExtra(EXTRA_CODE, code)
                .putExtra("id", msg.id)
                .putExtra("title", msg.title)
                .putExtra("subtitle", msg.subtitle)
                .putExtra("body", msg.body)
                .putExtra("url", msg.url)
                .putExtra("level", msg.level)
                .putExtra("icon", msg.icon)
            return PendingIntent.getBroadcast(
                context, msg.id.toInt(), intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_CODE) ?: return
        copyCode(context, code)
        Toast.makeText(context, "已复制验证码 $code", Toast.LENGTH_SHORT).show()
        // 重新发出同一条通知，把按钮换成「✅ 已复制」
        val msg = Message(
            intent.getLongExtra("id", 0), intent.getStringExtra("title"), intent.getStringExtra("subtitle"),
            intent.getStringExtra("body"), null, null, intent.getStringExtra("url"), intent.getStringExtra("level"),
            intent.getStringExtra("icon"),
        )
        Notifier.showMessage(context, msg, copied = true)
    }
}

fun copyCode(context: Context, code: String) {
    val clip = ClipData.newPlainText("验证码", code)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // 标记为敏感内容，系统剪贴板预览中不显示明文
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

/** 开机或应用更新后自动恢复推送连接。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = MeowApp.store
        if (store.session() != null && store.pushEnabled) PushService.start(context)
    }
}
