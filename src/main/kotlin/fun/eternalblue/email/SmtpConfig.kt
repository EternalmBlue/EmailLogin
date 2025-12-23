package `fun`.eternalblue.email

import org.bukkit.plugin.java.JavaPlugin

data class SmtpConfig(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val fromName: String,
    val subject: String,
    val useSsl: Boolean,
    val timeoutMs: Int
) {
    companion object {
        fun load(plugin: JavaPlugin): SmtpConfig? {
            val cfg = plugin.config
            val envUser = System.getenv("SMTP_USER")?.trim().orEmpty()
            val envPass = System.getenv("SMTP_PASS")?.trim().orEmpty()
            val cfgUser = cfg.getString("smtp.username")?.trim().orEmpty()
            val cfgPass = cfg.getString("smtp.password")?.trim().orEmpty()

            val username = if (envUser.isNotEmpty()) envUser else cfgUser
            val password = if (envPass.isNotEmpty()) envPass else cfgPass
            if (username.isBlank() || password.isBlank()) {
                return null
            }

            val host = cfg.getString("smtp.host")?.trim().orEmpty().ifEmpty { "smtp.qq.com" }
            val port = cfg.getInt("smtp.port", 465)
            val useSsl = cfg.getBoolean("smtp.ssl", true)
            val fromName = cfg.getString("smtp.fromName")?.trim().orEmpty()
                .ifEmpty { "Minecraft Login / Sign-up Verification" }
            val subject = cfg.getString("smtp.subject")?.trim().orEmpty()
                .ifEmpty { "Minecraft verification code" }
            val timeoutMs = cfg.getInt("smtp.timeoutMs", 10000)

            return SmtpConfig(
                host = host,
                port = port,
                username = username,
                password = password,
                fromName = fromName,
                subject = subject,
                useSsl = useSsl,
                timeoutMs = timeoutMs
            )
        }
    }
}
