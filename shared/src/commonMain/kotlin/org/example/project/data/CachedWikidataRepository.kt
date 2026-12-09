package org.example.project.data

import kotlinx.coroutines.Dispatchers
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
private const val NOTABLE_WORKS = "P800"
private const val MAX_WORK_LABELS_PER_PAGE = 100

/** Network-first cache. Fixed slots bound its size, including in browser localStorage. */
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
                    // The list renders only the instance-of claim. Details have their own cache.
                    entity.copy(claims = entity.claims.filterKeys { it == "P31" }, aliases = emptyList())
                })
                save(slot, CacheEntry(key, compact))
                pageDetails.save(trimmed, offset, page.items)
            }
            cacheNotableWorkLabels(page.items)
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
        val labels = try {
            network.getLabels(ids)
        } catch (failure: LoadException) {
            if (failure.failure != LoadFailure.NETWORK) throw failure
            return withContext(Dispatchers.Default) {
                val requested = ids.toSet()
                store.readJson<Map<String, String>>(LABELS_KEY).orEmpty().filterKeys { it in requested }
            }
        }
        withContext(Dispatchers.Default) {
            labelsLock.withLock {
                val recent = store.readJson<Map<String, String>>(LABELS_KEY).orEmpty() - labels.keys
                val combined = (recent + labels).entries.toList().takeLast(MAX_LABELS)
                    .associate { it.key to it.value }
                save(LABELS_KEY, combined)
            }
        }
        return labels
    }

    private suspend fun cacheNotableWorkLabels(entities: List<WikidataEntity>) {
        val missing = withContext(Dispatchers.Default) {
            val cached = store.readJson<Map<String, String>>(LABELS_KEY).orEmpty()
            entities.asSequence()
                .flatMap { it.claims[NOTABLE_WORKS].orEmpty().asSequence() }
                .filterIsInstance<ClaimValue.Item>()
                .map { it.id }
                .filter { cached[it] == null || cached[it] == it }
                .distinct()
                .take(MAX_WORK_LABELS_PER_PAGE)
                .toList()
        }
        try {
            getLabels(missing)
        } catch (_: LoadException) {
            // Optional display titles should never prevent the catalogue from loading.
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
