package `fun`.eternalblue.event

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * 玩家成功使用 /eml link 绑定邮箱后触发的事件。
 *
 * 触发时机：验证码校验通过、绑定写入数据库完成之后。
 * 使用场景：记录绑定日志、发放奖励、同步外部系统账号等。
 */
class PlayerEmailBindEvent(
    /** 触发事件的玩家对象 */
    val player: Player,
    /** 成功绑定的邮箱地址 */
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
