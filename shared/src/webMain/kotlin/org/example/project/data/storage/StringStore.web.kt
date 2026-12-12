package org.example.project.data.storage

import androidx.compose.runtime.Composable

private external object window {
    fun readWikidataValue(key: String): String?
    fun writeWikidataValue(key: String, value: String)
    fun removeWikidataValue(key: String)
}

@Composable
internal actual fun rememberStringStore(): StringStore = BrowserStringStore

private object BrowserStringStore : StringStore {
    override fun read(key: String): String? = window.readWikidataValue(key)
    override fun write(key: String, value: String) = window.writeWikidataValue(key, value)
    override fun remove(key: String) = window.removeWikidataValue(key)
}
