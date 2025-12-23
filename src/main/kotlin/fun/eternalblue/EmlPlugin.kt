package `fun`.eternalblue

import `fun`.eternalblue.auth.AuthMeService
import `fun`.eternalblue.command.EmlCommand
import `fun`.eternalblue.db.EmlDatabase
import `fun`.eternalblue.email.CodeSender
import `fun`.eternalblue.email.SmtpConfig
import `fun`.eternalblue.email.SmtpEmailSender
import `fun`.eternalblue.i18n.Messages
import `fun`.eternalblue.listener.LoginReminderListener
import `fun`.eternalblue.service.VerificationService
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

class EmlPlugin : JavaPlugin() {
    private lateinit var authMeService: AuthMeService
    private lateinit var database: EmlDatabase
    private lateinit var verificationService: VerificationService
    private lateinit var messages: Messages
    private var requireAuthMe: Boolean = true
    private var cleanupTask: BukkitTask? = null

    override fun onEnable() {
        saveDefaultConfig()
        messages = Messages.load(this, config.getString("language"))
        requireAuthMe = config.getBoolean("authme.require", true)

        authMeService = AuthMeService(this)
        if (!authMeService.initialize(requireAuthMe) && requireAuthMe) {
            server.pluginManager.disablePlugin(this)
            return
        }

        database = EmlDatabase(this)
        if (!database.initialize()) {
            server.pluginManager.disablePlugin(this)
            return
        }

        val emailSender = buildEmailSender()
        verificationService = VerificationService(this, database, emailSender)
        cleanupTask = verificationService.startCleanupTask()

        val emlCommand = getCommand("eml")
        if (emlCommand == null) {
            logger.severe("Command 'eml' is not registered in plugin.yml.")
            server.pluginManager.disablePlugin(this)
            return
        }
        val emlExecutor = EmlCommand(authMeService, verificationService, messages, requireAuthMe, this)
        emlCommand.setExecutor(emlExecutor)
        emlCommand.tabCompleter = emlExecutor

        val reminderEnabled = config.getBoolean("loginReminder.enabled", false)
        val reminderInterval = config.getLong("loginReminder.intervalSeconds", 60L)
        server.pluginManager.registerEvents(
            LoginReminderListener(this, authMeService, messages, reminderEnabled, reminderInterval),
            this
        )
    }

    override fun onDisable() {
        cleanupTask?.cancel()
        if (::database.isInitialized) {
            database.close()
        }
    }

    private fun buildEmailSender(): CodeSender? {
        val smtpConfig = SmtpConfig.load(this)
        if (smtpConfig == null) {
            logger.warning("SMTP is not configured. /eml reg will not send emails.")
            return null
        }
        return SmtpEmailSender(smtpConfig)
    }
}
