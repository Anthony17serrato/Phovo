package com.serratocreations.phovo.data.photos.repository

import com.serratocreations.phovo.core.database.dao.CatalogDao
import com.serratocreations.phovo.core.database.dao.PhovoMediaDao
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.ProcessingMediaEntity
import com.serratocreations.phovo.core.database.entities.ProcessingState
import com.serratocreations.phovo.data.photos.mappers.toMediaItemWithMetadataEntity
import com.serratocreations.phovo.data.photos.mappers.toMediaItems
import com.serratocreations.phovo.data.photos.repository.model.MediaItem
import kotlinx.coroutines.flow.Flow

/** The media stored on this server: files clients uploaded and files found in the backup directory. */
// TODO Repository APIs should not expose DAO data models
interface ServerMediaRepository : MediaRepository {
    suspend fun getLocalMediaByAssetHash(assetHash: String): LocalMediaEntity?
    suspend fun doesCompleteAssetExist(assetHash: String): Boolean
    suspend fun addOrUpdateLocalMediaItem(localMediaEntity: LocalMediaEntity)

    /**
     * Stores the item and moves it to the end of the catalog, so clients fetch it on their next
     * sync, again if they already had it.
     */
    suspend fun addOrUpdateMediaItem(mediaItem: MediaItem)
    fun observeFirstUnprocessedFullLocalMedia(): Flow<LocalMediaEntity?>

    /** @return false if another worker is already processing the asset. */
    suspend fun tryProcessingClaim(assetHash: String): Boolean
    suspend fun removeProcessingClaim(assetHash: String)
}

class ServerMediaRepositoryImpl(
    private val mediaDao: PhovoMediaDao,
    private val catalogDao: CatalogDao
) : ServerMediaRepository {

    override fun phovoMediaFlow(): Flow<List<MediaItem>> =
        mediaDao.observeAllDescendingTimestamp().toMediaItems()

    override suspend fun getLocalMediaByAssetHash(assetHash: String): LocalMediaEntity? =
        mediaDao.getLocalMediaByAssetHash(assetHash)

    override suspend fun doesCompleteAssetExist(assetHash: String): Boolean =
        mediaDao.getNonPartialLocalMediaByAssetHash(assetHash) != null

    override suspend fun addOrUpdateLocalMediaItem(localMediaEntity: LocalMediaEntity) =
        mediaDao.upsertLocal(localMediaEntity)

    override suspend fun addOrUpdateMediaItem(mediaItem: MediaItem) {
        val (metadata, localLocation) = mediaItem.toMediaItemWithMetadataEntity()
        if (localLocation != null) {
            catalogDao.upsertCatalogedMetadataWithLocalEntity(metadata, localLocation)
        } else {
            catalogDao.upsertCatalogedMetadata(metadata)
        }
    }

    override fun observeFirstUnprocessedFullLocalMedia(): Flow<LocalMediaEntity?> =
        mediaDao.observeFirstUnprocessedFullLocalMedia()

    override suspend fun tryProcessingClaim(assetHash: String): Boolean =
        mediaDao.tryClaim(ProcessingMediaEntity(assetHash, ProcessingState.Processing)) != -1L

    override suspend fun removeProcessingClaim(assetHash: String) {
        mediaDao.removeClaim(assetHash)
    }
}
