package com.serratocreations.phovo.data.photos.repository

import com.serratocreations.phovo.data.photos.repository.model.MediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** The feed on mobile: the media on this device merged with the media on the server. */
// TODO(#228): Remove once the server's catalog is synced into the client database, which the feed
//  can then read on its own.
class LocalAndRemoteMediaRepository(
    private val clientMediaRepository: ClientMediaRepository,
    private val remoteMediaRepository: RemoteMediaRepository,
    private val ioDispatcher: CoroutineDispatcher
) : MediaRepository {

    override fun phovoMediaFlow(): Flow<List<MediaItem>> {
        val remoteItemsFlow = remoteMediaRepository.phovoMediaFlow()
        val localItemsFlow = clientMediaRepository.phovoMediaFlow()

        return combine(remoteItemsFlow, localItemsFlow) { remote, local ->
            (local + remote).distinctBy { it.uniqueAssetIdentifier }
        }.flowOn(ioDispatcher)
    }
}
