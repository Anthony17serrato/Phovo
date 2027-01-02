package com.serratocreations.phovo.data.photos.repository

import com.serratocreations.phovo.core.database.dao.ClientMediaDao
import com.serratocreations.phovo.core.database.dao.PhovoMediaDao
import com.serratocreations.phovo.core.database.entities.LocalMediaItemWithMetadata
import com.serratocreations.phovo.core.database.entities.MediaItemWithMetadata
import com.serratocreations.phovo.core.model.MediaType
import com.serratocreations.phovo.data.photos.mappers.toMediaItemWithMetadataEntity
import com.serratocreations.phovo.data.photos.mappers.toMediaItems
import com.serratocreations.phovo.data.photos.repository.model.MediaItem
import com.serratocreations.phovo.data.photos.repository.model.UnsyncedMedia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/** The media stored on this device, and which of it still has to be uploaded to the server. */
// TODO Repository APIs should not expose DAO data models
interface ClientMediaRepository : MediaRepository {
    suspend fun getMediaItemByAssetHash(assetHash: String): MediaItemWithMetadata?
    suspend fun getLocalMediaItemWithMetadataByAssetHash(assetHash: String): LocalMediaItemWithMetadata?
    suspend fun addOrUpdateMediaItem(mediaItem: MediaItem)
    fun observeUnsyncedMedia(): Flow<UnsyncedMedia>
    suspend fun getNextUnsyncedItemExcludingUuidSet(
        mediaType: MediaType
    ): LocalMediaItemWithMetadata?

    suspend fun markAsSynced(assetHash: String)

    /**
     * Thread safe API which allows any worker JOB to claim an
     * asset for synchronization. By using this API to claim assets it
     * guarantees that multiple workers do not synchronize the same asset.
     * @param assetHash the unique asset identifier
     * for the asset which is being claimed for synchronization.
     * @return A [Boolean] which indicates whether the API caller
     * is allowed to synchronize the asset. If false another worker has
     * already claimed the asset.
     */
    suspend fun claimItemForSync(assetHash: String): Boolean

    suspend fun removeSyncAsset(assetHash: String)
    suspend fun addSyncFailure(assetHash: String, errorMessage: String?)
    suspend fun clearNonFailedSyncLogs()
}

class ClientMediaRepositoryImpl(
    private val mediaDao: PhovoMediaDao,
    private val clientMediaDao: ClientMediaDao
) : ClientMediaRepository {

    override fun phovoMediaFlow(): Flow<List<MediaItem>> =
        mediaDao.observeAllDescendingTimestamp().toMediaItems()

    override suspend fun getMediaItemByAssetHash(assetHash: String): MediaItemWithMetadata? =
        mediaDao.getMediaItemByAssetHash(assetHash)

    override suspend fun getLocalMediaItemWithMetadataByAssetHash(
        assetHash: String
    ): LocalMediaItemWithMetadata? = mediaDao.getLocalMediaItemWithMetadataByAssetHash(assetHash)

    override suspend fun addOrUpdateMediaItem(mediaItem: MediaItem) {
        val (metadata, localLocation) = mediaItem.toMediaItemWithMetadataEntity()
        if (localLocation != null) {
            clientMediaDao.upsertMetadataWithLocalEntity(metadata, localLocation)
        } else {
            clientMediaDao.upsertMetadata(metadata)
        }
    }

    override fun observeUnsyncedMedia(): Flow<UnsyncedMedia> =
        mediaDao.observeUnsyncedMediaSummary()
            .map { UnsyncedMedia(count = it.count, bytes = it.bytes) }

    override suspend fun getNextUnsyncedItemExcludingUuidSet(
        mediaType: MediaType
    ): LocalMediaItemWithMetadata? = mediaDao.getNextUnsyncedLocalItemExcludingSet(
        mediaType = mediaType,
        currentTimeUtcMs = Clock.System.now().toEpochMilliseconds()
    )

    override suspend fun markAsSynced(assetHash: String) = clientMediaDao.markAsSynced(assetHash)

    override suspend fun claimItemForSync(assetHash: String): Boolean =
        mediaDao.claimItemForSync(assetHash)

    override suspend fun removeSyncAsset(assetHash: String) = mediaDao.removeSyncAsset(assetHash)

    override suspend fun addSyncFailure(assetHash: String, errorMessage: String?) =
        mediaDao.addSyncFailure(
            assetHash = assetHash,
            syncError = errorMessage,
            lastSyncFailTimeUtc = Clock.System.now().toEpochMilliseconds()
        )

    override suspend fun clearNonFailedSyncLogs() = mediaDao.clearInProgressSyncLogs()
}
