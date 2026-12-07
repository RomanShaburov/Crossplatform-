package org.example.project.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.example.project.data.storage.StringStore
import org.example.project.data.storage.readJson
import org.example.project.data.storage.storedJson
import org.example.project.domain.model.WikidataEntity

/** Reuses complete entities returned with a list while bounding storage on every platform. */
internal class PageDetailCache(private val store: StringStore) {
    private val lock = Mutex()
    private val catalogue = "cache-catalogue-details"
    private val searches = List(2) { "cache-search-details-$it" }

    suspend fun save(query: String, offset: Int, entities: List<WikidataEntity>) {
        val searchSlot = ((query.hashCode().toUInt() + (offset / PAGE_SIZE).toUInt()) % searches.size.toUInt()).toInt()
        val group = if (query.isBlank()) catalogue else searches[searchSlot]
        val budget = if (group == catalogue) 420_000 else 240_000
        val entries = mutableListOf<Pair<String, String>>()
        var remaining = budget
        for (entity in entities.take(PAGE_SIZE)) {
            val encoded = storedJson.encodeToString(entity)
            if (encoded.length > remaining) continue
            entries += entity.id to encoded
            remaining -= encoded.length
        }
        lock.withLock {
            val previousSize = store.readJson<List<String>>(group)?.size?.coerceAtMost(PAGE_SIZE) ?: PAGE_SIZE
            for (index in entries.size until previousSize) store.remove("$group-$index")
            entries.forEachIndexed { index, (_, encoded) -> store.write("$group-$index", encoded) }
            store.write(group, storedJson.encodeToString(entries.map { it.first }))
        }
    }

    suspend fun find(id: String): WikidataEntity? = lock.withLock {
        for (group in searches + catalogue) {
            val index = store.readJson<List<String>>(group)?.indexOf(id) ?: continue
            if (index !in 0 until PAGE_SIZE) continue
            val entity = store.readJson<WikidataEntity>("$group-$index")
            if (entity?.id == id) return@withLock entity
        }
        null
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
