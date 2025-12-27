package `fun`.eternalblue.email

import jakarta.mail.*
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.*

class SmtpEmailSender(private val config: SmtpConfig) : CodeSender {
    override fun send(target: String, code: String, seconds: Int) {
        val session = createSession(buildProperties())
        val message = buildMessage(session, target, code, seconds)
        Transport.send(message)
    }

    private fun buildProperties(): Properties {
        return Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", config.host)
            put("mail.smtp.port", config.port.toString())
            val timeoutMs = SmtpConfig.timeoutMs()
            put("mail.smtp.connectiontimeout", timeoutMs.toString())
            put("mail.smtp.timeout", timeoutMs.toString())
            put("mail.smtp.writetimeout", timeoutMs.toString())
            if (config.useSsl) {
                put("mail.smtp.ssl.enable", "true")
            } else {
                put("mail.smtp.starttls.enable", "true")
            }
        }
    }

    private fun createSession(props: Properties): Session {
        return Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication {
                return PasswordAuthentication(config.username, config.password)
            }
        })
    }

    private fun buildMessage(session: Session, target: String, code: String, seconds: Int): MimeMessage {
        return MimeMessage(session).apply {
            setFrom(InternetAddress(config.username, config.fromName))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(target))
            subject = config.subject
            setContent(buildVerifyEmailHtml(code, seconds), "text/html; charset=UTF-8")
        }
    }

    private fun buildVerifyEmailHtml(code: String, seconds: Int): String {
        return """
            <!DOCTYPE html>
            <html lang="zh-CN">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Minecraft 验证码</title>
                <style>
                    body {
                        background-color: #f4f6f8;
                        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI",
                                     Roboto, "Helvetica Neue", Arial, sans-serif;
                        margin: 0;
                        padding: 0;
                    }
                    .container {
                        max-width: 520px;
                        margin: 40px auto;
                        background: #ffffff;
                        border-radius: 8px;
                        box-shadow: 0 4px 12px rgba(0, 0, 0, 0.08);
                        overflow: hidden;
                    }
                    .header {
                        background: #2d7cff;
                        color: #ffffff;
                        padding: 20px;
                        font-size: 18px;
                        font-weight: 600;
                        text-align: center;
                    }
                    .content {
                        padding: 24px;
                        color: #333333;
                        line-height: 1.6;
                        font-size: 14px;
                    }
                    .code-box {
                        margin: 24px 0;
                        text-align: center;
                    }
                    .code {
                        display: inline-block;
                        padding: 12px 24px;
                        font-size: 28px;
                        font-weight: bold;
                        letter-spacing: 6px;
                        color: #2d7cff;
                        background: #f0f6ff;
                        border-radius: 6px;
                    }
                    .tip {
                        font-size: 13px;
                        color: #666666;
                        margin-top: 16px;
                    }
                    .footer {
                        background: #fafafa;
                        padding: 16px;
                        text-align: center;
                        font-size: 12px;
                        color: #999999;
                    }
                </style>
            </head>
            <body>
                <div class="container">
                    <div class="header">
                        Minecraft 登录 / 注册验证
                    </div>
                    <div class="content">
                        <p>你好，</p>
                        <p>你正在为 Minecraft 账号进行登录或注册操作，你的验证码如下：</p>

                        <div class="code-box">
                            <div class="code">$code</div>
                        </div>

                        <p class="tip">
                            - 验证码有效期为 <b>$seconds 秒</b>。<br>
                            - 请勿将验证码泄露给他人。
                        </p>

                        <p class="tip">
                            如果这不是你的操作，请忽略此邮件。
                        </p>
                    </div>
                    <div class="footer">
                        本邮件由系统自动发送，请勿直接回复。
                    </div>
                </div>
            </body>
            </html>
        """.trimIndent()
    }
}
