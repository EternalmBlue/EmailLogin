package `fun`.eternalblue.command

import `fun`.eternalblue.auth.AuthMeService
import `fun`.eternalblue.event.PlayerEmailBindEvent
import `fun`.eternalblue.event.PlayerEmailLoginEvent
import `fun`.eternalblue.i18n.Messages
import `fun`.eternalblue.service.EmailSendResult
import `fun`.eternalblue.service.VerificationOutcome
import `fun`.eternalblue.service.VerificationService
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

class EmlCommand(
    private val authMeService: AuthMeService,
    private val verificationService: VerificationService,
    private val messages: Messages,
    private val requireAuthMe: Boolean,
    private val plugin: JavaPlugin
) : CommandExecutor, TabCompleter {
    override fun onCommand(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<String>
    ): Boolean {
        val player = asPlayer(sender) ?: return true
        if (!requirePermission(player, PERMISSION_NODE)) {
            return true
        }

        val subCommand = args.firstOrNull()?.lowercase()
        return when (subCommand) {
            null -> {
                sendHelp(player)
                true
            }

            "help" -> handleHelp(player)
            "login" -> handleLogin(player, args)
            "reg" -> handleRegisterCommand(player, args)
            "link" -> handleLinkCommand(player, args)
            else -> {
                player.sendMessage(messages.get("usage.short"))
                true
            }
        }
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        alias: String,
        args: Array<String>
    ): List<String> {
        if (args.isEmpty()) {
            return emptyList()
        }
        if (args.size == 1) {
            val input = args[0].lowercase()
            val available = mutableListOf<String>()
            if (sender.hasPermission(PERMISSION_HELP)) {
                available.add("help")
            }
            if (sender.hasPermission(PERMISSION_REG)) {
                available.add("reg")
            }
            if (sender.hasPermission(PERMISSION_LINK)) {
                available.add("link")
            }
            if (sender.hasPermission(PERMISSION_LOGIN)) {
                available.add("login")
            }
            return available.filter { it.startsWith(input) }
        }
        return emptyList()
    }

    private fun handleHelp(player: Player): Boolean {
        if (!requirePermission(player, PERMISSION_HELP)) {
            return true
        }
        sendHelp(player)
        return true
    }

    private fun handleRegisterCommand(player: Player, args: Array<String>): Boolean {
        if (!requirePermission(player, PERMISSION_REG)) {
            return true
        }
        if (!checkAuthMeForRegisterOrLink(player)) {
            return true
        }
        return handleRegister(player, args)
    }

    private fun handleLinkCommand(player: Player, args: Array<String>): Boolean {
        if (!requirePermission(player, PERMISSION_LINK)) {
            return true
        }
        if (!checkAuthMeForRegisterOrLink(player)) {
            return true
        }
        return handleLink(player, args)
    }

    private fun handleRegister(player: Player, args: Array<String>): Boolean {
        val email = getRequiredArg(
            player,
            args,
            1,
            "info.reg_usage",
            "${player.name} used /eml reg without email."
        ) ?: return true
        if (!isValidEmail(email)) {
            player.sendMessage(messages.get("error.invalid_email"))
            return true
        }
        sendRegisterVerificationEmail(player, email)
        return true
    }

    private fun handleLink(player: Player, args: Array<String>): Boolean {
        val inputCode = getRequiredArg(
            player,
            args,
            1,
            "info.link_usage",
            "${player.name} used /eml link without code."
        ) ?: return true
        if (!isValidVerificationCode(inputCode)) {
            player.sendMessage(messages.get("error.invalid_code_format"))
            return true
        }
        return handleLinkOutcome(player, verificationService.verify(player, inputCode))
    }

    private fun handleLogin(player: Player, args: Array<String>): Boolean {
        if (!requirePermission(player, PERMISSION_LOGIN)) {
            return true
        }
        if (!checkAuthMeForLogin(player)) {
            return true
        }

        if (!verificationService.isLinked(player)) {
            player.sendMessage(messages.get("error.no_binding"))
            plugin.logger.info("${player.name} tried /eml login without a binding.")
            return true
        }

        if (args.size < 2) {
            sendLoginVerificationEmail(player)
            return true
        }

        val inputCode = args[1]
        if (!isValidVerificationCode(inputCode)) {
            player.sendMessage(messages.get("error.invalid_code_format"))
            return true
        }
        return handleLoginOutcome(player, verificationService.verifyLogin(player, inputCode))
    }

    private fun sendHelp(sender: CommandSender) {
        sender.sendMessage(messages.get("help.usage_title"))
        sender.sendMessage(messages.get("help.reg_line"))
        sender.sendMessage(messages.get("help.link_line"))
        sender.sendMessage(messages.get("help.login_line"))
    }

    private fun asPlayer(sender: CommandSender): Player? {
        if (sender !is Player) {
            sender.sendMessage(messages.get("error.only_players"))
            return null
        }
        return sender
    }

    private fun requirePermission(player: Player, permission: String): Boolean {
        if (!player.hasPermission(permission)) {
            player.sendMessage(messages.get("error.no_permission"))
            return false
        }
        return true
    }

    private fun checkAuthMeForRegisterOrLink(player: Player): Boolean {
        if (!requireAuthMe) {
            return true
        }
        if (!authMeService.isReady()) {
            player.sendMessage(messages.get("error.authme_not_ready"))
            return false
        }
        if (!authMeService.isRegistered(player)) {
            player.sendMessage(messages.get("error.authme_register_required"))
            return false
        }
        if (!authMeService.isAuthenticated(player)) {
            player.sendMessage(messages.get("error.must_login"))
            return false
        }
        return true
    }

    private fun checkAuthMeForLogin(player: Player): Boolean {
        if (!requireAuthMe) {
            return true
        }
        if (!authMeService.isReady()) {
            player.sendMessage(messages.get("error.authme_not_ready"))
            return false
        }
        if (!authMeService.isRegistered(player)) {
            player.sendMessage(messages.get("error.authme_register_required"))
            return false
        }
        if (authMeService.isAuthenticated(player)) {
            player.sendMessage(messages.get("error.already_logged"))
            return false
        }
        return true
    }

    private fun getRequiredArg(
        player: Player,
        args: Array<String>,
        index: Int,
        usageKey: String,
        logMessage: String
    ): String? {
        if (args.size <= index) {
            player.sendMessage(messages.get(usageKey))
            plugin.logger.info(logMessage)
            return null
        }
        return args[index]
    }

    private fun sendRegisterVerificationEmail(player: Player, email: String) {
        val pendingSeconds = verificationService.getActivePendingSeconds(player)
        if (pendingSeconds != null) {
            player.sendMessage(messages.format("error.reg_code_pending", "seconds" to pendingSeconds))
            plugin.logger.info("${player.name} attempted registration email before previous code expired.")
            return
        }
        player.sendMessage(messages.get("info.sending_verification"))
        plugin.logger.info("${player.name} requested verification email to $email.")
        verificationService.register(player, email) { result ->
            when (result) {
                is EmailSendResult.Success -> {
                    player.sendMessage(messages.format("info.verification_sent", "email" to result.email))
                    player.sendMessage(messages.format("info.reg_link_hint", "seconds" to verificationService.getExpirySeconds()))
                    plugin.logger.info("Verification email sent to ${player.name} (${result.email}).")
                }

                is EmailSendResult.Pending -> {
                    player.sendMessage(messages.format("error.reg_code_pending", "seconds" to result.remainingSeconds))
                    plugin.logger.info("${player.name} attempted registration email before previous code expired.")
                }

                EmailSendResult.MissingSender -> {
                    player.sendMessage(messages.get("error.sender_missing"))
                    plugin.logger.warning("Email sender is not configured. ${player.name} reg request ignored.")
                }

                EmailSendResult.Failure -> {
                    player.sendMessage(messages.get("error.send_failed"))
                    plugin.logger.warning("Failed to send verification email to ${player.name} ($email).")
                }

                EmailSendResult.NotLinked -> {
                    player.sendMessage(messages.get("error.unexpected"))
                    plugin.logger.warning("${player.name} reg request returned NotLinked.")
                }
            }
        }
    }

    private fun sendLoginVerificationEmail(player: Player) {
        val pendingSeconds = verificationService.getActivePendingSeconds(player)
        if (pendingSeconds != null) {
            player.sendMessage(messages.format("error.login_code_pending", "seconds" to pendingSeconds))
            plugin.logger.info("${player.name} attempted login email before previous code expired.")
            return
        }
        player.sendMessage(messages.get("info.sending_login"))
        plugin.logger.info("${player.name} requested a login verification email.")
        verificationService.sendLoginCode(player) { result ->
            when (result) {
                is EmailSendResult.Success -> {
                    player.sendMessage(messages.format("info.verification_sent", "email" to result.email))
                    player.sendMessage(messages.format("info.login_link_hint", "seconds" to verificationService.getExpirySeconds()))
                    plugin.logger.info("Login email sent to ${player.name} (${result.email}).")
                }

                is EmailSendResult.Pending -> {
                    player.sendMessage(messages.format("error.login_code_pending", "seconds" to result.remainingSeconds))
                    plugin.logger.info("${player.name} attempted login email before previous code expired.")
                }

                EmailSendResult.MissingSender -> {
                    player.sendMessage(messages.get("error.sender_missing"))
                    plugin.logger.warning("Email sender is not configured. ${player.name} login request ignored.")
                }

                EmailSendResult.Failure -> {
                    player.sendMessage(messages.get("error.send_failed"))
                    plugin.logger.warning("Failed to send login email to ${player.name}.")
                }

                EmailSendResult.NotLinked -> {
                    player.sendMessage(messages.get("error.no_binding"))
                    plugin.logger.info("${player.name} tried /eml login without a binding.")
                }
            }
        }
    }

    private fun handleLinkOutcome(player: Player, result: VerificationOutcome): Boolean {
        return when (result) {
            is VerificationOutcome.Success -> {
                plugin.server.pluginManager.callEvent(PlayerEmailBindEvent(player, result.email))
                player.sendMessage(messages.format("info.email_linked", "email" to result.email))
                plugin.logger.info("Linked ${player.name} to ${result.email}.")
                true
            }

            VerificationOutcome.NotFound -> {
                player.sendMessage(messages.get("error.no_pending"))
                plugin.logger.info("${player.name} tried /eml link without pending entry.")
                true
            }

            VerificationOutcome.Expired -> {
                player.sendMessage(messages.get("error.verification_expired_reg"))
                plugin.logger.info("${player.name} tried /eml link but entry expired.")
                true
            }

            VerificationOutcome.CodeMismatch -> {
                player.sendMessage(messages.get("error.code_mismatch"))
                plugin.logger.info("${player.name} provided an invalid verification code.")
                true
            }
        }
    }

    private fun handleLoginOutcome(player: Player, result: VerificationOutcome): Boolean {
        return when (result) {
            is VerificationOutcome.Success -> {
                if (requireAuthMe) {
                    authMeService.forceLogin(player)
                }
                plugin.server.pluginManager.callEvent(PlayerEmailLoginEvent(player, result.email))
                player.sendMessage(messages.get("info.login_success"))
                plugin.logger.info("Login by code succeeded for ${player.name}.")
                true
            }

            VerificationOutcome.NotFound -> {
                player.sendMessage(messages.get("error.no_pending_login"))
                plugin.logger.info("${player.name} tried /eml login without pending entry.")
                true
            }

            VerificationOutcome.Expired -> {
                player.sendMessage(messages.get("error.verification_expired_login"))
                plugin.logger.info("${player.name} tried /eml login but entry expired.")
                true
            }

            VerificationOutcome.CodeMismatch -> {
                player.sendMessage(messages.get("error.code_mismatch"))
                plugin.logger.info("${player.name} provided an invalid login code.")
                true
            }
        }
    }

    private fun isValidEmail(email: String): Boolean {
        return EMAIL_REGEX.matches(email)
    }

    private fun isValidVerificationCode(code: String): Boolean {
        return CODE_REGEX.matches(code)
    }

    companion object {
        const val PERMISSION_NODE = "emaillogin.eml"
        const val PERMISSION_REG = "emaillogin.eml.reg"
        const val PERMISSION_LINK = "emaillogin.eml.link"
        const val PERMISSION_LOGIN = "emaillogin.eml.login"
        const val PERMISSION_HELP = "emaillogin.eml.help"
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        private val CODE_REGEX = Regex("^\\d{6}$")
    }
}
