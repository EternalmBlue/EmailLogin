package `fun`.eternalblue.i18n

import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

class Messages private constructor(private val config: YamlConfiguration) {
    fun get(key: String): String {
        return config.getString(key) ?: key
    }

    fun format(key: String, vararg replacements: Pair<String, Any?>): String {
        var message = get(key)
        for ((name, value) in replacements) {
            message = message.replace("{${name}}", value?.toString().orEmpty())
        }
        return message
    }

    companion object {
        private const val DEFAULT_LANGUAGE = "zh_CN"

        fun load(plugin: JavaPlugin, requestedLanguage: String?): Messages {
            val preferred = requestedLanguage?.trim().orEmpty().ifEmpty { DEFAULT_LANGUAGE }
            val preferredConfig = loadConfig(plugin, preferred)
            if (preferredConfig != null) {
                return Messages(preferredConfig)
            }

            plugin.logger.warning("Language file lang/$preferred.yml not found. Falling back to $DEFAULT_LANGUAGE.")
            val defaultConfig = loadConfig(plugin, DEFAULT_LANGUAGE)
            if (defaultConfig != null) {
                return Messages(defaultConfig)
            }

            plugin.logger.warning("Default language file lang/$DEFAULT_LANGUAGE.yml is missing.")
            return Messages(YamlConfiguration())
        }

        private fun loadConfig(plugin: JavaPlugin, language: String): YamlConfiguration? {
            val path = "lang/$language.yml"
            if (!plugin.dataFolder.exists()) {
                plugin.dataFolder.mkdirs()
            }

            val file = File(plugin.dataFolder, path)
            if (!file.exists()) {
                if (resourceExists(plugin, path)) {
                    plugin.saveResource(path, false)
                } else {
                    return null
                }
            }

            if (file.exists()) {
                return YamlConfiguration.loadConfiguration(file)
            }

            val stream = plugin.getResource(path) ?: return null
            stream.use { input ->
                return YamlConfiguration.loadConfiguration(InputStreamReader(input, StandardCharsets.UTF_8))
            }
        }

        private fun resourceExists(plugin: JavaPlugin, path: String): Boolean {
            plugin.getResource(path)?.use { return true }
            return false
        }
    }
}
