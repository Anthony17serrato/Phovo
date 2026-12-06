package com.serratocreations.phovo.core.database.di

import android.content.Context
import androidx.room.Room
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.PhovoDatabase
import com.serratocreations.phovo.core.database.dao.ClientConfigDao
import com.serratocreations.phovo.core.database.dao.PermissionsDao
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<PhovoDatabase> {
        val appContext = get<Context>().applicationContext
        val dbFile = appContext.getDatabasePath("phovo.db")
        Room.databaseBuilder<PhovoDatabase>(
            context = appContext,
            name = dbFile.absolutePath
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
