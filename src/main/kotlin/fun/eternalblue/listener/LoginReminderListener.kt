package `fun`.eternalblue.listener

import `fun`.eternalblue.auth.AuthMeService
import `fun`.eternalblue.event.PlayerEmailLoginEvent
import `fun`.eternalblue.i18n.Messages
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class LoginReminderListener(
    private val plugin: JavaPlugin,
    private val authMeService: AuthMeService,
    private val messages: Messages,
    private val enabled: Boolean,
    intervalSeconds: Long
) : Listener {
    private val tasks: MutableMap<UUID, BukkitTask> = ConcurrentHashMap()
    private val intervalTicks = intervalSeconds.coerceAtLeast(1) * 20L

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        if (!enabled) {
            return
        }
        startReminder(event.player)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        cancelReminder(event.player.uniqueId)
    }

    @EventHandler
    fun onEmailLogin(event: PlayerEmailLoginEvent) {
        cancelReminder(event.player.uniqueId)
    }

    private fun startReminder(player: Player) {
        cancelReminder(player.uniqueId)
        if (isLoggedIn(player)) {
            return
        }

        val task = plugin.server.scheduler.runTaskTimer(plugin, Runnable {
            if (!player.isOnline) {
                cancelReminder(player.uniqueId)
                return@Runnable
            }
            if (isLoggedIn(player)) {
                cancelReminder(player.uniqueId)
                return@Runnable
            }
            player.sendMessage(messages.get("reminder.login"))
        }, 0L, intervalTicks)

        tasks[player.uniqueId] = task
    }

    private fun isLoggedIn(player: Player): Boolean {
        return authMeService.isReady() && authMeService.isAuthenticated(player)
    }

    private fun cancelReminder(uuid: UUID) {
        tasks.remove(uuid)?.cancel()
    }
}
