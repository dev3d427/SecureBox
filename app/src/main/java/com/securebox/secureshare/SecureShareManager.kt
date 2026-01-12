package com.securebox.secureshare

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.securebox.logging.LogManager
import com.securebox.secureshare.models.ConnectionInfo
import com.securebox.secureshare.models.SessionState
import com.securebox.secureshare.models.ShareInfo
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

/**
 * Manages SecureShare sessions.
 * Coordinates TorManager and OnionServer.
 * Uses its own CoroutineScope to survive composition changes.
 */
object SecureShareManager {
    private const val TAG = "SecureShareManager"
    private const val HEARTBEAT_INTERVAL_MS = 5000L // 5 seconds

    // Own scope that survives composition changes
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Session state
    val sessionState = mutableStateOf(SessionState.IDLE)
    val connectionInfo = mutableStateOf<ConnectionInfo?>(null)
    val peerConnected = mutableStateOf(false)
    val errorMessage = mutableStateOf<String?>(null)

    // Role tracking
    val isHost = mutableStateOf(false)

    // Background hosting mode
    val backgroundHostingEnabled = mutableStateOf(false)

    // UI feedback: true when peer just disconnected (for host to show feedback)
    val peerJustDisconnected = mutableStateOf(false)

    // Share info for display
    val shareInfo = mutableStateOf<ShareInfo?>(null)

    // Context reference for file operations
    private var appContext: android.content.Context? = null

    private var onionServer: OnionServer? = null
    private var sessionPassword: String? = null
    private var hostingJob: Job? = null
    private var heartbeatJob: Job? = null

    /**
     * Initialize with application context.
     */
    fun init(context: android.content.Context) {
        appContext = context.applicationContext
        FileShareManager.init(context.applicationContext)
    }

    /**
     * Check if files are selected for sharing.
     */
    fun hasFilesSelected(): Boolean = FileShareManager.selectedFiles.isNotEmpty()

    /**
     * Start hosting a SecureShare session.
     * 1. Prepare files (ZIP)
     * 2. Start Tor
     * 3. Create Hidden Service
     * 4. Start local server
     * 5. Generate connection info (QR code data)
     *
     * Runs in its own coroutine scope to survive composition changes.
     */
    fun startHosting() {
        if (sessionState.value != SessionState.IDLE) {
            LogManager.w(TAG, "Session already active")
            return
        }

        val context = appContext
        if (context == null) {
            LogManager.e(TAG, "Context not initialized - call init() first")
            errorMessage.value = "App not initialized"
            sessionState.value = SessionState.ERROR
            return
        }

        if (FileShareManager.selectedFiles.isEmpty()) {
            LogManager.e(TAG, "No files selected for sharing")
            errorMessage.value = "No files selected"
            sessionState.value = SessionState.ERROR
            return
        }

        isHost.value = true

        hostingJob = scope.launch {
            try {
                sessionState.value = SessionState.STARTING_TOR
                errorMessage.value = null
                peerConnected.value = false

                LogManager.i(TAG, "Starting hosting session...")

                // Prepare files (create ZIP)
                LogManager.i(TAG, "Preparing ${FileShareManager.selectedFiles.size} files...")
                val prepareResult = FileShareManager.prepareShare(context)
                if (prepareResult.isFailure) {
                    throw prepareResult.exceptionOrNull() ?: Exception("Failed to prepare files")
                }
                shareInfo.value = prepareResult.getOrNull()
                LogManager.i(TAG, "Files prepared: ${shareInfo.value?.fileSizeHuman}")

                // Start Tor and get onion address (runs on IO)
                val torResult = withContext(Dispatchers.IO) {
                    TorManager.startTor()
                }

                LogManager.w(TAG, "torResult received: isSuccess=${torResult.isSuccess}, isFailure=${torResult.isFailure}")

                if (torResult.isFailure) {
                    throw torResult.exceptionOrNull() ?: Exception("Failed to start Tor")
                }

                val rawOnionAddress = torResult.getOrThrow()
                LogManager.w(TAG, "Tor started, raw onion: '$rawOnionAddress'")

                // Ensure address has .onion suffix
                val onionAddress = if (rawOnionAddress.endsWith(".onion")) {
                    rawOnionAddress
                } else {
                    "$rawOnionAddress.onion"
                }
                LogManager.w(TAG, "Full onion address: '$onionAddress'")

                // Generate session password
                LogManager.w(TAG, "Generating session password...")
                sessionPassword = SessionCrypto.generateSessionPassword()
                LogManager.w(TAG, "Session password generated (length: ${sessionPassword?.length})")

                // Create connection info
                LogManager.w(TAG, "Creating connection info...")
                val info = ConnectionInfo(
                    onionAddress = onionAddress,
                    password = sessionPassword!!,
                    port = 80
                )
                connectionInfo.value = info
                LogManager.w(TAG, "Connection info created: ${info.toUri()}")

                // Start local HTTP server
                val serverPort = TorManager.getHiddenServicePort()
                LogManager.w(TAG, "Creating OnionServer on port $serverPort...")
                onionServer = OnionServer(
                    port = serverPort,
                    sessionPassword = sessionPassword!!,
                    onPeerConnected = {
                        LogManager.w(TAG, "Peer connected via WebSocket!")
                        scope.launch {
                            peerConnected.value = true
                            sessionState.value = SessionState.CONNECTED
                        }
                    },
                    onPeerDisconnected = {
                        LogManager.w(TAG, "=== PEER DISCONNECTED CALLBACK RECEIVED ===")
                        LogManager.w(TAG, "Current state before update: sessionState=${sessionState.value}, peerConnected=${peerConnected.value}")
                        scope.launch {
                            peerConnected.value = false
                            LogManager.w(TAG, "peerConnected set to false")
                            // Go back to hosting state, waiting for new connection
                            if (sessionState.value == SessionState.CONNECTED) {
                                sessionState.value = SessionState.HOSTING
                                LogManager.w(TAG, "sessionState changed from CONNECTED to HOSTING")

                                // Show disconnect feedback briefly
                                peerJustDisconnected.value = true
                                LogManager.w(TAG, "peerJustDisconnected set to true for UI feedback")

                                // Reset after 5 seconds
                                scope.launch {
                                    delay(5000)
                                    peerJustDisconnected.value = false
                                }
                            }
                            LogManager.w(TAG, "State after update: sessionState=${sessionState.value}, peerConnected=${peerConnected.value}")
                        }
                    }
                )

                LogManager.w(TAG, "Starting OnionServer...")
                onionServer?.start()
                LogManager.w(TAG, "OnionServer started successfully")

                LogManager.w(TAG, "Setting state to HOSTING...")
                sessionState.value = SessionState.HOSTING
                LogManager.w(TAG, "Hosting session ready. State is now: ${sessionState.value}, URI: ${info.toUri()}")

            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to start hosting: ${e.message}", e)
                errorMessage.value = e.message
                sessionState.value = SessionState.ERROR
                stopSessionInternal()
            }
        }
    }

