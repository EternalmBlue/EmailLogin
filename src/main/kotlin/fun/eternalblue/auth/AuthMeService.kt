package `fun`.eternalblue.auth

import fr.xephi.authme.api.v3.AuthMeApi
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

class AuthMeService(private val plugin: JavaPlugin) {
    private var authMeApi: AuthMeApi? = null

    fun initialize(): Boolean {
        val authMePlugin = plugin.server.pluginManager.getPlugin("AuthMe")
        if (authMePlugin == null || !authMePlugin.isEnabled) {
            plugin.logger.severe("AuthMe not found or not enabled. Disabling.")
            return false
        }

        authMeApi = AuthMeApi.getInstance()
        return true
    }

    fun isReady(): Boolean = authMeApi != null

    fun isAuthenticated(player: Player): Boolean = authMeApi?.isAuthenticated(player) ?: false

    fun forceLogin(player: Player): Boolean {
        val api = authMeApi ?: return false
        api.forceLogin(player)
        return true
    }
}
