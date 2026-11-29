package top.geeks3.meow.data

import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun JSONObject.str(key: String): String? = if (isNull(key)) null else optString(key)

data class Message(
    val id: Long,
    val title: String?,
    val subtitle: String?,
    val body: String?,
    val createdAt: String?,
    val deletedAt: String?,
    /** Bark 参数：点击通知打开的链接 */
    val url: String?,
    /** Bark 参数：active / timeSensitive / passive / critical */
    val level: String?,
    /** Bark 参数：自定义图标地址；没有或为 Bark 默认头像时为 null */
    val icon: String? = null,
) {
    companion object {
        fun from(o: JSONObject): Message {
            val params = o.optJSONObject("params")
            return Message(
                id = o.getLong("id"),
                title = o.str("title"),
                subtitle = o.str("subtitle"),
                body = o.str("body"),
                createdAt = o.str("created_at"),
                deletedAt = o.str("deleted_at"),
                url = params?.str("url")?.takeIf { it.isNotBlank() },
                level = params?.str("level"),
                icon = params?.str("icon")?.trim()?.takeIf { isCustomIcon(it) },
            )
        }
    }

    fun matches(query: String): Boolean =
        query.isBlank() || listOfNotNull(title, subtitle, body).any { it.contains(query, ignoreCase = true) }
}

/** Bark 默认头像不算自定义图标，这类消息保持纯文字样式。 */
private val DEFAULT_ICONS = setOf("https://day.app/assets/images/avatar.jpg", "https://day.app/assets/images/avatar.png")

private fun isCustomIcon(url: String) =
    (url.startsWith("https://") || url.startsWith("http://")) && url.substringBefore('?').trimEnd('/') !in DEFAULT_ICONS

data class Device(val id: Long, val url: String, val note: String?)

private val DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

/** 服务端时间是不带时区的本地时间（ISO 格式）。 */
fun parseServerTime(value: String?): LocalDateTime? =
    value?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

fun formatServerTime(value: String?): String =
    parseServerTime(value)?.format(DISPLAY_TIME) ?: value.orEmpty()
