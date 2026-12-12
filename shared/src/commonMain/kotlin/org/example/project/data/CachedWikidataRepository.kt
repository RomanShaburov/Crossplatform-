package org.example.project.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.example.project.data.storage.StringStore
import org.example.project.data.storage.readJson
import org.example.project.data.storage.storedJson
import org.example.project.domain.model.ClaimValue
import org.example.project.domain.model.WikidataEntity
import org.example.project.domain.repository.EntityPage
import org.example.project.domain.repository.LoadException
import org.example.project.domain.repository.LoadFailure
import org.example.project.domain.repository.WikidataRepository

private const val LABELS_KEY = "cache-labels"
private const val MAX_LABELS = 512
private const val MAX_RECORD_CHARS = 55_000
private const val MAX_LABELS_PER_PAGE = 250
private val prominentProperties = setOf("P31", "P21", "P106", "P800", "P19", "P20")

internal class CachedWikidataRepository(
    private val network: WikidataRepository,
    private val store: StringStore,
) : WikidataRepository {
    private val labelsLock = Mutex()
    private val pageDetails = PageDetailCache(store)

    override suspend fun getEntities(query: String, offset: Int): EntityPage {
        val trimmed = query.trim()
        val key = "$offset:$trimmed"
        val slot = if (trimmed.isEmpty()) "cache-catalogue" else slotFor("cache-page", key, 8)
        return try {
            val page = network.getEntities(trimmed, offset)
            withContext(Dispatchers.Default) {
                val compact = page.copy(items = page.items.map { entity ->
                    entity.copy(claims = entity.claims.filterKeys { it == "P31" }, aliases = emptyList())
                })
                save(slot, CacheEntry(key, compact))
                pageDetails.save(trimmed, offset, page.items)
            }
            cachePageLabels(page.items)
            page
        } catch (failure: LoadException) {
            if (failure.failure != LoadFailure.NETWORK) throw failure
            readCached<EntityPage>(slot, key) ?: throw failure
        }
    }

    override suspend fun getEntityById(id: String): WikidataEntity? {
        val slot = slotFor("cache-entity", id, 16)
        return try {
            network.getEntityById(id)?.also { entity ->
                withContext(Dispatchers.Default) { save(slot, CacheEntry(id, entity)) }
            }
        } catch (failure: LoadException) {
            if (failure.failure != LoadFailure.NETWORK) throw failure
            readCached<WikidataEntity>(slot, id)
                ?: withContext(Dispatchers.Default) { pageDetails.find(id) }
                ?: throw failure
        }
    }

    override suspend fun getLabels(ids: List<String>): Map<String, String> {
        if (ids.isEmpty()) return emptyMap()
        val requested = ids.toSet()
        val cached = withContext(Dispatchers.Default) {
            store.readJson<Map<String, String>>(LABELS_KEY).orEmpty().filter { (id, label) ->
                id in requested && label.isNotBlank() && label != id
            }
        }
        val missing = requested - cached.keys
        if (missing.isEmpty()) return cached
        val labels = try {
            network.getLabels(missing.toList()).filter { (id, label) -> label.isNotBlank() && label != id }
        } catch (_: LoadException) {
            return cached
        }
        if (labels.isEmpty()) return cached
        withContext(Dispatchers.Default) {
            labelsLock.withLock {
                val recent = store.readJson<Map<String, String>>(LABELS_KEY).orEmpty() - labels.keys
                val combined = (recent + labels).entries.toList().takeLast(MAX_LABELS)
                    .associate { it.key to it.value }
                save(LABELS_KEY, combined)
            }
        }
        return cached + labels
    }

    private suspend fun cachePageLabels(entities: List<WikidataEntity>) {
        val ids = withContext(Dispatchers.Default) {
            val cached = store.readJson<Map<String, String>>(LABELS_KEY).orEmpty()
            val labels = linkedSetOf<String>()
            fun addReferences(entity: WikidataEntity, prominentOnly: Boolean) {
                for ((property, values) in entity.claims) {
                    if (prominentOnly && property !in prominentProperties) continue
                    labels.add(property)
                    values.filterIsInstance<ClaimValue.Item>().forEach { labels.add(it.id) }
                }
            }
            entities.forEach { addReferences(it, prominentOnly = true) }
            entities.forEach { addReferences(it, prominentOnly = false) }
            labels.asSequence()
                .filter { cached[it].isNullOrBlank() || cached[it] == it }
                .take(MAX_LABELS_PER_PAGE)
                .toList()
        }
        for (wave in ids.chunked(50).chunked(3)) {
            coroutineScope { wave.map { batch -> async { getLabels(batch) } }.awaitAll() }
        }
    }

    private suspend inline fun <reified T> readCached(slot: String, key: String): T? =
        withContext(Dispatchers.Default) {
            store.readJson<CacheEntry<T>>(slot)?.takeIf { it.key == key }?.value
        }

    private inline fun <reified T> save(slot: String, value: T) {
        val encoded = storedJson.encodeToString(value)
        if (encoded.length <= MAX_RECORD_CHARS) store.write(slot, encoded)
    }

    private fun slotFor(prefix: String, key: String, count: Int): String =
        "$prefix-${key.hashCode().toUInt() % count.toUInt()}"

    @Serializable
    private data class CacheEntry<T>(val key: String, val value: T)
}
