package com.serratocreations.phovo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.serratocreations.phovo.core.database.entities.CatalogEntryEntity
import com.serratocreations.phovo.core.database.entities.CatalogMediaItem
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity

/** The server's catalog: the order clients page its media in. */
@Dao
interface CatalogDao {
    @Upsert
    suspend fun upsertMetadata(item: MediaItemMetadataEntity)

    @Upsert
    suspend fun upsertLocal(local: LocalMediaEntity)

    /**
     * With REPLACE, an asset that already has an entry gets a new
     * [CatalogEntryEntity.catalogSeq].
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceCatalogEntry(entry: CatalogEntryEntity)

    /**
     * Writes the metadata row and moves it to the end of the catalog, so clients paging the
     * catalog fetch it (again, if it existed).
     */
    @Transaction
    suspend fun upsertCatalogedMetadata(item: MediaItemMetadataEntity) {
        upsertMetadata(item)
        replaceCatalogEntry(CatalogEntryEntity(assetHash = item.assetHash))
    }

    /** [upsertCatalogedMetadata] and the local row in one transaction. */
    @Transaction
    suspend fun upsertCatalogedMetadataWithLocalEntity(
        metadata: MediaItemMetadataEntity,
        local: LocalMediaEntity
    ) {
        upsertCatalogedMetadata(metadata)
        upsertLocal(local)
    }

    /**
     * One page of the catalog: rows cataloged after [afterCatalogSeq], oldest first. The last
     * row's sequence is the cursor for the next page.
     */
    @Query(
        """
        SELECT m.*, c.catalogSeq
        FROM CatalogEntryEntity c
        INNER JOIN MediaItemMetadataEntity m
            ON m.assetHash = c.assetHash
        WHERE c.catalogSeq > :afterCatalogSeq
        ORDER BY c.catalogSeq ASC
        LIMIT :limit
        """
    )
    suspend fun getCatalogPage(afterCatalogSeq: Long, limit: Int): List<CatalogMediaItem>

    /** The highest catalog sequence of any entry, or null when the catalog is empty. */
    @Query("SELECT MAX(catalogSeq) FROM CatalogEntryEntity")
    suspend fun getLatestCatalogSeq(): Long?

    @Query("DELETE FROM CatalogEntryEntity")
    suspend fun clearCatalog()
}
