package `fun`.eternalblue.service

import `fun`.eternalblue.db.EmlDatabase
import `fun`.eternalblue.email.CodeSender
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

class VerificationService(
    private val plugin: JavaPlugin,
    private val database: EmlDatabase,
    private val codeSender: CodeSender?
) {
    private val random = SecureRandom()

    fun register(player: Player, email: String, onComplete: (EmailSendResult) -> Unit) {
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

    private fun sendCode(player: Player, email: String, onComplete: (EmailSendResult) -> Unit) {
        val code = try {
            generateUniqueCode()
        } catch (ex: Exception) {
            plugin.logger.warning("Failed to generate unique code: ${ex.message}")
            onComplete(EmailSendResult.Failure)
            return
        }
        val expiresAt = System.currentTimeMillis() + EXPIRY_MS
        database.upsertPending(player.uniqueId, email, code, expiresAt)
        scheduleExpiry(player.uniqueId, code)

        if (codeSender == null) {
            database.deletePending(player.uniqueId)
            onComplete(EmailSendResult.MissingSender)
            return
        }

        val seconds = (EXPIRY_MS / 1000L).toInt()
        plugin.server.scheduler.runTaskAsynchronously(plugin, Runnable {
            val outcome = try {
                codeSender.send(email, code, seconds)
                EmailSendResult.Success(email)
            } catch (ex: Exception) {
                database.deletePending(player.uniqueId)
                plugin.logger.warning("Failed to send email to $email: ${ex.message}")
                EmailSendResult.Failure
            }

            plugin.server.scheduler.runTask(plugin, Runnable {
                onComplete(outcome)
            })
        })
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
            EXPIRY_TICKS
        )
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

    companion object {
        private const val EXPIRY_MS = 3 * 60 * 1000L
        private const val EXPIRY_TICKS = 3 * 60 * 20L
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
    object Failure : EmailSendResult()
    object MissingSender : EmailSendResult()
    object NotLinked : EmailSendResult()
}
