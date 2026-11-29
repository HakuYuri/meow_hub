package top.geeks3.meow.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Bitmap
import android.os.Looper
import androidx.core.app.NotificationCompat
import coil3.SingletonImageLoader
import coil3.executeBlocking
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlin.concurrent.thread
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import top.geeks3.meow.MainActivity
import top.geeks3.meow.R
import top.geeks3.meow.data.Message
import top.geeks3.meow.otp.OtpExtractor

object Notifier {
    const val CHANNEL_MESSAGES = "messages"
    const val CHANNEL_PASSIVE = "passive"
    const val CHANNEL_SERVICE = "service"
    const val SERVICE_NOTIFICATION_ID = 1
    private const val SUMMARY_NOTIFICATION_ID = 2
    private const val NOTICE_NOTIFICATION_ID = 3
    private const val AUTH_NOTIFICATION_ID = 4

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(CHANNEL_MESSAGES, "推送消息", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "收到的推送消息"
            },
            NotificationChannel(CHANNEL_PASSIVE, "静默消息", NotificationManager.IMPORTANCE_LOW).apply {
                description = "level=passive 的推送，只在通知栏显示，不响铃"
            },
            NotificationChannel(CHANNEL_SERVICE, "后台连接", NotificationManager.IMPORTANCE_MIN).apply {
                description = "保持与服务器的连接，用于实时接收推送"
                setShowBadge(false)
            },
        ))
    }

    private fun canNotify(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun serviceNotification(context: Context, status: String) =
        NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_meow)
            .setContentTitle("Meow 正在接收推送")
            .setContentText(status)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openAppIntent(context, 0))
            .build()

    fun updateServiceNotification(context: Context, status: String) {
        if (!canNotify(context)) return
        NotificationManagerCompat.from(context).notify(SERVICE_NOTIFICATION_ID, serviceNotification(context, status))
    }

    /** 弹出一条消息通知；识别出验证码时附带「复制验证码」按钮，复制后按钮变为「✅ 已复制」。 */
    fun showMessage(context: Context, msg: Message, copied: Boolean = false) {
        if (!canNotify(context)) return
        val icon = msg.icon ?: return post(context, msg, copied, null)
        // 图标需要先下载（Coil 有内存和磁盘缓存，重复的图标很快）；主线程上调用时放到后台线程，避免卡住界面
        if (Looper.myLooper() == Looper.getMainLooper()) thread { post(context, msg, copied, loadIcon(context, icon)) }
        else post(context, msg, copied, loadIcon(context, icon))
    }

    /** 下载并缩放消息图标，失败时返回 null（通知照常发出，只是不带图标）。 */
    private fun loadIcon(context: Context, url: String): Bitmap? = runCatching {
        val size = context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
        val request = ImageRequest.Builder(context).data(url).size(size).allowHardware(false).build()
        (SingletonImageLoader.get(context).executeBlocking(request) as? SuccessResult)?.image?.toBitmap()
    }.getOrNull()

    private fun post(context: Context, msg: Message, copied: Boolean, largeIcon: Bitmap?) {
        val notificationId = msg.id.toInt()
        val title = msg.title?.takeIf { it.isNotBlank() } ?: msg.subtitle?.takeIf { it.isNotBlank() } ?: "Meow"
        val text = msg.body.orEmpty()
        val bigText = if (!msg.title.isNullOrBlank() && !msg.subtitle.isNullOrBlank()) "${msg.subtitle}\n$text" else text

        val contentIntent = msg.url?.let { url ->
            PendingIntent.getActivity(
                context, notificationId,
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } ?: openAppIntent(context, notificationId)

        val builder = NotificationCompat.Builder(context, if (msg.level == "passive") CHANNEL_PASSIVE else CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_meow)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
        largeIcon?.let { builder.setLargeIcon(it) }

        OtpExtractor.extract(msg.body, msg.title, msg.subtitle)?.let { code ->
            val label = if (copied) "✅ 已复制" else "复制验证码 $code"
            builder.addAction(0, label, CopyCodeReceiver.pendingIntent(context, msg, code))
        }
        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    /** 离线期间积压太多时只弹一条汇总通知。 */
    fun showSummary(context: Context, total: Int, latest: Message) {
        if (!canNotify(context)) return
        val latestText = listOfNotNull(latest.title, latest.body).joinToString(" · ")
        NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                .setSmallIcon(R.drawable.ic_stat_meow)
                .setContentTitle("离线期间收到 $total 条新消息")
                .setContentText("最新：$latestText")
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context, SUMMARY_NOTIFICATION_ID))
                .build())
    }

    /** 服务端下发的临时通知（如找回密码验证码），不在消息历史中。 */
    fun showNotice(context: Context, title: String, body: String) {
        showMessage(context, Message(-NOTICE_NOTIFICATION_ID.toLong(), title, null, body, null, null, null, null))
    }

    fun showAuthExpired(context: Context) {
        if (!canNotify(context)) return
        NotificationManagerCompat.from(context).notify(AUTH_NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_MESSAGES)
                .setSmallIcon(R.drawable.ic_stat_meow)
                .setContentTitle("Meow 登录已失效")
                .setContentText("密码可能已在其他地方修改，请重新登录以继续接收推送")
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(context, AUTH_NOTIFICATION_ID))
                .build())
    }
}
