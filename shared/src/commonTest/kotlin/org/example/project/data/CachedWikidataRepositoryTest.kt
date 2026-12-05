package org.example.project.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.example.project.data.storage.StringStore
import org.example.project.domain.model.ClaimValue
import org.example.project.domain.model.WikidataEntity
import org.example.project.domain.repository.EntityPage
import org.example.project.domain.repository.LoadException
import org.example.project.domain.repository.LoadFailure
import org.example.project.domain.repository.WikidataRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CachedWikidataRepositoryTest {
    private val earth = WikidataEntity(
        "Q2", "Earth", "Planet", emptyList(), mapOf("P31" to listOf(ClaimValue.Item("Q5"))), null,
    )
    private val values = mutableMapOf<String, String>()
    private val store = object : StringStore {
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) { values[key] = value }
    }

    @Test
    fun reopenedRepositoryLoadsCachedCatalogueSearchPageDetailAndLabels() = runTest {
        val online = CachedWikidataRepository(source(), store)
        online.getEntities()
        online.getEntities("Earth", 20)
        online.getEntityById(earth.id)
        online.getLabels(listOf("Q5"))

        val offline = CachedWikidataRepository(source(LoadException(LoadFailure.NETWORK)), store)
        assertEquals(earth, offline.getEntities().items.single())
        assertEquals(EntityPage(listOf(earth), 40), offline.getEntities("Earth", 20))
        assertEquals(earth, offline.getEntityById(earth.id))
        assertEquals(mapOf("Q5" to "type"), offline.getLabels(listOf("Q5", "Q6")))
        assertFailsWith<LoadException> { offline.getEntities("unseen", 0) }
    }

    @Test
    fun damagedCacheIsAMissAndCancellationNeverFallsBack() = runTest {
        values["cache-catalogue"] = "{broken"
        val offline = CachedWikidataRepository(source(LoadException(LoadFailure.NETWORK)), store)
        assertEquals(LoadFailure.NETWORK, assertFailsWith<LoadException> { offline.getEntities() }.failure)

        CachedWikidataRepository(source(), store).getEntities()
        val cancelled = CachedWikidataRepository(source(CancellationException()), store)
        assertFailsWith<CancellationException> { cancelled.getEntities() }
    }

    private fun source(failure: Exception? = null) = object : WikidataRepository {
        override suspend fun getEntities(query: String, offset: Int) =
            failure?.let { throw it } ?: EntityPage(listOf(earth), (offset + 20).takeIf { query.isNotEmpty() })
        override suspend fun getEntityById(id: String) = failure?.let { throw it } ?: earth.takeIf { it.id == id }
        override suspend fun getLabels(ids: List<String>) = failure?.let { throw it } ?: ids.associateWith { "type" }
    }
}
