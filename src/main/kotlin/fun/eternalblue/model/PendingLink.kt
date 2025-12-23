package `fun`.eternalblue.model

data class PendingLink(
    val email: String,
    val code: String,
    val expiresAt: Long
)
