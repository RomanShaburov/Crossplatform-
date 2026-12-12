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
import org.example.project.ui.model.EntityDetailUi
import org.example.project.ui.model.Favorites
import org.example.project.ui.model.ClaimValueUi
import org.example.project.ui.model.toDetailUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class CachedWikidataRepositoryTest {
    private val earth = WikidataEntity(
        "Q2", "Earth", "Planet", emptyList(), mapOf("P31" to listOf(ClaimValue.Item("Q5"))), null,
    )
    private val values = mutableMapOf<String, String>()
    private val store = object : StringStore {
        override fun read(key: String) = values[key]
        override fun write(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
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

    @Test
    fun cardsCanBeOpenedOfflineAfterOnlyLoadingTheirListPages() = runTest {
        val catalogueEntity = earth.copy(
            aliases = listOf("Terra"),
            claims = earth.claims + ("P18" to listOf(ClaimValue.Text("Earth.jpg"))),
        )
        val searchEntity = earth.copy(id = "Q111", label = "Mars", aliases = listOf("Red Planet"))
        CachedWikidataRepository(source(entity = catalogueEntity), store).getEntities()
        CachedWikidataRepository(source(entity = searchEntity), store).getEntities("Mars", 20)
        val offline = CachedWikidataRepository(source(LoadException(LoadFailure.NETWORK)), store)

        assertEquals(catalogueEntity, offline.getEntityById(catalogueEntity.id))
        assertEquals(searchEntity, offline.getEntityById(searchEntity.id))
        assertFailsWith<LoadException> { offline.getEntityById("Q937") }
    }

    @Test
    fun claimNamesAreAvailableWhenOpeningACardForTheFirstTimeOffline() = runTest {
        val workId = "Q25169"
        val occupationId = "Q214917"
        val author = earth.copy(id = "Q42", claims = mapOf(
            "P800" to listOf(ClaimValue.Item(workId)),
            "P106" to listOf(ClaimValue.Item(occupationId)),
        ))
        val title = "The Hitchhiker's Guide to the Galaxy"
        val names = mapOf(workId to title, occupationId to "playwright", "P800" to "notable work", "P106" to "occupation")
        val network = object : WikidataRepository by source(entity = author) {
            override suspend fun getLabels(ids: List<String>): Map<String, String> {
                assertEquals(names.keys, ids.toSet())
                return names
            }
        }
        CachedWikidataRepository(network, store).getEntities()
        val offline = CachedWikidataRepository(source(LoadException(LoadFailure.NETWORK)), store)
        val detail = offline.getEntityById(author.id)!!.toDetailUi(offline.getLabels(names.keys.toList()))

        val claims = detail.claims.associateBy { it.propertyId }
        assertEquals("notable work", claims.getValue("P800").propertyLabel)
        assertEquals(ClaimValueUi.Link(workId, title), claims.getValue("P800").values.single())
        assertEquals("occupation", claims.getValue("P106").propertyLabel)
        assertEquals(ClaimValueUi.Link(occupationId, "playwright"), claims.getValue("P106").values.single())
    }

    @Test
    fun favoriteCardAndSnapshotSurviveRestartAndCanBeRemoved() {
        val detail = EntityDetailUi("Q2", "Earth", "Planet", emptyList(), emptyList(), null)
        Favorites(store).toggle(detail)

        val reopened = Favorites(store)
        assertEquals("Q2", reopened.cards.single().id)
        assertEquals(detail, reopened.detail("Q2"))
        reopened.toggle(detail)

        assertEquals(emptyList(), Favorites(store).cards)
        assertNull(Favorites(store).detail("Q2"))
    }

    private fun source(failure: Exception? = null, entity: WikidataEntity = earth) = object : WikidataRepository {
        override suspend fun getEntities(query: String, offset: Int) =
            failure?.let { throw it } ?: EntityPage(listOf(entity), (offset + 20).takeIf { query.isNotEmpty() })
        override suspend fun getEntityById(id: String) = failure?.let { throw it } ?: entity.takeIf { it.id == id }
        override suspend fun getLabels(ids: List<String>) = failure?.let { throw it } ?: ids.associateWith { "type" }
    }
}
