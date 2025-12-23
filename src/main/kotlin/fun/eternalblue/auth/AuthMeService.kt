package `fun`.eternalblue.auth

import fr.xephi.authme.api.v3.AuthMeApi
import org.bukkit.entity.Player

interface AuthMeService {
    fun isReady(): Boolean
    fun isAuthenticated(player: Player): Boolean
    fun isRegistered(player: Player): Boolean
    fun forceLogin(player: Player): Boolean
}

class AuthMeApiService : AuthMeService {
    private fun api(): AuthMeApi? = AuthMeApi.getInstance()

    override fun isReady(): Boolean = api() != null

    override fun isAuthenticated(player: Player): Boolean {
        return api()?.isAuthenticated(player) ?: false
    }

    override fun isRegistered(player: Player): Boolean {
        return api()?.isRegistered(player.name) ?: false
    }

    override fun forceLogin(player: Player): Boolean {
        val instance = api() ?: return false
        instance.forceLogin(player)
        return true
    }
}

class NoopAuthMeService : AuthMeService {
    override fun isReady(): Boolean = false

    override fun isAuthenticated(player: Player): Boolean = false

    override fun isRegistered(player: Player): Boolean = false

    override fun forceLogin(player: Player): Boolean = false
}
