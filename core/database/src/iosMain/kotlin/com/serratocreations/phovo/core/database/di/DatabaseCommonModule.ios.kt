package com.serratocreations.phovo.core.database.di

import androidx.room.Room
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.PhovoDatabase
import com.serratocreations.phovo.core.database.dao.ClientConfigDao
import com.serratocreations.phovo.core.database.dao.PermissionsDao
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

@OptIn(ExperimentalForeignApi::class)
internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<PhovoDatabase> {
        fun documentDirectory(): String {
            val documentDirectory = NSFileManager.defaultManager.URLForDirectory(
                directory = NSDocumentDirectory,
                inDomain = NSUserDomainMask,
                appropriateForURL = null,
                create = false,
                error = null,
            )
            return requireNotNull(documentDirectory?.path)
        }

        val dbFilePath = documentDirectory() + "/phovo.db"
        Room.databaseBuilder<PhovoDatabase>(
            name = dbFilePath,
        ).buildPhovoDatabase()
    }

    single<MediaDatabase> { get<PhovoDatabase>() }

    single<ClientConfigDao> {
        get<PhovoDatabase>().getClientConfigDao()
    }

    single<PermissionsDao> {
        get<PhovoDatabase>().getPermissionsDao()
    }
}
