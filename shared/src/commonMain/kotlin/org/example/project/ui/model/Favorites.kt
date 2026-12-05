package org.example.project.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.example.project.data.storage.StringStore
import org.example.project.data.storage.readJson
import org.example.project.data.storage.storedJson

private const val INDEX_KEY = "favorites"

internal class Favorites(private val store: StringStore) {
    var cards by mutableStateOf(store.readJson<List<EntityCardUi>>(INDEX_KEY).orEmpty().distinctBy { it.id })
        private set

    fun detail(id: String): EntityDetailUi? =
        store.readJson<EntityDetailUi>(detailKey(id))?.takeIf { it.id == id }

    fun toggle(entity: EntityDetailUi) {
        val saved = cards.any { it.id == entity.id }
        val key = detailKey(entity.id)
        if (saved) {
            cards = cards.filterNot { it.id == entity.id }
        } else {
            store.write(key, storedJson.encodeToString(entity))
            cards = cards + EntityCardUi(entity.id, entity.label, entity.description, typeLabel = null)
        }
        store.write(INDEX_KEY, storedJson.encodeToString(cards))
        if (saved) store.remove(key)
    }

    private fun detailKey(id: String): String = "favorite-$id"
}
