package top.geeks3.meow.otp

import org.junit.Assert.assertEquals
import org.junit.Test

// 与网页端 otp.js 使用同一组样例，保证两端识别结果一致
class OtpExtractorTest {
    private fun check(want: String?, body: String, vararg context: String?) =
        assertEquals(body, want, OtpExtractor.extract(body, *context))

    @Test fun simplifiedChinese() {
        check("482913", "【淘宝】验证码 482913，您正在登录，5分钟内有效，请勿泄露。")
        check("556677", "【招商银行】您尾号1234的账户正在进行支付，动态密码为556677，金额88.00元。")
        check("8823", "您的验证码是：8823，有效期10分钟。【美团】")
        check("7G4K2A", "【京东】校验码 7G4K2A，请在5分钟内完成验证。")
        check("624013", "【支付宝】624013（动态码），用于身份验证，请勿告诉他人。")
        check("3051", "【微信】你的登录验证码为 3051，30分钟内有效。")
        check("98433", "Steam：使用代码 98433 以将此手机添加到您的帐户", "iPhone的新验证码")
        check("111843", "【哔哩哔哩】111843为本次登录验证的手机验证码，请勿泄漏此验证码 SIM1_ SubId：4 2026-02-26 01:00", "x")
        check("JNWGH", "【优速通】使用代码 JNWGH 来更改您帐户的凭据", "t")
    }

    @Test fun traditionalChinese() {
        check("581204", "【台灣大哥大】您的驗證碼為 581204，請於5分鐘內輸入。")
        check("902114", "[HSBC] 您的一次性密碼為 902114，此密碼將於10分鐘後失效。")
        check("7731", "【中華電信】簡訊驗證碼：7731，請勿洩漏給他人。")
        check("KQ8812", "您的登入碼是 KQ8812，有效時間5分鐘。")
        check("330198", "【國泰世華】您卡號末四碼尾號5566消費NT$1,200，確認碼 330198。")
        check("537427", "恒生: Apple Pay登記之卡號尾數0963，在輸入密碼之前，請確認詳情正確，切勿向任何人透露此密碼。啟動碼為537427。", "t")
        check("68666241", "滙豐：您的身分認證之一次性驗證編碼是 68666241，請勿向任何人透露此編碼。", "t")
    }

    @Test fun english() {
        check("739201", "Your verification code is 739201. It expires in 10 minutes.")
        check("482913", "G-482913 is your Google verification code.")
        check("123456", "123456 is your Instagram code. Don't share it.")
        check("4821", "Your Uber code: 4821. Reply STOP to unsubscribe.")
        check("902811", "Use 902811 as your one-time passcode for Microsoft account.")
        check("551203", "Apple Account Code for iPhone: 551203. Don't share it with anyone.")
        check("448812", "Your OTP for transaction of $250.00 is 448812. Valid for 5 mins.")
        check("280149", "[WeChat] Your Weixin is linking or verifying mobile number (280149). Don't forward the code! SIM2_ SubId：5", "#WeChat")
        check("112233", "G-112233 is your verification code.", "Google", null)
    }

    @Test fun codeOnlyBodyUsesTitle() {
        check("123456", "123456", "验证码")
        check("123456", "G-123456", "Google 验证码")
        check("8812", "  8812。", "Verification code")
        check(null, "8812", "Price change!")
    }

    @Test fun notVerificationCodes() {
        check(null, "【顺丰】您的快件已签收，如有疑问请致电95338。")
        check(null, "【中国移动】您本月话费账单 58.00 元，2026年10月28日出账。")
        check(null, "Your order #88421 has shipped and will arrive on 2026-10-30.")
        check(null, "【中華電信】您本期帳單金額 NT$1,299 元，繳費期限 2026/11/05。")
        check(null, "Meeting moved to 14:30 tomorrow, room 2201.")
        check(null, "")
        check(null, "您的取件码 8812", "iPhone的新验证码")
        check(null, "滙豐：我們收到您信用卡結尾號碼 5576 的一項卡付款交易", "iPhone的新验证码")
        check(null, "The code review for PR ABCD is ready.", "t")
        check(null, "Your verification code was sent. Contact SUPPORT for help.", "t")
    }
}
