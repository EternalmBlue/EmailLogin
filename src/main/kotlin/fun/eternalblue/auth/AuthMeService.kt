package `fun`.eternalblue.auth

import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.lang.reflect.Method

class AuthMeService(private val plugin: JavaPlugin) {
    private var authMeApi: Any? = null
    private var isAuthenticatedMethod: Method? = null
    private var forceLoginMethod: Method? = null

    fun initialize(required: Boolean): Boolean {
        val authMePlugin = plugin.server.pluginManager.getPlugin("AuthMe")
        if (authMePlugin == null || !authMePlugin.isEnabled) {
            if (required) {
                plugin.logger.severe("AuthMe not found or not enabled. Disabling.")
            } else {
                plugin.logger.warning("AuthMe not found or not enabled. Running without AuthMe integration.")
            }
            return false
        }

        return try {
            val apiClass = Class.forName("fr.xephi.authme.api.v3.AuthMeApi")
            val getInstance = apiClass.getMethod("getInstance")
            authMeApi = getInstance.invoke(null)
            isAuthenticatedMethod = apiClass.getMethod("isAuthenticated", Player::class.java)
            forceLoginMethod = apiClass.getMethod("forceLogin", Player::class.java)
            true
        } catch (ex: Exception) {
            val message = "AuthMe API load failed: ${ex.message}"
            if (required) {
                plugin.logger.severe(message)
            } else {
                plugin.logger.warning(message)
            }
            authMeApi = null
            false
        }
    }

    fun isReady(): Boolean = authMeApi != null

    fun isAuthenticated(player: Player): Boolean {
        val api = authMeApi ?: return false
        return try {
            (isAuthenticatedMethod?.invoke(api, player) as? Boolean) ?: false
        } catch (ex: Exception) {
            plugin.logger.warning("AuthMe isAuthenticated call failed: ${ex.message}")
            false
        }
    }

    fun forceLogin(player: Player): Boolean {
        val api = authMeApi ?: return false
        return try {
            forceLoginMethod?.invoke(api, player)
            true
        } catch (ex: Exception) {
            plugin.logger.warning("AuthMe forceLogin call failed: ${ex.message}")
            false
        }
    }
}