    /**
     * Connect to a hosted SecureShare session.
     * 1. Start Tor (for SOCKS proxy)
     * 2. Connect to peer's .onion address
     * 3. Perform handshake with password
     * 4. Start heartbeat to maintain connection status
     *
     * Runs in its own coroutine scope to survive composition changes.
     */
    fun connectToHost(info: ConnectionInfo) {
        if (sessionState.value != SessionState.IDLE) {
            LogManager.w(TAG, "Session already active")
            return
        }

        isHost.value = false

        hostingJob = scope.launch {
            try {
                sessionState.value = SessionState.STARTING_TOR
                errorMessage.value = null
                connectionInfo.value = info

                LogManager.i(TAG, "Connecting to host: ${info.getShortAddress()}")

                // Start Tor if not running (we need SOCKS proxy)
                if (!TorManager.isRunning.value) {
                    val torResult = withContext(Dispatchers.IO) {
                        TorManager.startTor()
                    }
                    if (torResult.isFailure) {
                        throw torResult.exceptionOrNull() ?: Exception("Failed to start Tor")
                    }
                }

                sessionState.value = SessionState.CONNECTING

                // Connect via Tor SOCKS proxy (on IO thread)
                val result = withContext(Dispatchers.IO) {
                    performHandshake(info)
                }

                if (result.first == 200 && result.second == "CONNECTED") {
                    LogManager.i(TAG, "Handshake successful, sending initial ping...")

                    // Send initial ping immediately to establish connection on host side
                    val pingOk = withContext(Dispatchers.IO) {
                        performPing(info)
                    }

                    if (pingOk) {
                        LogManager.i(TAG, "Connected to peer successfully!")
                        peerConnected.value = true
                        sessionState.value = SessionState.CONNECTED

                        // Start heartbeat for live status
                        startHeartbeat(info)
                    } else {
                        throw Exception("Initial ping failed")
                    }
                } else {
                    throw Exception("Handshake failed: ${result.second}")
                }

            } catch (e: Exception) {
                LogManager.e(TAG, "Failed to connect: ${e.message}", e)
                errorMessage.value = e.message
                sessionState.value = SessionState.ERROR
            }
        }
    }

    /**
     * Perform HTTP handshake with host.
     */
    private fun performHandshake(info: ConnectionInfo): Pair<Int, String> {
        val socksPort = TorManager.getSocksPort()
        val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(OnionServer.LOCALHOST, socksPort))

        val url = URL(info.getHttpUrl("/handshake"))
        LogManager.d(TAG, "Connecting to: $url via SOCKS proxy :$socksPort")

