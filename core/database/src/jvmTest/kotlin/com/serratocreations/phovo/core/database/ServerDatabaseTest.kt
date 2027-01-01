package com.serratocreations.phovo.core.database

import androidx.room.Room
import com.serratocreations.phovo.core.database.di.buildPhovoDatabase
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity
import com.serratocreations.phovo.core.database.entities.ServerConfigEntity
import com.serratocreations.phovo.core.model.MediaType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Opens [ServerDatabase] the way the desktop module does, through its generated class rather than
 * Room's reflection lookup, and checks both the shared and the server-only DAOs work against it.
 */
class ServerDatabaseTest {
    private val database = Room.inMemoryDatabaseBuilder<ServerDatabase>(
        factory = { ServerDatabase_Impl() }
    ).buildPhovoDatabase()

    @AfterTest
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun sharedMediaDaoReadsBackCatalogedItem() = runBlocking {
        val metadata = MediaItemMetadataEntity(
            assetHash = "hash",
            isSynced = false,
            fileName = "photo.jpg",
            timeStampUtcMs = 1_000,
            timeOffsetMs = 0,
            size = 2_048,
            mediaType = MediaType.Image,
            videoDurationMs = null,
            displayWidth = 4_000,
            displayHeight = 3_000,
        )
        val local = LocalMediaEntity(assetHash = "hash", localUri = "/photos/photo.jpg", isPartial = false)

        database.getCatalogDao().upsertCatalogedMetadataWithLocalEntity(metadata, local)

        val item = database.getPhovoItemDao().getMediaItemByAssetHash("hash")
        assertEquals(metadata, item?.mediaItemMetadataEntity)
        assertEquals(local, item?.localLocation)
    }

    @Test
    fun serverConfigDaoReadsBackConfig() = runBlocking {
        val config = ServerConfigEntity(
            backupDirectory = "/backups",
            serverName = "Server",
            serverId = "server-id",
        )

        database.getServerConfigDao().insert(config)

        assertEquals(config, database.getServerConfigDao().serverConfigFlow().first())
    }
}
