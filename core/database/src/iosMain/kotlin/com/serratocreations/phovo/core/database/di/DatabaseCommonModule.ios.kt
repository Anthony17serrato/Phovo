package com.serratocreations.phovo.core.database.di

import androidx.room.Room
import com.serratocreations.phovo.core.database.ClientDatabase
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.dao.ClientConfigDao
import com.serratocreations.phovo.core.database.dao.ClientMediaDao
import com.serratocreations.phovo.core.database.dao.PermissionsDao
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<ClientDatabase> {
        Room.databaseBuilder<ClientDatabase>(
            name = documentDirectory() + "/phovo_client.db",
        ).buildPhovoDatabase()
    }

    single<MediaDatabase> { get<ClientDatabase>() }

    single<ClientConfigDao> {
        get<ClientDatabase>().getClientConfigDao()
    }

    single<ClientMediaDao> {
        get<ClientDatabase>().getClientMediaDao()
    }

    single<PermissionsDao> {
        get<ClientDatabase>().getPermissionsDao()
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun documentDirectory(): String {
    val documentDirectory = NSFileManager.defaultManager.URLForDirectory(
        directory = NSDocumentDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = false,
        error = null,
    )
    return requireNotNull(documentDirectory?.path) { "No document directory for the database" }
}