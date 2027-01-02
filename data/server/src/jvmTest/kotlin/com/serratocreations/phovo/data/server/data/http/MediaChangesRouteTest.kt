package com.serratocreations.phovo.data.server.data.http

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.serratocreations.phovo.core.database.ServerDatabase
import com.serratocreations.phovo.core.database.ServerDatabase_Impl
import com.serratocreations.phovo.core.model.MediaType
import com.serratocreations.phovo.core.model.network.ApiEndpoints.MEDIA_CHANGES_API
import com.serratocreations.phovo.core.model.network.MediaChangesPage
import com.serratocreations.phovo.core.model.network.MediaChangesParams
import com.serratocreations.phovo.core.model.network.MediaItemDto
import com.serratocreations.phovo.data.photos.mappers.toMediaItem
import com.serratocreations.phovo.data.photos.repository.ServerMediaRepositoryImpl
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Calls the route the way a client does, with the real repository and an in-memory database. */
class MediaChangesRouteTest {
    private val database = Room.inMemoryDatabaseBuilder<ServerDatabase>(
        factory = { ServerDatabase_Impl() }
    ).setDriver(BundledSQLiteDriver()).build()
    private val repository = ServerMediaRepositoryImpl(
        mediaDao = database.getPhovoItemDao(),
        catalogDao = database.getCatalogDao()
    )

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun emptyCatalog_returnsAnEmptyPage() = testRoute {
        assertEquals(MediaChangesPage(items = emptyList(), nextAfter = 0, hasMore = false), getPage())
        assertEquals(0, repository.getLatestCatalogSeq())
    }

    @Test
    fun item_keepsItsMetadata() = testRoute {
        val video = mediaItem(1).copy(mediaType = MediaType.Video, videoDurationMs = 5_000)
        repository.addOrUpdateMediaItem(video.toMediaItem())

        assertEquals(listOf(video), getPage().items)
    }

    @Test
    fun paging_returnsEveryItemOnceInSaveOrder() = testRoute {
        saveItems(1..5)

        val pages = pageToEnd(limit = 2)

        assertEquals(listOf(2, 2, 1), pages.map { it.items.size })
        assertEquals(hashes(1..5), pages.hashes())
        assertEquals(repository.getLatestCatalogSeq(), pages.last().nextAfter)
    }

    @Test
    fun paging_hasNoExtraPageWhenTheLastOneIsFull() = testRoute {
        saveItems(1..4)

        assertEquals(listOf(2, 2), pageToEnd(limit = 2).map { it.items.size })
    }

    @Test
    fun itemsSavedBetweenPages_areReturnedWithoutRepeatingOthers() = testRoute {
        saveItems(1..4)
        val firstPage = getPage(limit = 2)

        saveItems(5..6)
        val remainingPages = pageToEnd(after = firstPage.nextAfter, limit = 2)

        assertEquals(hashes(1..6), (listOf(firstPage) + remainingPages).hashes())
    }

    @Test
    fun itemSavedAgain_isReturnedToAClientThatAlreadyHadIt() = testRoute {
        saveItems(1..3)
        val position = pageToEnd().last().nextAfter

        saveItems(2..2)

        assertEquals(hashes(2..2), pageToEnd(after = position).hashes())
    }

    @Test
    fun upToDateClient_getsAnEmptyPageAndKeepsItsPosition() = testRoute {
        saveItems(1..3)
        val position = repository.getLatestCatalogSeq()

        assertEquals(
            MediaChangesPage(items = emptyList(), nextAfter = position, hasMore = false),
            getPage(after = position)
        )
    }

    @Test
    fun limit_isCappedAndDefaultsToTheCap() = testRoute {
        saveItems(1..MAX_MEDIA_CHANGES_LIMIT + 1)

        listOf(getPage(), getPage(limit = MAX_MEDIA_CHANGES_LIMIT + 1)).forEach { page ->
            assertEquals(MAX_MEDIA_CHANGES_LIMIT, page.items.size)
            assertTrue(page.hasMore)
        }
        val lastPage = getPage(after = getPage().nextAfter)
        assertEquals(1, lastPage.items.size)
        assertFalse(lastPage.hasMore)
    }

    @Test
    fun invalidParameters_areRejected() = testRoute {
        val invalid = listOf("-1", "abc", "").map { MediaChangesParams.AFTER to it } +
            listOf("0", "-1", "abc", "").map { MediaChangesParams.LIMIT to it }

        invalid.forEach { (name, value) ->
            assertEquals(HttpStatusCode.BadRequest, request(name to value).status, "$name=$value")
        }
    }

    private fun testRoute(test: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        install(ContentNegotiation) { json() }
        routing { mediaChangesRoute(repository) }
        test()
    }

    private suspend fun ApplicationTestBuilder.request(
        vararg parameters: Pair<String, Any?>
    ): HttpResponse = client.get("/${MEDIA_CHANGES_API.value}") {
        // parameter() leaves out null values
        parameters.forEach { (name, value) -> parameter(name, value) }
    }

    private suspend fun ApplicationTestBuilder.getPage(
        after: Long? = null,
        limit: Int? = null
    ): MediaChangesPage {
        val response = request(MediaChangesParams.AFTER to after, MediaChangesParams.LIMIT to limit)
        assertEquals(HttpStatusCode.OK, response.status)
        return Json.decodeFromString(response.bodyAsText())
    }

    /** Requests pages until there are no more, the way a client catches up. */
    private suspend fun ApplicationTestBuilder.pageToEnd(
        after: Long? = null,
        limit: Int? = null
    ): List<MediaChangesPage> {
        val pages = mutableListOf(getPage(after, limit))
        while (pages.last().hasMore) {
            val page = getPage(pages.last().nextAfter, limit)
            assertTrue(page.nextAfter > pages.last().nextAfter, "Paging did not move forward")
            pages += page
        }
        return pages
    }

    private suspend fun saveItems(numbers: IntRange) =
        numbers.forEach { repository.addOrUpdateMediaItem(mediaItem(it).toMediaItem()) }

    private fun hashes(numbers: IntRange) = numbers.map { "hash-$it" }

    private fun List<MediaChangesPage>.hashes() = flatMap { it.items }.map { it.assetHash }

    private fun mediaItem(number: Int) = MediaItemDto(
        fileName = "photo-$number.jpg",
        assetHash = "hash-$number",
        size = 2_048,
        timeStampUtcMs = 1_000,
        timeOffsetMs = 0,
        mediaType = MediaType.Image,
        videoDurationMs = null,
        displayWidth = 4_000,
        displayHeight = 3_000
    )
}
