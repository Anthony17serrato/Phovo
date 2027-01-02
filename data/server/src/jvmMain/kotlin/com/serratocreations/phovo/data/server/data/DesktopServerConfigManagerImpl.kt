package com.serratocreations.phovo.data.server.data

import com.serratocreations.phovo.core.common.HIGH_RES_THUMBNAIL_DIR
import com.serratocreations.phovo.core.common.LOW_RES_THUMBNAIL_DIR
import com.serratocreations.phovo.core.common.PART_EXTENSION
import com.serratocreations.phovo.core.database.entities.LocalMediaEntity
import com.serratocreations.phovo.core.logger.PhovoLogger
import com.serratocreations.phovo.core.model.network.MediaItemDto
import com.serratocreations.phovo.core.model.network.UploadInitResponse
import com.serratocreations.phovo.data.photos.repository.ServerMediaRepository
import com.serratocreations.phovo.core.model.ServerConfig
import com.serratocreations.phovo.core.model.network.ApiEndpoints
import com.serratocreations.phovo.core.model.network.ServerHealth
import com.serratocreations.phovo.core.model.network.ServerTxtRecord
import com.serratocreations.phovo.core.model.network.ApiEndpoints.GET_ALL_MEDIA_API
import com.serratocreations.phovo.core.model.network.ApiEndpoints.HEALTH_API
import com.serratocreations.phovo.core.model.network.ApiEndpoints.HIGH_RES_THUMBNAIL_API
import com.serratocreations.phovo.core.model.network.ApiEndpoints.LOW_RES_THUMBNAIL_API
import com.serratocreations.phovo.core.model.network.ApiEndpoints.SOURCE_FILE_API
import com.serratocreations.phovo.data.photos.mappers.toMediaItemDto
import com.serratocreations.phovo.core.serverconfig.DesktopServerConfigRepository
import com.serratocreations.phovo.data.server.data.http.PhovoHttpServer
import com.serratocreations.phovo.data.server.data.http.mediaChangesRoute
import com.serratocreations.phovo.data.server.data.network.HostAddressDataSource
import com.serratocreations.phovo.data.server.data.repository.ServerEventsRepository
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.absolutePath
import io.github.vinceglb.filekit.createDirectories
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.exists
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import io.ktor.server.application.*
import io.ktor.server.http.content.staticResources
import io.ktor.server.plugins.autohead.AutoHeadResponse
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.partialcontent.PartialContent
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.util.cio.writeChannel
import io.ktor.utils.io.copyAndClose
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.time.LocalDateTime
import java.net.InetAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import kotlin.uuid.ExperimentalUuidApi

