package com.serratocreations.phovo.core.database

import androidx.room.Room
import com.serratocreations.phovo.core.database.di.buildPhovoDatabase
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity
import com.serratocreations.phovo.core.model.MediaType
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CatalogDaoTest {
    private val database = Room.inMemoryDatabaseBuilder<ServerDatabase>(
        factory = { ServerDatabase_Impl() }
    ).buildPhovoDatabase()
    private val catalogDao = database.getCatalogDao()

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun emptyCatalog_hasNoLatestSequenceAndNoRows() = runBlocking {
        assertNull(catalogDao.getLatestCatalogSeq())
        assertEquals(emptyList(), catalogHashes())
    }

    @Test
    fun page_isInSaveOrderNotDateOrder() = runBlocking {
        catalogDao.upsertCatalogedMetadata(metadata("newest", timeStampUtcMs = 3_000))
        catalogDao.upsertCatalogedMetadata(metadata("oldest", timeStampUtcMs = 1_000))
        catalogDao.upsertCatalogedMetadata(metadata("middle", timeStampUtcMs = 2_000))

        assertEquals(listOf("newest", "oldest", "middle"), catalogHashes())
    }

    @Test
    fun page_startsAfterTheSequenceAndStopsAtTheLimit() = runBlocking {
        listOf("a", "b", "c", "d").forEach { catalogDao.upsertCatalogedMetadata(metadata(it)) }
        val firstSeq = catalogDao.getCatalogPage(afterCatalogSeq = 0, limit = 1).single().catalogSeq

        val page = catalogDao.getCatalogPage(afterCatalogSeq = firstSeq, limit = 2)

        assertEquals(listOf("b", "c"), page.map { it.mediaItemMetadataEntity.assetHash })
    }

    @Test
    fun savingAnItemAgain_movesItsOnlyEntryToTheEnd() = runBlocking {
        catalogDao.upsertCatalogedMetadata(metadata("a"))
        catalogDao.upsertCatalogedMetadata(metadata("b"))
        val latestBefore = assertNotNull(catalogDao.getLatestCatalogSeq())

        catalogDao.upsertCatalogedMetadata(metadata("a", fileName = "renamed.jpg"))

        assertEquals(listOf("b", "a"), catalogHashes())
        val changed = catalogDao.getCatalogPage(afterCatalogSeq = latestBefore, limit = 10).single()
        assertEquals("renamed.jpg", changed.mediaItemMetadataEntity.fileName)
        assertEquals(changed.catalogSeq, catalogDao.getLatestCatalogSeq())
    }

    @Test
    fun savingWithALocalEntity_catalogsTheItem() = runBlocking {
        catalogDao.upsertCatalogedMetadataWithLocalEntity(
            metadata = metadata("a"),
            local = LocalMediaEntity(assetHash = "a", localUri = "/photos/a.jpg", isPartial = false)
        )

        assertEquals(listOf("a"), catalogHashes())
    }

    /** A reused sequence would hide the new item from clients that are already past it. */
    @Test
    fun sequencesAreNotReusedAfterTheCatalogIsCleared() = runBlocking {
        catalogDao.upsertCatalogedMetadata(metadata("a"))
        catalogDao.upsertCatalogedMetadata(metadata("b"))
        val latestBefore = assertNotNull(catalogDao.getLatestCatalogSeq())

        catalogDao.clearCatalog()
        assertNull(catalogDao.getLatestCatalogSeq())
        catalogDao.upsertCatalogedMetadata(metadata("c"))

        assertTrue(assertNotNull(catalogDao.getLatestCatalogSeq()) > latestBefore)
    }

    private suspend fun catalogHashes(): List<String> =
        catalogDao.getCatalogPage(afterCatalogSeq = 0, limit = 100)
            .map { it.mediaItemMetadataEntity.assetHash }

    private fun metadata(
        assetHash: String,
        fileName: String = "$assetHash.jpg",
        timeStampUtcMs: Long = 1_000
    ) = MediaItemMetadataEntity(
        assetHash = assetHash,
        isSynced = false,
        fileName = fileName,
        timeStampUtcMs = timeStampUtcMs,
        timeOffsetMs = 0,
        size = 2_048,
        mediaType = MediaType.Image,
        videoDurationMs = null,
        displayWidth = 4_000,
        displayHeight = 3_000
    )
}
