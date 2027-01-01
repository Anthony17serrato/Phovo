package com.serratocreations.phovo.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity

/**
 * The client's writes to media metadata.
 *
 * They are not on the shared [PhovoMediaDao] because the server must not use them: its metadata
 * writes also have to update the catalog that clients sync from.
 */
@Dao
interface ClientMediaDao {
    @Upsert
    suspend fun upsertMetadata(item: MediaItemMetadataEntity)

    @Upsert
    suspend fun upsertLocal(local: LocalMediaEntity)

    @Transaction
    suspend fun upsertMetadataWithLocalEntity(
        metadata: MediaItemMetadataEntity,
        local: LocalMediaEntity
    ) {
        upsertMetadata(metadata)
        upsertLocal(local)
    }

    @Query(
        """
    UPDATE MediaItemMetadataEntity
    SET isSynced = TRUE
    WHERE assetHash = :assetHash
    """
    )
    suspend fun markAsSynced(assetHash: String)
}
