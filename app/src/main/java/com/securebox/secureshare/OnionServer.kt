package com.securebox.secureshare

import com.securebox.logging.LogManager
import com.securebox.secureshare.models.TransferState
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Embedded HTTP server running on localhost.
 * Tor routes traffic from .onion address to this server.
 *
 * Endpoints:
 * - POST /handshake - Authenticate peer with session password
 * - GET /status - Check if server is alive
 * - GET /files - Get info about shared files (JSON)
 * - GET /download - Download the shared ZIP file
 * - WS /ws - WebSocket for live connection status
 */
class OnionServer(
    private val port: Int,
    private val sessionPassword: String,
    private val onPeerConnected: () -> Unit,
    private val onPeerDisconnected: () -> Unit
) {
    companion object {
        /** Localhost address for Tor binding */
        const val LOCALHOST = "127.0.0.1"
    }

    private val TAG = "OnionServer"
    private val PING_TIMEOUT_MS = 15000L // 15 seconds without ping = disconnected (reduced from 20s)

    // Own managed scope - NOT GlobalScope! This ensures proper lifecycle management
    private val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var server: ApplicationEngine? = null
    private var peerConnected = false
    private var activeWebSocketSession: WebSocketSession? = null
    private var lastPingTime: Long = 0
    private var pingMonitorJob: kotlinx.coroutines.Job? = null

    /**
     * Start the Ktor server on localhost.
     * Like OnionShare: no withContext, caller handles dispatcher.
     */
    fun start() {
        try {
            LogManager.w(TAG, "Creating embeddedServer on port $port...")

            server = embeddedServer(Netty, port = port, host = LOCALHOST) {
                install(WebSockets) {
                    pingPeriod = Duration.ofSeconds(15)
                    timeout = Duration.ofSeconds(30)
                    maxFrameSize = Long.MAX_VALUE
                    masking = false
                }
                configureRouting()
            }.also {
                LogManager.w(TAG, "Starting Netty server...")
                it.start()
            }

            LogManager.w(TAG, "OnionServer started successfully on $LOCALHOST:$port")
        } catch (e: Exception) {
            LogManager.e(TAG, "FAILED to start OnionServer: ${e.javaClass.simpleName}: ${e.message}", e)
            throw e
        }
    }

    /**
     * Configure HTTP and WebSocket routes.
     */
    private fun Application.configureRouting() {
        routing {
            // Health check
            get("/status") {
                LogManager.d(TAG, "GET /status")
                call.respondText("OK", ContentType.Text.Plain)
            }

            // Handshake - authenticate peer
            post("/handshake") {
                LogManager.d(TAG, "POST /handshake received")

                try {
                    val body = call.receiveText()
                    val providedPassword = body.trim()

                    LogManager.d(TAG, "Handshake attempt (password length: ${providedPassword.length})")

                    if (SessionCrypto.verifyPassword(providedPassword, sessionPassword)) {
                        LogManager.i(TAG, "Handshake successful - peer authenticated")
                        call.respond(HttpStatusCode.OK, "CONNECTED")
                    } else {
                        LogManager.w(TAG, "Handshake failed - invalid password")
                        call.respond(HttpStatusCode.Unauthorized, "INVALID_PASSWORD")
                    }
                } catch (e: Exception) {
                    LogManager.e(TAG, "Handshake error: ${e.message}")
                    call.respond(HttpStatusCode.BadRequest, "ERROR")
                }
            }

            // WebSocket for live connection
            webSocket("/ws") {
                val sessionId = System.currentTimeMillis().toString()
                LogManager.w(TAG, "WebSocket connection opened: $sessionId")

                // Store session and notify
                activeWebSocketSession = this
                peerConnected = true
                onPeerConnected()

                try {
                    // Send welcome message
                    send(Frame.Text("CONNECTED"))

                    // Keep connection alive and handle messages
                    for (frame in incoming) {
                        when (frame) {
                            is Frame.Text -> {
                                val text = frame.readText()
                                LogManager.d(TAG, "WS received: $text")

                                // Echo back for ping/pong
                                if (text == "PING") {
                                    send(Frame.Text("PONG"))
                                }
                            }
                            is Frame.Close -> {
                                LogManager.w(TAG, "WS close frame received")
                                break
                            }
                            else -> {}
                        }
                    }
                } catch (e: ClosedReceiveChannelException) {
                    LogManager.w(TAG, "WebSocket closed by peer")
                } catch (e: Exception) {
                    LogManager.e(TAG, "WebSocket error: ${e.message}")
                } finally {
                    // Peer disconnected
                    LogManager.w(TAG, "WebSocket connection closed: $sessionId")
                    activeWebSocketSession = null
                    peerConnected = false
                    onPeerDisconnected()
                }
            }

            // Ping endpoint for connection testing and heartbeat
            get("/ping") {
                lastPingTime = System.currentTimeMillis()

                // First ping from client = connected
                if (!peerConnected) {
                    LogManager.w(TAG, "First ping received - peer connected")
                    peerConnected = true
                    onPeerConnected()
                    startPingMonitor()
                }

                call.respondText("PONG", ContentType.Text.Plain)
            }

            // File info endpoint - returns JSON with file metadata
            get("/files") {
                LogManager.d(TAG, "GET /files")

                val shareInfo = FileShareManager.getShareInfo()
                if (shareInfo == null) {
                    LogManager.w(TAG, "No files available for sharing")
                    call.respond(HttpStatusCode.NotFound, "NO_FILES")
                    return@get
                }

                // Build JSON manually to avoid kotlinx.serialization dependency
                val jsonResponse = buildString {
                    append("{")
                    append("\"fileName\":\"${shareInfo.fileName}\",")
                    append("\"fileSize\":${shareInfo.fileSize},")
                    append("\"fileCount\":${shareInfo.fileCount},")
                    append("\"fileSizeHuman\":\"${shareInfo.fileSizeHuman}\"")
                    append("}")
                }

                call.respondText(jsonResponse, ContentType.Application.Json)
            }

            // Download endpoint - streams the ZIP file
            get("/download") {
                LogManager.i(TAG, "GET /download - starting file transfer")

                val zipFile = FileShareManager.getZipFile()
                if (zipFile == null || !zipFile.exists()) {
                    LogManager.e(TAG, "ZIP file not found")
                    call.respond(HttpStatusCode.NotFound, "FILE_NOT_FOUND")
                    return@get
                }

                val shareInfo = FileShareManager.getShareInfo()
                val fileName = shareInfo?.fileName ?: "secureshare.zip"

                // Mark transfer as in progress
                FileShareManager.markTransferring()

                // Set headers for file download
                call.response.header(
                    HttpHeaders.ContentDisposition,
                    ContentDisposition.Attachment.withParameter(
                        ContentDisposition.Parameters.FileName,
                        fileName
                    ).toString()
                )

                LogManager.i(TAG, "Streaming file: $fileName (${zipFile.length()} bytes)")

                // Stream the file (Ktor handles this efficiently)
                call.respondFile(zipFile)

                // Mark transfer as completed after response
                FileShareManager.markCompleted()
                LogManager.i(TAG, "File transfer completed")
            }
        }
    }

    /**
     * Monitor for ping timeout - if no pings received, peer disconnected.
     * Uses serverScope (NOT GlobalScope) for proper lifecycle management.
     */
    private fun startPingMonitor() {
        pingMonitorJob?.cancel()
        pingMonitorJob = serverScope.launch {
            LogManager.w(TAG, "Ping monitor started - checking every 3 seconds, timeout: ${PING_TIMEOUT_MS}ms")
            while (peerConnected) {
                delay(3000) // Check every 3 seconds (more responsive)

                val timeSinceLastPing = System.currentTimeMillis() - lastPingTime
                LogManager.d(TAG, "Ping monitor check: ${timeSinceLastPing}ms since last ping (timeout: ${PING_TIMEOUT_MS}ms)")

                if (timeSinceLastPing > PING_TIMEOUT_MS) {
                    LogManager.w(TAG, "PING TIMEOUT - peer disconnected! (${timeSinceLastPing}ms since last ping)")
                    peerConnected = false
                    LogManager.w(TAG, "Calling onPeerDisconnected callback...")
                    onPeerDisconnected()
                    LogManager.w(TAG, "onPeerDisconnected callback completed")
                    break
                }
            }
            LogManager.w(TAG, "Ping monitor stopped")
        }
    }

    /**
     * Stop the server and cancel all coroutines.
     */
    fun stop() {
        LogManager.i(TAG, "Stopping OnionServer...")

        // Cancel ping monitor first
        pingMonitorJob?.cancel()
        pingMonitorJob = null

        // Cancel the entire server scope (cleans up all coroutines)
        serverScope.cancel()

        try {
            server?.stop(1000, 2000, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            LogManager.e(TAG, "Error stopping server: ${e.message}")
        }
        server = null
        activeWebSocketSession = null
        peerConnected = false
        lastPingTime = 0
        LogManager.i(TAG, "OnionServer stopped completely")
    }

    /**
     * Check if a peer is connected.
     */
    fun isPeerConnected(): Boolean = peerConnected
}
