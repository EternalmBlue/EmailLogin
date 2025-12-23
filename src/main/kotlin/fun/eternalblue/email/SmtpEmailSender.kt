package `fun`.eternalblue.email

import jakarta.mail.Authenticator
import jakarta.mail.Message
import jakarta.mail.PasswordAuthentication
import jakarta.mail.Session
import jakarta.mail.Transport
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.util.Properties

class SmtpEmailSender(private val config: SmtpConfig) : CodeSender {
    override fun send(target: String, code: String, seconds: Int) {
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.host", config.host)
            put("mail.smtp.port", config.port.toString())
            put("mail.smtp.connectiontimeout", config.timeoutMs.toString())
            put("mail.smtp.timeout", config.timeoutMs.toString())
            put("mail.smtp.writetimeout", config.timeoutMs.toString())
            if (config.useSsl) {
                put("mail.smtp.ssl.enable", "true")
            } else {
                put("mail.smtp.starttls.enable", "true")
            }
        }

        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication {
                return PasswordAuthentication(config.username, config.password)
            }
        })

        val message = MimeMessage(session).apply {
            setFrom(InternetAddress(config.username, config.fromName))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(target))
            subject = config.subject
            setContent(buildVerifyEmailHtml(code, seconds), "text/html; charset=UTF-8")
        }

        Transport.send(message)
    }

    private fun buildVerifyEmailHtml(code: String, seconds: Int): String {
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Minecraft verification code</title>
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
                        Minecraft Login / Sign-up Verification
                    </div>
                    <div class="content">
                        <p>Hello,</p>
                        <p>You are trying to log in or sign up for your Minecraft account. Your verification code is:</p>

                        <div class="code-box">
                            <div class="code">$code</div>
                        </div>

                        <p class="tip">
                            - This code is valid for <b>$seconds seconds</b>.<br>
                            - Do not share this code with anyone.
                        </p>

                        <p class="tip">
                            If you did not request this, you can safely ignore this email.
                        </p>
                    </div>
                    <div class="footer">
                        This email was sent automatically by the system. Please do not reply directly.
                    </div>
                </div>
            </body>
            </html>
        """.trimIndent()
    }
}
