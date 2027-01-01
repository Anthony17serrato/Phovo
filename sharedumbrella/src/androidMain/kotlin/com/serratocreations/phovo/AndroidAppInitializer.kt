package com.serratocreations.phovo

import com.serratocreations.phovo.core.workmanager.PhovoWorkManager
import com.serratocreations.phovo.data.permissions.PermissionRepository
import com.serratocreations.phovo.data.photos.BackupManager
import com.serratocreations.phovo.data.server.ServerAddressResolver
import kotlinx.coroutines.CoroutineScope

class AndroidAppInitializer(
    applicationScope: CoroutineScope,
    serverAddressResolver: Lazy<ServerAddressResolver>,
    permissionRepository: Lazy<PermissionRepository>,
    backupManager: Lazy<BackupManager>,
    workManager: Lazy<PhovoWorkManager>
): AndroidIosAppInitializer(
    applicationScope,
    serverAddressResolver,
    permissionRepository,
    backupManager,
    workManager
) {

    override fun initialize() {
        super.initialize()
        // Android specific initialization

    }
}