package com.serratocreations.phovo.core.database.di

import androidx.room.Room
import com.serratocreations.phovo.core.common.util.AppDataDirectoryUtil
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.ServerDatabase
import com.serratocreations.phovo.core.database.ServerDatabase_Impl
import com.serratocreations.phovo.core.database.dao.CatalogDao
import com.serratocreations.phovo.core.database.dao.ServerConfigDao
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<ServerDatabase> {
        val dbFile = File(AppDataDirectoryUtil.getAppDataDirectory("Phovo"), "phovo_server.db")
        Room.databaseBuilder<ServerDatabase>(
            name = dbFile.absolutePath,
            // Room's default finds ServerDatabase_Impl by reflection, which breaks once a shrinker
            // renames or removes it. A database declared only in jvmMain can't use @ConstructedBy
            // (its expect object would sit in the same module as the generated actual), so the
            // generated class is created directly.
            factory = { ServerDatabase_Impl() },
        ).buildPhovoDatabase()
    }

    single<MediaDatabase> { get<ServerDatabase>() }

    single<ServerConfigDao> {
        get<ServerDatabase>().getServerConfigDao()
    }

    single<CatalogDao> {
        get<ServerDatabase>().getCatalogDao()
    }
}

