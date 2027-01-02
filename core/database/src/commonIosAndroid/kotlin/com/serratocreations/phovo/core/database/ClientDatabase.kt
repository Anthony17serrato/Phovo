package com.serratocreations.phovo.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.serratocreations.phovo.core.database.dao.ClientConfigDao
import com.serratocreations.phovo.core.database.dao.ClientMediaDao
import com.serratocreations.phovo.core.database.dao.PermissionsDao
import com.serratocreations.phovo.core.database.entities.ClientConfigEntity
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.database.entities.MediaItemMetadataEntity
import com.serratocreations.phovo.core.database.entities.PermissionsEntity
import com.serratocreations.phovo.core.database.entities.ProcessingMediaEntity
import com.serratocreations.phovo.core.database.entities.SyncLogEntity

/** The mobile client's database: the shared media tables plus the client's own. */
@Database(
    entities = [
        MediaItemMetadataEntity::class,
        LocalMediaEntity::class,
        ProcessingMediaEntity::class,
        SyncLogEntity::class,
        ClientConfigEntity::class,
        PermissionsEntity::class
    ],
    version = 1
)
@ConstructedBy(ClientDatabaseConstructor::class)
abstract class ClientDatabase : RoomDatabase(), MediaDatabase {
    abstract fun getClientConfigDao(): ClientConfigDao
    abstract fun getClientMediaDao(): ClientMediaDao
    abstract fun getPermissionsDao(): PermissionsDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object ClientDatabaseConstructor : RoomDatabaseConstructor<ClientDatabase> {
    override fun initialize(): ClientDatabase
}
