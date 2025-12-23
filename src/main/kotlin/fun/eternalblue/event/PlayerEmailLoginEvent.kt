package `fun`.eternalblue.event

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * 玩家成功使用邮箱验证码登录后触发的事件。
 *
 * 触发时机：/eml login 验证码校验通过，且已执行 AuthMe 强制登录之后。
 * 使用场景：记录登录日志、发送通知、统计邮箱登录次数等。
 */
class PlayerEmailLoginEvent(
    /** 触发事件的玩家对象 */
    val player: Player,
    /** 玩家已绑定的邮箱地址 */
    val email: String
) : Event() {
    override fun getHandlers(): HandlerList {
        return handlerList
    }

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}
