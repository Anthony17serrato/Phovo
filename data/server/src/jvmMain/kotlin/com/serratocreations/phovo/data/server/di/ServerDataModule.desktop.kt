package com.serratocreations.phovo.data.server.di

import com.serratocreations.phovo.core.common.di.APPLICATION_SCOPE
import com.serratocreations.phovo.core.common.di.IO_DISPATCHER
import com.serratocreations.phovo.core.database.di.getDatabaseModule
import com.serratocreations.phovo.data.server.data.DesktopServerConfigManager
import com.serratocreations.phovo.data.server.data.DesktopServerConfigManagerImpl
import com.serratocreations.phovo.core.serverconfig.ServerConfigRepository
import com.serratocreations.phovo.core.serverconfig.DesktopServerConfigRepository
import com.serratocreations.phovo.data.server.data.http.PhovoHttpServer
import com.serratocreations.phovo.data.server.data.network.HostAddressDataSource
import com.serratocreations.phovo.data.server.data.repository.ServerEventsRepository
import org.koin.dsl.binds
import org.koin.dsl.module

internal actual fun getAndroidDesktopIosModules(): org.koin.core.module.Module = module {
    includes(getDatabaseModule())

    single {
        DesktopServerConfigRepository(get())
    } binds arrayOf(DesktopServerConfigRepository::class, ServerConfigRepository::class)

    single { ServerEventsRepository() }

    single { HostAddressDataSource(get()) }

    single { PhovoHttpServer(get()) }

    single {
        DesktopServerConfigManagerImpl(
            logger = get(),
            serverConfigRepository = get(),
            serverEventsRepository = get(),
            serverMediaRepository = get(),
            hostAddressDataSource = get(),
            httpServer = get(),
            appScope = get(APPLICATION_SCOPE),
            ioDispatcher = get(IO_DISPATCHER)
        )
    } binds arrayOf(DesktopServerConfigManager::class)
}