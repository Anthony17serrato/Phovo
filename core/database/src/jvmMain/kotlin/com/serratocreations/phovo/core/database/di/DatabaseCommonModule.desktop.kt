package com.serratocreations.phovo.core.database.di

import androidx.room.Room
import com.serratocreations.phovo.core.common.util.AppDataDirectoryUtil
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.ServerDatabase
import com.serratocreations.phovo.core.database.dao.ServerConfigDao
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<ServerDatabase> {
        val dbFile = File(AppDataDirectoryUtil.getAppDataDirectory("Phovo"), "phovo_server.db")
        Room.databaseBuilder<ServerDatabase>(
            name = dbFile.absolutePath,
        ).buildPhovoDatabase()
    }

    single<MediaDatabase> { get<ServerDatabase>() }

    single<ServerConfigDao> {
        get<ServerDatabase>().getServerConfigDao()
    }
}

