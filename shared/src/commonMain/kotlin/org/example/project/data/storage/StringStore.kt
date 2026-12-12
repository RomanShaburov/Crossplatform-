package org.example.project.data.storage

import androidx.compose.runtime.Composable

internal interface StringStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun remove(key: String)
}

@Composable
internal expect fun rememberStringStore(): StringStore
