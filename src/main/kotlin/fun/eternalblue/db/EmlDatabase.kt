package `fun`.eternalblue.db

import `fun`.eternalblue.model.PendingLink
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.Locale
import java.util.UUID

class EmlDatabase(private val plugin: JavaPlugin) {
    private val lock = Any()
    private var connection: Connection? = null
    private var dbType: DatabaseType = DatabaseType.SQLITE

    fun initialize(): Boolean {
        return try {
            if (!plugin.dataFolder.exists() && !plugin.dataFolder.mkdirs()) {
                plugin.logger.severe("Failed to create data folder.")
                return false
            }

            dbType = resolveDatabaseType()
            connection = when (dbType) {
                DatabaseType.SQLITE -> connectSqlite()
                DatabaseType.MYSQL -> connectMysql()
            }
            createTables()
            true
        } catch (ex: Exception) {
            plugin.logger.severe("Database init failed: ${ex.message}")
            false
        }
    }

    fun close() {
        synchronized(lock) {
            connection?.close()
            connection = null
        }
    }

    fun upsertPending(uuid: UUID, email: String, code: String, expiresAt: Long) {
        val sql = when (dbType) {
            DatabaseType.SQLITE -> """
                INSERT INTO pending_links (uuid, email, code, expires_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    email = excluded.email,
                    code = excluded.code,
                    expires_at = excluded.expires_at
            """.trimIndent()
            DatabaseType.MYSQL -> """
                INSERT INTO pending_links (uuid, email, code, expires_at)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    email = VALUES(email),
                    code = VALUES(code),
                    expires_at = VALUES(expires_at)
            """.trimIndent()
        }

        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.setString(2, email)
                stmt.setString(3, code)
                stmt.setLong(4, expiresAt)
                stmt.executeUpdate()
            }
        }
    }

    fun getPending(uuid: UUID): PendingLink? {
        val sql = "SELECT email, code, expires_at FROM pending_links WHERE uuid = ?"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return null
                    }
                    return PendingLink(
                        email = rs.getString("email"),
                        code = rs.getString("code"),
                        expiresAt = rs.getLong("expires_at")
                    )
                }
            }
        }
    }

    fun deletePending(uuid: UUID) {
        val sql = "DELETE FROM pending_links WHERE uuid = ?"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeUpdate()
            }
        }
    }

    fun deletePendingIfMatch(uuid: UUID, code: String) {
        val sql = "DELETE FROM pending_links WHERE uuid = ? AND code = ?"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.setString(2, code)
                stmt.executeUpdate()
            }
        }
    }

    fun deleteExpired(now: Long) {
        val sql = "DELETE FROM pending_links WHERE expires_at < ?"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setLong(1, now)
                stmt.executeUpdate()
            }
        }
    }

    fun hasPendingCode(code: String): Boolean {
        val sql = "SELECT 1 FROM pending_links WHERE code = ? LIMIT 1"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, code)
                stmt.executeQuery().use { rs ->
                    return rs.next()
                }
            }
        }
    }

    fun upsertLinked(uuid: UUID, name: String, email: String, linkedAt: Long) {
        val sql = when (dbType) {
            DatabaseType.SQLITE -> """
                INSERT INTO linked_accounts (uuid, name, email, linked_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(uuid) DO UPDATE SET
                    name = excluded.name,
                    email = excluded.email,
                    linked_at = excluded.linked_at
            """.trimIndent()
            DatabaseType.MYSQL -> """
                INSERT INTO linked_accounts (uuid, name, email, linked_at)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    name = VALUES(name),
                    email = VALUES(email),
                    linked_at = VALUES(linked_at)
            """.trimIndent()
        }

        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.setString(2, name)
                stmt.setString(3, email)
                stmt.setLong(4, linkedAt)
                stmt.executeUpdate()
            }
        }
    }

    fun isLinked(uuid: UUID): Boolean {
        val sql = "SELECT 1 FROM linked_accounts WHERE uuid = ? LIMIT 1"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeQuery().use { rs ->
                    return rs.next()
                }
            }
        }
    }

    fun getLinkedEmail(uuid: UUID): String? {
        val sql = "SELECT email FROM linked_accounts WHERE uuid = ?"
        synchronized(lock) {
            val conn = requireConnection()
            conn.prepareStatement(sql).use { stmt ->
                stmt.setString(1, uuid.toString())
                stmt.executeQuery().use { rs ->
                    if (!rs.next()) {
                        return null
                    }
                    return rs.getString("email")
                }
            }
        }
    }

    private fun createTables() {
        val pendingSql = when (dbType) {
            DatabaseType.SQLITE -> """
                CREATE TABLE IF NOT EXISTS pending_links (
                    uuid TEXT PRIMARY KEY,
                    email TEXT NOT NULL,
                    code TEXT NOT NULL,
                    expires_at INTEGER NOT NULL
                )
            """.trimIndent()
            DatabaseType.MYSQL -> """
                CREATE TABLE IF NOT EXISTS pending_links (
                    uuid VARCHAR(36) PRIMARY KEY,
                    email VARCHAR(254) NOT NULL,
                    code VARCHAR(6) NOT NULL,
                    expires_at BIGINT NOT NULL
                )
            """.trimIndent()
        }

        val linkedSql = when (dbType) {
            DatabaseType.SQLITE -> """
                CREATE TABLE IF NOT EXISTS linked_accounts (
                    uuid TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    email TEXT NOT NULL,
                    linked_at INTEGER NOT NULL
                )
            """.trimIndent()
            DatabaseType.MYSQL -> """
                CREATE TABLE IF NOT EXISTS linked_accounts (
                    uuid VARCHAR(36) PRIMARY KEY,
                    name VARCHAR(16) NOT NULL,
                    email VARCHAR(254) NOT NULL,
                    linked_at BIGINT NOT NULL
                )
            """.trimIndent()
        }

        synchronized(lock) {
            val conn = requireConnection()
            conn.createStatement().use { stmt ->
                stmt.execute(pendingSql)
                stmt.execute(linkedSql)
            }
        }
    }

    private fun resolveDatabaseType(): DatabaseType {
        val raw = plugin.config.getString("database.type")?.trim()?.lowercase(Locale.US).orEmpty()
        return when (raw) {
            "mysql" -> DatabaseType.MYSQL
            "", "sqlite" -> DatabaseType.SQLITE
            else -> {
                plugin.logger.warning("Unknown database.type '$raw', falling back to sqlite.")
                DatabaseType.SQLITE
            }
        }
    }

    private fun connectSqlite(): Connection {
        Class.forName("org.sqlite.JDBC")
        val fileName = plugin.config.getString("database.sqlite.file")?.trim().orEmpty()
            .ifEmpty { "emaillogin.db" }
        val dbFile = File(plugin.dataFolder, fileName)
        return DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
    }

    private fun connectMysql(): Connection {
        Class.forName("com.mysql.cj.jdbc.Driver")
        val cfg = plugin.config
        val host = cfg.getString("database.mysql.host")?.trim().orEmpty()
        val port = cfg.getInt("database.mysql.port", 3306)
        val database = cfg.getString("database.mysql.database")?.trim().orEmpty()
        val username = cfg.getString("database.mysql.username")?.trim().orEmpty()
        val password = cfg.getString("database.mysql.password")?.trim().orEmpty()
        if (host.isBlank() || database.isBlank() || username.isBlank()) {
            error("MySQL config missing: host/database/username must be set.")
        }

        val useSsl = cfg.getBoolean("database.mysql.useSSL", false)
        val timezone = cfg.getString("database.mysql.serverTimezone")?.trim().orEmpty()
        val extraOptions = cfg.getString("database.mysql.options")?.trim().orEmpty()
        val url = buildMysqlUrl(host, port, database, useSsl, timezone, extraOptions)
        return DriverManager.getConnection(url, username, password)
    }

    private fun buildMysqlUrl(
        host: String,
        port: Int,
        database: String,
        useSsl: Boolean,
        serverTimezone: String,
        extraOptions: String
    ): String {
        val options = mutableListOf(
            "useSSL=${if (useSsl) "true" else "false"}",
            "allowPublicKeyRetrieval=true",
            "useUnicode=true",
            "characterEncoding=utf8"
        )
        if (serverTimezone.isNotBlank()) {
            options.add("serverTimezone=$serverTimezone")
        }
        val cleanedExtra = extraOptions.trim().trimStart('?', '&')
        if (cleanedExtra.isNotBlank()) {
            options.add(cleanedExtra)
        }
        return "jdbc:mysql://$host:$port/$database?${options.joinToString("&")}"
    }

    private fun requireConnection(): Connection {
        return connection ?: error("Database not initialized.")
    }
}

private enum class DatabaseType {
    SQLITE,
    MYSQL
}
