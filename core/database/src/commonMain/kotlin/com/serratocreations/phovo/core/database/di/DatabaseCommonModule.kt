package com.serratocreations.phovo.core.database.di

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.serratocreations.phovo.core.database.MediaDatabase
import com.serratocreations.phovo.core.database.dao.PhovoMediaDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.module.Module
import org.koin.dsl.module

/** Provides the platform's database as [MediaDatabase], and the DAOs only that platform has. */
internal expect fun getAndroidDesktopIosModule(): Module

fun getDatabaseModule(): Module = module {
    includes(getAndroidDesktopIosModule())

    single<PhovoMediaDao> {
        get<MediaDatabase>().getPhovoItemDao()
    }
}

/** Builds a platform's database with the settings every platform shares. */
internal fun <T : RoomDatabase> RoomDatabase.Builder<T>.buildPhovoDatabase(): T =
    // TODO: Remove before production builds are made available
    fallbackToDestructiveMigration(true)
        .fallbackToDestructiveMigrationOnDowngrade(true)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
