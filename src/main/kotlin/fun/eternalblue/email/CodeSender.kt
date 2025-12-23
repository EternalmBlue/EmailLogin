package `fun`.eternalblue.email

interface CodeSender {
    @Throws(Exception::class)
    fun send(target: String, code: String, seconds: Int)
}
