package top.geeks3.meow.otp

/**
 * 识别验证码短信并提取验证码（简体 / 繁体中文 / 英文），与网页端 bark_front/src/otp.js 规则一致。
 * 思路：找关键词 → 取 4-8 位含数字的独立字母数字串 → 排除尾号/金额/时长/年份等干扰 → 按与关键词的距离打分取最优。
 * 关键词只在正文中查找：不少转发工具会把固定的「xx验证码」写进标题，若用标题关键词会把卡号、尾号等误判为验证码。
 */
object OtpExtractor {
    private val KEYWORDS = listOf(
        // 简体
        "验证码", "校验码", "检验码", "确认码", "激活码", "动态码", "动态密码", "短信码", "安全码",
        "登录码", "授权码", "认证码", "验证代码", "一次性密码", "口令", "代码", "验证编码",
        // 繁体
        "驗證碼", "校驗碼", "檢驗碼", "確認碼", "啟用碼", "啟動碼", "動態碼", "動態密碼", "簡訊碼",
        "短訊碼", "登入碼", "登錄碼", "授權碼", "認證碼", "驗證代碼", "一次性密碼", "安全碼", "代碼", "驗證編碼",
        // 英文
        "verification code", "security code", "login code", "sign-in code", "sign in code",
        "one-time password", "one time password", "one-time passcode", "one time passcode",
        "one-time code", "one time code", "passcode", "otp", "2fa code", "authentication code",
        "auth code", "confirmation code", "code",
    )

    // 长关键词优先匹配，英文关键词要求词边界
    private val KEYWORD_RE = Regex(
        KEYWORDS.sortedByDescending { it.length }.joinToString("|") { k ->
            if (k.first().isLetterOrDigit() && k.first().code < 128) "(?:^|[^A-Za-z])${Regex.escape(k)}(?![A-Za-z])"
            else Regex.escape(k)
        },
        RegexOption.IGNORE_CASE,
    )
    private val LEADING_NON_WORD = Regex("^[^A-Za-z\\u4e00-\\u9fff]")

    // 候选前面紧跟这些词时不是验证码（尾号、金额、有效期等）
    private val NOISE_BEFORE = Regex(
        """(?:尾号|尾號|尾数|尾數|结尾号码|結尾號碼|号码|號碼|卡号|卡號|手机号|手機號|电话|電話|积分|積分|登录\s*ID|登入\s*ID|ID|订单号?|訂單號?|单号|單號|编号|編號|金额|金額|¥|￥|\$|HK\$|NT\$|USD|RMB|HKD|有效期|有效时间|有效時間|valid for|expires? in|within|order\s*#?|no\.?|#)\s*[:：]?\s*$""",
        RegexOption.IGNORE_CASE,
    )
    // 候选后面紧跟时间、金额单位时不是验证码
    private val NOISE_AFTER = Regex(
        """^\s*(?:分钟|分鐘|小时|小時|秒|天|日|元|块|塊|年|月|minutes?|mins?|hours?|hrs?|seconds?|secs?|days?)""",
        RegexOption.IGNORE_CASE,
    )
    // 正文只有验证码本身（可带少量标点 / 前缀如 G-）
    private val CODE_ONLY_BODY = Regex("""^[^A-Za-z0-9一-鿿]*(?:[A-Za-z]{1,5}-\s*)?[A-Za-z0-9]{4,8}[^A-Za-z0-9一-鿿]*$""")
    // 候选前面紧跟「是 / 为 / is / :」等引导词时更可能是验证码
    private val LEAD_IN = Regex("""(?:是|为|為|is|are|:|：|code)\s*[:：]?\s*$""", RegexOption.IGNORE_CASE)
    private val CANDIDATE = Regex("[A-Za-z0-9]{4,8}")
    private val YEAR = Regex("^(?:19|20)\\d{2}$")
    private val UPPER_LETTERS = Regex("^[A-Z]{4,8}$")

    // 下划线也算词内字符，避免把「SIM1_ SubId」这类附加信息中的 SIM1 当作独立串
    private fun isWordChar(ch: Char?) = ch != null && (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_')

    private fun findKeywords(text: String): List<IntRange> = KEYWORD_RE.findAll(text).map { m ->
        val offset = m.value.length - m.value.replace(LEADING_NON_WORD, "").length
        (m.range.first + offset) until (m.range.last + 1)
    }.toList()

    /** body 为正文；context（标题、副标题）仅在正文基本只有验证码时用于判断是否验证码消息。 */
    fun extract(body: String?, vararg context: String?): String? {
        val ctx = context.filterNotNull().filter { it.isNotEmpty() }
        val text = body?.trim()?.takeIf { it.isNotEmpty() } ?: ctx.joinToString("\n")
        if (text.isEmpty()) return null

        var keywords = findKeywords(text)
        if (keywords.isEmpty()) {
            if (!CODE_ONLY_BODY.matches(text) || ctx.none { findKeywords(it).isNotEmpty() }) return null
            keywords = listOf(0 until 0) // 正文只有验证码本身，按正文开头计算距离
        }

        var best: String? = null
        var bestScore = Int.MAX_VALUE
        for (m in CANDIDATE.findAll(text)) {
            val start = m.range.first
            val end = m.range.last + 1
            val token = m.value
            if (isWordChar(text.getOrNull(start - 1)) || isWordChar(text.getOrNull(end))) continue // 不是独立的串
            val lettersOnly = token.none { it.isDigit() }
            if (lettersOnly && !UPPER_LETTERS.matches(token)) continue // 须含数字，或为全大写字母码
            val after = text.substring(end)
            if (YEAR.matches(token) && after.firstOrNull()?.let { it in "年-/." } == true) continue // 年份
            if (token.all { it.isDigit() } && after.length >= 2 && after[0] in ".," && after[1].isDigit()) continue // 小数 / 千分位金额
            if (NOISE_BEFORE.containsMatchIn(text.substring(maxOf(0, start - 10), start))) continue
            if (NOISE_AFTER.containsMatchIn(text.substring(end, minOf(text.length, end + 8)))) continue

            val dist = keywords.minOf { k ->
                val s = k.first
                val e = k.last + 1
                when {
                    start >= e -> start - e
                    end <= s -> s - end
                    else -> 0
                }
            }
            if (lettersOnly && dist > 3) continue // 纯字母码只接受紧跟在关键词后的，避免误报
            val leadIn = if (LEAD_IN.containsMatchIn(text.substring(maxOf(0, start - 8), start))) -10 else 0
            val score = dist + leadIn + (if (token.all { it.isDigit() }) 0 else 5) + (if (token.length <= 6) 0 else 2)
            if (score < bestScore) {
                best = token
                bestScore = score
            }
        }
        return if (bestScore <= 30) best else null
    }
}