class DesktopServerConfigManagerImpl(
    logger: PhovoLogger,
    private val serverConfigRepository: DesktopServerConfigRepository,
    private val serverEventsRepository: ServerEventsRepository,
    private val serverMediaRepository: ServerMediaRepository,
    private val hostAddressDataSource: HostAddressDataSource,
    private val httpServer: PhovoHttpServer,
    private val appScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher
): DesktopServerConfigManager {
    // Caches the current config state for new subscribers
    private val serverConfigState = MutableStateFlow(ServerConfigState())
    private val log = logger.withTag("DesktopServerConfigManagerImpl")
    private var jmdns: JmDNS? = null

    private companion object {
        // Only one instance is ever advertised, so the DNS-SD tie breakers carry no information.
        const val SERVICE_WEIGHT = 0
        const val SERVICE_PRIORITY = 0
    }

    init {
        Runtime.getRuntime().addShutdownHook(Thread {
            try {
                jmdns?.unregisterAllServices()
                jmdns?.close()
            } catch (e: Exception) {
                System.err.println("Error shutting down JmDNS: ${e.message}")
            }
            httpServer.stop()
        })
    }

    override fun getDefaultServerName(): String {
        val rawName = try {
            InetAddress.getLocalHost().hostName
        } catch (e: Exception) {
            System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "Phovo Server"
        }
        val cleanName = rawName.substringBefore(".")
        return if (cleanName.isEmpty() || cleanName.matches(Regex("\\d+"))) {
            "Phovo Server"
        } else {
            cleanName
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    private val routingConfig: Application.() -> Unit = {
        install(StatusPages) {
            exception<IllegalStateException> { call, cause ->
                call.respondText("App in illegal state as ${cause.message}")
            }
        }
        install(ContentNegotiation) {
            json(Json { prettyPrint = true; isLenient = true; ignoreUnknownKeys = true })
        }
        // Video players fetch source files in byte ranges. AVPlayer won't play a file from a server
        // that ignores Range, and without it other players can't seek without downloading the
        // whole file first.
        install(PartialContent)
        install(AutoHeadResponse)

        routing {
            staticResources("/content", "mycontent")

            get("/") {
                serverEventsRepository.addServerEventLog("get ${LocalDateTime.now()}")
                call.respond(HttpStatusCode.OK, "Phovo server is running")
            }

            // Liveness plus identity. Clients use serverId to confirm they are still talking to
            // the server they paired with, rather than to whoever now holds that address.
            get("/${HEALTH_API.value}") {
                val config = serverConfigRepository.observeServerConfig().first()
                val serverId = serverConfigRepository.serverId()
                if (config == null || serverId == null) {
                    call.respond(HttpStatusCode.ServiceUnavailable, "Server is not configured")
                    return@get
                }
                call.respond(
                    HttpStatusCode.OK,
                    ServerHealth(
                        serverId = serverId,
                        serverName = config.serverName,
                        latestCatalogSeq = serverMediaRepository.getLatestCatalogSeq()
                    )
                )
            }

            get("/${GET_ALL_MEDIA_API.value}") {
                val mediaItems = serverMediaRepository.phovoMediaFlow().first()
                val mediaItemDtos = mediaItems.map { it.toMediaItemDto() }
                serverEventsRepository.addServerEventLog("GET_MEDIA_API ${LocalDateTime.now()}")
                call.respond(HttpStatusCode.OK, mediaItemDtos)
            }

            mediaChangesRoute(serverMediaRepository)

            // --- THUMBNAILS API ---
            get("/${LOW_RES_THUMBNAIL_API.value}{hash}") {
                val hash = call.parameters["hash"] ?: return@get call.respond(HttpStatusCode.BadRequest, "Missing hash parameter")

                val directory = serverConfigRepository.observeServerConfig().first()
                    ?.backupDirectory ?: return@get call.respond(HttpStatusCode.InternalServerError, "No server config")

                val thumbnailFile =
                    File(directory.absolutePath(), "$LOW_RES_THUMBNAIL_DIR/$hash.webp")

                if (thumbnailFile.exists()) {
                    call.respondFile(thumbnailFile)
                } else {
                    call.respond(HttpStatusCode.NotFound, "Low-res thumbnail not found")
                }
            }

            get("/${HIGH_RES_THUMBNAIL_API.value}{hash}") {
                val hash = call.parameters["hash"] ?: return@get call.respond(HttpStatusCode.BadRequest, "Missing hash parameter")

                val directory = serverConfigRepository.observeServerConfig().first()
                    ?.backupDirectory ?: return@get call.respond(HttpStatusCode.InternalServerError, "No server config")

                val thumbnailFile = File(directory.absolutePath(), "$HIGH_RES_THUMBNAIL_DIR/$hash.webp")

                if (thumbnailFile.exists()) {
                    call.respondFile(thumbnailFile)
                } else {
                    call.respond(HttpStatusCode.NotFound, "High-res thumbnail not found")
                }
            }

            get("/${SOURCE_FILE_API.value}{hash}") {
                val hash = call.parameters["hash"] ?: return@get call.respond(HttpStatusCode.BadRequest, "Missing hash parameter")

                val localItem = serverMediaRepository.getLocalMediaByAssetHash(hash)
                    ?: return@get call.respond(HttpStatusCode.NotFound, "Asset not found")

                val sourceFile = PlatformFile(localItem.localUri)

                if (sourceFile.exists()) {
                    call.respondFile(sourceFile.file)
                } else {
                    call.respond(HttpStatusCode.NotFound, "Source file not found")
                }
            }

            // Upload initialization – send JSON metadata once
            post("/upload/init") {
                val mediaItemDto = call.receive<MediaItemDto>()
                // TODO If file exists but is partial, delete file and allow re-upload
                // TODO if filename exist but asset hash is different, append a _n to the filename
                if (serverMediaRepository.doesCompleteAssetExist(mediaItemDto.assetHash)) {
                    call.respond(
                        HttpStatusCode.OK,
                        UploadInitResponse(
                            uploadRequired = false,
                            message = "Asset already exists"
                        )
                    )
                    return@post
                }

                val directory = serverConfigRepository.observeServerConfig().first()
                    ?.backupDirectory ?: error("No Server Config")

                directory.createDirectories(mustCreate = false)

                val filePath = directory / (mediaItemDto.fileName + PART_EXTENSION)

                Files.newOutputStream(
                    filePath.file.toPath(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
                ).use { }

                val localMediaEntity = LocalMediaEntity(
                    assetHash = mediaItemDto.assetHash,
                    localUri = filePath.absolutePath(),
                    isPartial = true
                )

                serverMediaRepository.addOrUpdateLocalMediaItem(localMediaEntity)

                call.respond(
                    HttpStatusCode.Created,
                    UploadInitResponse(
                        uploadRequired = true,
                        message = "Upload initialized"
                    )
                )
            }

            // Chunk appending – raw bytes
            post("/upload/chunk") {
                // TODO Use Asset Hash instead of file name
                val fileName = call.request.headers["X-File-Name"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val chunkIndex = call.request.headers["X-Chunk-Index"]?.toIntOrNull() ?: 0
                val totalChunks = call.request.headers["X-Chunk-Total"]?.toIntOrNull()
                // TODO Migrate to FileKit
                val directory = serverConfigRepository.observeServerConfig().first()
                    ?.backupDirectory?.absolutePath()?.plus("/") ?: error("No server config")

                val filePath = Paths.get(directory, "$fileName$PART_EXTENSION")
                call.receiveChannel().copyAndClose(filePath.toFile().writeChannel())

                this@DesktopServerConfigManagerImpl.log.i { "Appended chunk $chunkIndex/$totalChunks to $fileName (${Files.size(filePath)} bytes so far)" }

                call.respond(HttpStatusCode.Created, "Chunk uploaded")
            }

            // Finalize upload – rename .part → real file
            post("/upload/complete") {
                // TODO verify final file matches the asset hash
                val localUuid = call.receiveText() // client just sends file uuid
                var localMediaEntity = serverMediaRepository.getLocalMediaByAssetHash(localUuid)
                    ?: run {
                        call.respond(HttpStatusCode.NotFound, "Server is missing" +
                                " a record for the provided uuid.")
                        return@post
                    }

                suspend fun moveFileToFinalPath(): String = withContext(ioDispatcher) {
                    try {
                        val filePath = Paths.get(localMediaEntity.localUri)

                        val finalPath = filePath.parent.resolve(
                            filePath.fileName.toString().removeSuffix(PART_EXTENSION)
                        )

                        Files.move(filePath, finalPath, StandardCopyOption.REPLACE_EXISTING)

                        finalPath.toAbsolutePath().toString()
                    } catch (e: Exception) {
                        this@DesktopServerConfigManagerImpl.log.e(e) { "Exception moving file" }
                        throw e
                    }
                }
                this@DesktopServerConfigManagerImpl.log.i { "Upload complete for $localUuid" }
                localMediaEntity = localMediaEntity.copy(
                    localUri = moveFileToFinalPath(),
                    isPartial = false
                )
                serverMediaRepository.addOrUpdateLocalMediaItem(localMediaEntity)
                call.respond(HttpStatusCode.OK)
            }
        }
    }

    override fun observeDeviceServerConfigurationState(scope: CoroutineScope): Flow<ServerConfigState> {
        scope.observeDeviceServerConfigurationState()
        return serverConfigState.asStateFlow()
    }

    private fun CoroutineScope.observeDeviceServerConfigurationState() {
        serverEventsRepository.serverEventLogsFlow().onEach { logs ->
            serverConfigState.update { it.copy(serverEventLogs = logs) }
        }.launchIn(this)
    }

    override fun configureDeviceAsServer(serverConfig: ServerConfig.ServerSpecificServerConfig) {
        appScope.launch {
            log.i { "configureDeviceAsServer $serverConfig" }
            serverConfigRepository.updateServerConfig(serverConfig)
            serverConfigState.update {
                it.copy(
                    configStatus = ConfigStatus.Starting
                )
            }
            launch(ioDispatcher) {
                try {
                    jmdns?.unregisterAllServices()
                    jmdns?.close()
                } catch (e: Exception) {
                    log.e(e) { "Error closing existing JmDNS" }
                }
                jmdns = null

                val boundPort = httpServer.start(routingConfig)
                if (boundPort == null) {
                    // No port could be bound at all. Nothing the user can act on, so return to the
                    // unconfigured state they can retry from rather than hanging on "Starting".
                    log.e { "Server could not be started, no port could be bound" }
                    serverConfigState.update { it.copy(configStatus = ConfigStatus.NotConfigured) }
                    return@launch
                }

                val hostIp = hostAddressDataSource.hostIPv4()
                val serverId = serverConfigRepository.serverId()
                if (serverId == null) {
                    // Written by updateServerConfig above, so this is only reachable if that failed.
                    log.e { "Server id missing after configuration, skipping mDNS advertisement" }
                    serverConfigState.update {
                        it.copy(configStatus = ConfigStatus.Configured("http://$hostIp:$boundPort"))
                    }
                    return@launch
                }
                log.i { "Starting JmDNS advertisement for server IP: $hostIp id: $serverId" }
                try {
                    val inetAddress = InetAddress.getByName(hostIp)
                    val sanitizedName = serverConfig.serverName.replace(".", " ")
                    val txtRecord = ServerTxtRecord.encode(serverId = serverId)
                    jmdns = JmDNS.create(inetAddress, "PhovoServer").apply {
                        val serviceInfo = ServiceInfo.create(
                            "_phovo._tcp.local.",
                            sanitizedName,
                            boundPort,
                            SERVICE_WEIGHT,
                            SERVICE_PRIORITY,
                            txtRecord
                        )
                        registerService(serviceInfo)
                    }
                    log.i { "JmDNS service registered with TXT $txtRecord" }
                } catch (e: Exception) {
                    log.e(e) { "Failed to start JmDNS service advertising" }
                }

                serverConfigState.update {
                    it.copy(configStatus = ConfigStatus.Configured(
                        serverUrl = "http://$hostIp:$boundPort"
                    ))
                }
            }
        }
    }
}