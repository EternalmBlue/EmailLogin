package `fun`.eternalblue

import `fun`.eternalblue.auth.AuthMeApiService
import `fun`.eternalblue.auth.AuthMeService
import `fun`.eternalblue.auth.NoopAuthMeService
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
        loadSettings()
        if (!initializeAuthMe()) {
            return
        }
        if (!initializeDatabase()) {
            return
        }
        initializeVerificationService()
        if (!registerCommands()) {
            return
        }
        registerListeners()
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

    private fun loadSettings() {
        messages = Messages.load(this, config.getString("language"))
        requireAuthMe = config.getBoolean("authme.require", true)
    }

    private fun initializeAuthMe(): Boolean {
        val authMeEnabled = isAuthMeEnabled()
        authMeService = if (authMeEnabled) {
            AuthMeApiService()
        } else {
            NoopAuthMeService()
        }

        if (requireAuthMe) {
            if (!authMeEnabled) {
                logger.severe("AuthMe not found or not enabled. Disabling.")
                disablePlugin()
                return false
            }
            if (!authMeService.isReady()) {
                logger.severe("AuthMe API is not ready. Disabling.")
                disablePlugin()
                return false
            }
            return true
        }

        if (!authMeEnabled) {
            logger.warning("AuthMe not found or not enabled. Running without AuthMe integration.")
        } else if (!authMeService.isReady()) {
            logger.warning("AuthMe API is not ready. Running without AuthMe integration.")
        }
        return true
    }

    private fun initializeDatabase(): Boolean {
        database = EmlDatabase(this)
        if (!database.initialize()) {
            disablePlugin()
            return false
        }
        return true
    }

    private fun initializeVerificationService() {
        val emailSender = buildEmailSender()
        val expirySeconds = loadVerificationExpirySeconds()
        verificationService = VerificationService(this, database, emailSender, expirySeconds)
        cleanupTask = verificationService.startCleanupTask()
    }

    private fun loadVerificationExpirySeconds(): Long {
        val seconds = config.getLong("verification.expirySeconds", 180L)
        if (seconds <= 0L) {
            logger.warning("verification.expirySeconds must be positive. Falling back to 180.")
            return 180L
        }
        return seconds
    }

    private fun registerCommands(): Boolean {
        val emlCommand = getCommand("eml")
        if (emlCommand == null) {
            logger.severe("Command 'eml' is not registered in plugin.yml.")
            disablePlugin()
            return false
        }
        val emlExecutor = EmlCommand(authMeService, verificationService, messages, requireAuthMe, this)
        emlCommand.setExecutor(emlExecutor)
        emlCommand.tabCompleter = emlExecutor
        return true
    }

    private fun registerListeners() {
        val reminderEnabled = config.getBoolean("loginReminder.enabled", false)
        val reminderInterval = config.getLong("loginReminder.intervalSeconds", 60L)
        server.pluginManager.registerEvents(
            LoginReminderListener(this, authMeService, messages, reminderEnabled, reminderInterval),
            this
        )
    }

    private fun isAuthMeEnabled(): Boolean {
        val authMePlugin = server.pluginManager.getPlugin("AuthMe")
        return authMePlugin != null && authMePlugin.isEnabled
    }

    private fun disablePlugin() {
        server.pluginManager.disablePlugin(this)
    }
}