        val connection = url.openConnection(proxy) as java.net.HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 60000  // 60s for Tor
        connection.readTimeout = 60000
        connection.setRequestProperty("Content-Type", "text/plain")

        // Send password
        connection.outputStream.use { os ->
            os.write(info.password.toByteArray())
        }

        val responseCode = connection.responseCode
        val responseBody = if (responseCode == 200) {
            connection.inputStream.bufferedReader().readText()
        } else {
            connection.errorStream?.bufferedReader()?.readText() ?: "Unknown error"
        }

        LogManager.d(TAG, "Handshake response: $responseCode - $responseBody")
        return Pair(responseCode, responseBody)
    }

    /**
     * Start HTTP heartbeat to host for live status.
     */
    private fun startHeartbeat(info: ConnectionInfo) {
        heartbeatJob = scope.launch {
            LogManager.w(TAG, "Starting heartbeat connection...")

            // Use HTTP heartbeat (more reliable over Tor SOCKS proxy)
            while (isActive && sessionState.value == SessionState.CONNECTED) {
                delay(HEARTBEAT_INTERVAL_MS)

                try {
                    val pingResult = withContext(Dispatchers.IO) {
                        performPing(info)
                    }

                    if (!pingResult) {
                        LogManager.w(TAG, "Heartbeat failed - host disconnected")
                        peerConnected.value = false
                        sessionState.value = SessionState.ERROR
                        errorMessage.value = "Connection lost"
                        break
                    }
                } catch (e: Exception) {
                    LogManager.e(TAG, "Heartbeat error: ${e.message}")
                    peerConnected.value = false
                    sessionState.value = SessionState.ERROR
                    errorMessage.value = "Connection lost: ${e.message}"
                    break
                }
            }

            LogManager.w(TAG, "Heartbeat stopped")
        }
    }

    /**
     * Perform HTTP ping to check if host is still alive.
     * Timeout reduced to 10 seconds for faster disconnect detection.
     */
    private fun performPing(info: ConnectionInfo): Boolean {
        return try {
            val socksPort = TorManager.getSocksPort()
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(OnionServer.LOCALHOST, socksPort))

            val url = URL(info.getHttpUrl("/ping"))
            val connection = url.openConnection(proxy) as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000  // 10s (reduced from 30s)
            connection.readTimeout = 10000     // 10s (reduced from 30s)

            val responseCode = connection.responseCode
            val responseBody = connection.inputStream.bufferedReader().readText()

            responseCode == 200 && responseBody == "PONG"
        } catch (e: Exception) {
            LogManager.e(TAG, "Ping failed: ${e.message}")
            false
        }
    }

    /**
     * Stop the current session and clean up.
     */
    fun stopSession() {
        LogManager.i(TAG, "Stopping session requested...")
        hostingJob?.cancel()
        hostingJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null

        scope.launch(Dispatchers.IO) {
            stopSessionInternal()
        }
    }

    /**
     * Internal stop method that runs on IO thread.
     */
    private fun stopSessionInternal() {
        LogManager.i(TAG, "Stopping session internal...")

        try {
            onionServer?.stop()
        } catch (e: Exception) {
            LogManager.e(TAG, "Error stopping server: ${e.message}")
        }
        onionServer = null

        try {
            TorManager.stopTor()
        } catch (e: Exception) {
            LogManager.e(TAG, "Error stopping Tor: ${e.message}")
        }

        // Clean up file share resources
        FileShareManager.cleanup()

        sessionPassword = null
        connectionInfo.value = null
        peerConnected.value = false
        peerJustDisconnected.value = false
        backgroundHostingEnabled.value = false
        isHost.value = false
        shareInfo.value = null
        sessionState.value = SessionState.IDLE
        errorMessage.value = null

        LogManager.i(TAG, "Session stopped")
    }

    /**
     * Check if currently in an active session.
     */
    fun isSessionActive(): Boolean {
        return sessionState.value != SessionState.IDLE && sessionState.value != SessionState.ERROR
    }

    /**
     * Fetch file info from host (client side).
     */
    suspend fun fetchFileInfo(info: ConnectionInfo): Result<ShareInfo> = withContext(Dispatchers.IO) {
        try {
            val socksPort = TorManager.getSocksPort()
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(OnionServer.LOCALHOST, socksPort))

            val url = URL(info.getHttpUrl("/files"))
            LogManager.d(TAG, "Fetching file info from: $url")

            val connection = url.openConnection(proxy) as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 60000
            connection.readTimeout = 60000

            val responseCode = connection.responseCode
            if (responseCode != 200) {
                return@withContext Result.failure(Exception("Failed to get file info: $responseCode"))
            }

            val responseBody = connection.inputStream.bufferedReader().readText()
            LogManager.d(TAG, "File info response: $responseBody")

            // Parse JSON manually (avoid adding more dependencies)
            val fileName = extractJsonString(responseBody, "fileName") ?: "secureshare.zip"
            val fileSize = extractJsonLong(responseBody, "fileSize") ?: 0L
            val fileCount = extractJsonInt(responseBody, "fileCount") ?: 0
            val fileSizeHuman = extractJsonString(responseBody, "fileSizeHuman") ?: "Unknown"

            val shareInfoResult = ShareInfo(fileName, fileSize, fileCount, fileSizeHuman)
            shareInfo.value = shareInfoResult

            Result.success(shareInfoResult)
        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to fetch file info: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Download file from host (client side).
     * Saves to Downloads folder.
     * @param onProgress Callback with progress (0.0 to 1.0) and bytes downloaded
     */
    suspend fun downloadFile(
        context: android.content.Context,
        info: ConnectionInfo,
        onProgress: (progress: Float, bytesDownloaded: Long, totalBytes: Long) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val socksPort = TorManager.getSocksPort()
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(OnionServer.LOCALHOST, socksPort))

            val url = URL(info.getHttpUrl("/download"))
            LogManager.i(TAG, "Starting download from: $url")

            val connection = url.openConnection(proxy) as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 120000  // 2 minutes for large files
            connection.readTimeout = 0          // No timeout for download stream

            val responseCode = connection.responseCode
            if (responseCode != 200) {
                return@withContext Result.failure(Exception("Download failed: $responseCode"))
            }

            // Get filename from Content-Disposition header or use default
            val contentDisposition = connection.getHeaderField("Content-Disposition")
            val fileName = if (contentDisposition != null && contentDisposition.contains("filename=")) {
                contentDisposition.substringAfter("filename=").trim('"')
            } else {
                shareInfo.value?.fileName ?: "secureshare.zip"
            }

            // Get total size from shareInfo or Content-Length
            val totalSize = shareInfo.value?.fileSize
                ?: connection.contentLengthLong.takeIf { it > 0 }
                ?: 0L

            // Save to Downloads directory
            val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS
            )
            val outputFile = File(downloadsDir, fileName)

            LogManager.i(TAG, "Saving to: ${outputFile.absolutePath} (total: $totalSize bytes)")

            // Stream download to file with progress
            connection.inputStream.use { input ->
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var downloadedBytes = 0L
                    var lastProgressUpdate = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead

                        // Update progress every 32KB to avoid too frequent updates
                        if (downloadedBytes - lastProgressUpdate >= 32768 || bytesRead == -1) {
                            lastProgressUpdate = downloadedBytes
                            val progress = if (totalSize > 0) {
                                (downloadedBytes.toFloat() / totalSize).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            // Switch to Main thread for UI update
                            withContext(kotlinx.coroutines.Dispatchers.Main) {
                                onProgress(progress, downloadedBytes, totalSize)
                            }
                        }
                    }

                    // Final progress update
                    withContext(kotlinx.coroutines.Dispatchers.Main) {
                        onProgress(1f, downloadedBytes, totalSize)
                    }

                    LogManager.i(TAG, "Downloaded $downloadedBytes bytes")
                }
            }

            LogManager.i(TAG, "Download complete: ${outputFile.absolutePath}")
            Result.success(outputFile)

        } catch (e: Exception) {
            LogManager.e(TAG, "Download failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Simple JSON parsing helpers (avoid adding kotlinx.serialization dependency)
    private fun extractJsonString(json: String, key: String): String? {
        val pattern = """"$key"\s*:\s*"([^"]*)"""".toRegex()
        return pattern.find(json)?.groupValues?.get(1)
    }

    private fun extractJsonLong(json: String, key: String): Long? {
        val pattern = """"$key"\s*:\s*(\d+)""".toRegex()
        return pattern.find(json)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun extractJsonInt(json: String, key: String): Int? {
        val pattern = """"$key"\s*:\s*(\d+)""".toRegex()
        return pattern.find(json)?.groupValues?.get(1)?.toIntOrNull()
    }

    /**
     * Enable background hosting mode.
     * Starts the foreground service to keep hosting alive when app is in background.
     */
    fun enableBackgroundHosting(context: android.content.Context) {
        LogManager.i(TAG, "Enabling background hosting")
        backgroundHostingEnabled.value = true
        SecureShareService.start(context)
    }

    /**
     * Disable background hosting mode.
     * Stops the foreground service.
     */
    fun disableBackgroundHosting(context: android.content.Context) {
        LogManager.i(TAG, "Disabling background hosting")
        backgroundHostingEnabled.value = false
        SecureShareService.stop(context)
    }

    /**
     * Toggle background hosting mode.
     */
    fun toggleBackgroundHosting(context: android.content.Context) {
        if (backgroundHostingEnabled.value) {
            disableBackgroundHosting(context)
        } else {
            enableBackgroundHosting(context)
        }
    }
}
