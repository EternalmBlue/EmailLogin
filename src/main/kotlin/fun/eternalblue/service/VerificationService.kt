package `fun`.eternalblue.service

import `fun`.eternalblue.db.EmlDatabase
import `fun`.eternalblue.email.CodeSender
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.security.SecureRandom
import java.util.*

class VerificationService(
    private val plugin: JavaPlugin,
    private val database: EmlDatabase,
    private val codeSender: CodeSender?,
    expirySeconds: Long
) {
    private val random = SecureRandom()
    private val expirySeconds = expirySeconds.coerceAtLeast(1)
    private val expiryMs = this.expirySeconds * 1000L
    private val expiryTicks = this.expirySeconds * 20L

    fun register(player: Player, email: String, onComplete: (EmailSendResult) -> Unit) {
        val pendingSeconds = getActivePendingSeconds(player)
        if (pendingSeconds != null) {
            onComplete(EmailSendResult.Pending(pendingSeconds))
            return
        }
        sendCode(player, email, onComplete)
    }

    fun verify(player: Player, inputCode: String): VerificationOutcome {
        val pending = database.getPending(player.uniqueId) ?: return VerificationOutcome.NotFound
        val now = System.currentTimeMillis()
        if (pending.expiresAt < now) {
            database.deletePending(player.uniqueId)
            return VerificationOutcome.Expired
        }
        if (!pending.code.equals(inputCode, ignoreCase = false)) {
            return VerificationOutcome.CodeMismatch
        }

        database.deletePending(player.uniqueId)
        database.upsertLinked(player.uniqueId, player.name, pending.email, now)
        return VerificationOutcome.Success(pending.email)
    }

    fun sendLoginCode(player: Player, onComplete: (EmailSendResult) -> Unit) {
        val email = database.getLinkedEmail(player.uniqueId)
        if (email == null) {
            onComplete(EmailSendResult.NotLinked)
            return
        }
        val pendingSeconds = getActivePendingSeconds(player.uniqueId)
        if (pendingSeconds != null) {
            onComplete(EmailSendResult.Pending(pendingSeconds))
            return
        }
        sendCode(player, email, onComplete)
    }

    fun verifyLogin(player: Player, inputCode: String): VerificationOutcome {
        val pending = database.getPending(player.uniqueId) ?: return VerificationOutcome.NotFound
        val now = System.currentTimeMillis()
        if (pending.expiresAt < now) {
            database.deletePending(player.uniqueId)
            return VerificationOutcome.Expired
        }
        if (!pending.code.equals(inputCode, ignoreCase = false)) {
            return VerificationOutcome.CodeMismatch
        }

        database.deletePending(player.uniqueId)
        return VerificationOutcome.Success(pending.email)
    }

    fun isLinked(player: Player): Boolean {
        return database.isLinked(player.uniqueId)
    }

    fun getActivePendingSeconds(player: Player): Int? {
        return getActivePendingSeconds(player.uniqueId)
    }

    fun getExpirySeconds(): Long {
        return expirySeconds
    }

    private fun sendCode(player: Player, email: String, onComplete: (EmailSendResult) -> Unit) {
        val code = generateCodeSafely(onComplete) ?: return
        storePending(player.uniqueId, email, code)

        if (codeSender == null) {
            database.deletePending(player.uniqueId)
            onComplete(EmailSendResult.MissingSender)
            return
        }

        sendEmailAsync(player.uniqueId, email, code, codeSender, onComplete)
    }

    fun startCleanupTask(): BukkitTask {
        return plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable { database.deleteExpired(System.currentTimeMillis()) },
            CLEANUP_TICKS,
            CLEANUP_TICKS
        )
    }

    private fun scheduleExpiry(uuid: UUID, code: String) {
        plugin.server.scheduler.runTaskLater(
            plugin,
            Runnable { database.deletePendingIfMatch(uuid, code) },
            expiryTicks
        )
    }

    private fun generateCodeSafely(onComplete: (EmailSendResult) -> Unit): String? {
        return try {
            generateUniqueCode()
        } catch (ex: Exception) {
            plugin.logger.warning("Failed to generate unique code: ${ex.message}")
            onComplete(EmailSendResult.Failure)
            null
        }
    }

    private fun storePending(uuid: UUID, email: String, code: String) {
        val expiresAt = System.currentTimeMillis() + expiryMs
        database.upsertPending(uuid, email, code, expiresAt)
        scheduleExpiry(uuid, code)
    }

    private fun sendEmailAsync(
        uuid: UUID,
        email: String,
        code: String,
        sender: CodeSender,
        onComplete: (EmailSendResult) -> Unit
    ) {
        val seconds = expirySeconds.toInt()
        plugin.server.scheduler.runTaskAsynchronously(plugin, Runnable {
            val outcome = try {
                sender.send(email, code, seconds)
                EmailSendResult.Success(email)
            } catch (ex: Exception) {
                database.deletePending(uuid)
                plugin.logger.warning("Failed to send email to $email: ${ex.message}")
                EmailSendResult.Failure
            }

            plugin.server.scheduler.runTask(plugin, Runnable {
                onComplete(outcome)
            })
        })
    }

    private fun generateCode(): String {
        val number = random.nextInt(1_000_000)
        return String.format(Locale.US, "%06d", number)
    }

    @Synchronized
    private fun generateUniqueCode(): String {
        database.deleteExpired(System.currentTimeMillis())
        repeat(MAX_CODE_ATTEMPTS) {
            val code = generateCode()
            if (!database.hasPendingCode(code)) {
                return code
            }
        }
        error("Unable to generate unique verification code.")
    }

    private fun getActivePendingSeconds(uuid: UUID): Int? {
        val pending = database.getPending(uuid) ?: return null
        val remainingMs = pending.expiresAt - System.currentTimeMillis()
        if (remainingMs <= 0L) {
            database.deletePending(uuid)
            return null
        }
        return ((remainingMs + 999L) / 1000L).toInt()
    }

    companion object {
        private const val CLEANUP_TICKS = 60 * 20L
        private const val MAX_CODE_ATTEMPTS = 20
    }
}

sealed class VerificationOutcome {
    data class Success(val email: String) : VerificationOutcome()
    object NotFound : VerificationOutcome()
    object Expired : VerificationOutcome()
    object CodeMismatch : VerificationOutcome()
}

sealed class EmailSendResult {
    data class Success(val email: String) : EmailSendResult()
    data class Pending(val remainingSeconds: Int) : EmailSendResult()
    object Failure : EmailSendResult()
    object MissingSender : EmailSendResult()
    object NotLinked : EmailSendResult()
}
