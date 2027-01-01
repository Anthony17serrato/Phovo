package com.serratocreations.phovo.data.server.data.http

import com.serratocreations.phovo.core.model.network.ApiEndpoints.MEDIA_CHANGES_API
import com.serratocreations.phovo.core.model.network.MediaChangesParams
import com.serratocreations.phovo.data.photos.repository.ServerMediaRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/** Caps how much of the library one request can load into memory. */
internal const val MAX_MEDIA_CHANGES_LIMIT = 500

/** Lets clients page through the media saved since their last sync. */
internal fun Route.mediaChangesRoute(serverMediaRepository: ServerMediaRepository) {
    get("/${MEDIA_CHANGES_API.value}") {
        val afterParam = call.request.queryParameters[MediaChangesParams.AFTER]
        val after = if (afterParam == null) 0L else afterParam.toLongOrNull()
        if (after == null || after < 0) {
            call.respond(HttpStatusCode.BadRequest, "${MediaChangesParams.AFTER} must be 0 or more")
            return@get
        }

        val limitParam = call.request.queryParameters[MediaChangesParams.LIMIT]
        val limit = if (limitParam == null) MAX_MEDIA_CHANGES_LIMIT else limitParam.toIntOrNull()
        if (limit == null || limit < 1) {
            call.respond(HttpStatusCode.BadRequest, "${MediaChangesParams.LIMIT} must be 1 or more")
            return@get
        }

        call.respond(
            HttpStatusCode.OK,
            serverMediaRepository.getMediaChanges(
                after = after,
                limit = limit.coerceAtMost(MAX_MEDIA_CHANGES_LIMIT)
            )
        )
    }
}
