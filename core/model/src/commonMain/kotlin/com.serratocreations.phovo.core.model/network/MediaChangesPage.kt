package com.serratocreations.phovo.core.model.network

import kotlinx.serialization.Serializable

/**
 * One page of the media a server has saved or updated after a point in its catalog, oldest change
 * first.
 *
 * @param nextAfter what to pass as [MediaChangesParams.AFTER] to get the next page. On an empty page
 * it is the value the client sent, so it can always be stored as the client's new position.
 * @param hasMore whether there was more media after this page when it was read.
 */
@Serializable
data class MediaChangesPage(
    val items: List<MediaItemDto>,
    val nextAfter: Long,
    val hasMore: Boolean
)

/** Query parameters of [ApiEndpoints.MEDIA_CHANGES_API]. */
object MediaChangesParams {
    /** Only media with a higher catalog sequence is returned. Starts from the beginning if absent. */
    const val AFTER = "after"

    /** The most items to return. The server may return fewer, see [MediaChangesPage.hasMore]. */
    const val LIMIT = "limit"
}
