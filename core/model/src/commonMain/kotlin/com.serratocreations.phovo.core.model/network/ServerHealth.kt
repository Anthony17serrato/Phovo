package com.serratocreations.phovo.core.model.network

import kotlinx.serialization.Serializable

/**
 * A server's response to a health probe.
 *
 * [serverId] is what makes a client's stored connection durable. It identifies the server
 * independently of whatever address it currently holds, so a client can tell "my server moved" from
 * "some other machine now answers on that address".
 *
 * [latestCatalogSeq] is the sequence of the newest entry in the server's catalog, or 0 when it is
 * empty. A client whose own position is lower has changes to fetch.
 */
@Serializable
data class ServerHealth(
    val serverId: String,
    val serverName: String,
    val latestCatalogSeq: Long,
    val protocolVersion: Int = PhovoProtocol.VERSION
)

object PhovoProtocol {
    /** Bumped when the client/server contract changes in a way older peers cannot handle. */
    const val VERSION = 1
}
