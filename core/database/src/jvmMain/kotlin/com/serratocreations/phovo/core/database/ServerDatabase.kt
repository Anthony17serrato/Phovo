package com.serratocreations.phovo.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.serratocreations.phovo.core.database.dao.CatalogDao
import com.serratocreations.phovo.core.database.dao.ServerConfigDao
import com.serratocreations.phovo.core.database.entities.CatalogEntryEntity
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity
import com.serratocreations.phovo.core.database.entities.ProcessingMediaEntity
import com.serratocreations.phovo.core.database.entities.ServerConfigEntity
import com.serratocreations.phovo.core.database.entities.SyncLogEntity

/** The desktop server's database: the shared media tables plus the server's own. */
@Database(
    entities = [
        MediaItemMetadataEntity::class,
        LocalMediaEntity::class,
        ProcessingMediaEntity::class,
        SyncLogEntity::class,
        ServerConfigEntity::class,
        CatalogEntryEntity::class
    ],
    version = 1
)
abstract class ServerDatabase : RoomDatabase(), MediaDatabase {
    abstract fun getServerConfigDao(): ServerConfigDao
    abstract fun getCatalogDao(): CatalogDao
}
