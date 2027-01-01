package com.serratocreations.phovo.core.database.di

import android.content.Context
import androidx.room.Room
import com.serratocreations.phovo.core.database.ClientDatabase
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.dao.ClientConfigDao
import com.serratocreations.phovo.core.database.dao.ClientMediaDao
import com.serratocreations.phovo.core.database.dao.PermissionsDao
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun getAndroidDesktopIosModule(): Module = module {
    single<ClientDatabase> {
        val appContext = get<Context>().applicationContext
        val dbFile = appContext.getDatabasePath("phovo_client.db")
        Room.databaseBuilder<ClientDatabase>(
            context = appContext,
            name = dbFile.absolutePath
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
