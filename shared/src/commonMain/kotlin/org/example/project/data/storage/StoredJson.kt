package org.example.project.data.storage

import kotlinx.serialization.json.Json

internal val storedJson = Json { ignoreUnknownKeys = true }

internal inline fun <reified T> StringStore.readJson(key: String): T? {
    val value = read(key) ?: return null
    return try {
        storedJson.decodeFromString<T>(value)
    } catch (_: IllegalArgumentException) {
        null
    }
}
