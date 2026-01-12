package com.securebox.secureshare

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.securebox.logging.LogManager
import kotlinx.coroutines.*
import org.briarproject.android.dontkillmelib.wakelock.AndroidWakeLockManagerFactory
import org.briarproject.onionwrapper.AndroidTorWrapper
import org.briarproject.onionwrapper.TorWrapper
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Manages embedded Tor lifecycle for SecureShare.
 * Uses Briar's onionwrapper library (same as OnionShare).
 */
object TorManager {
    private const val TAG = "TorManager"

    // Tor state
    val isStarting = mutableStateOf(false)
    val isRunning = mutableStateOf(false)
    val bootstrapProgress = mutableStateOf(0)
    val bootstrapMessage = mutableStateOf("")
    val onionAddress = mutableStateOf<String?>(null)
    val errorMessage = mutableStateOf<String?>(null)

    // Tor configuration (same ports as OnionShare)
    private const val HIDDEN_SERVICE_PORT = 8765
    private const val SOCKS_PORT = 53054
    private const val CONTROL_PORT = 53055

    private var torWrapper: TorWrapper? = null
    private lateinit var appContext: Application
    private lateinit var torDir: File

    // IO Executor like OnionShare (ThreadPoolExecutor with proper configuration)
    private val ioExecutor: Executor = ThreadPoolExecutor(
        0, Int.MAX_VALUE,
        60L, TimeUnit.SECONDS,
        SynchronousQueue(),
        ThreadPoolExecutor.DiscardPolicy()
    )

    /**
     * TorWrapper observer to receive state updates
     */
    private val torObserver = object : TorWrapper.Observer {
        override fun onState(state: TorWrapper.TorState) {
            LogManager.d(TAG, "Tor state: $state")
            when (state) {
                TorWrapper.TorState.NOT_STARTED -> {
                    isStarting.value = false
                    isRunning.value = false
                }
                TorWrapper.TorState.STARTING -> {
                    isStarting.value = true
                    isRunning.value = false
                    bootstrapMessage.value = "Starting Tor..."
                }
                TorWrapper.TorState.STARTED -> {
                    bootstrapMessage.value = "Tor daemon started"
                }
                TorWrapper.TorState.CONNECTING -> {
                    bootstrapMessage.value = "Connecting to Tor network..."
                }
                TorWrapper.TorState.CONNECTED -> {
                    isStarting.value = false
                    isRunning.value = true
                    bootstrapProgress.value = 100
                    bootstrapMessage.value = "Connected"
                    LogManager.i(TAG, "Tor connected!")
                }
                TorWrapper.TorState.DISABLED -> {
                    bootstrapMessage.value = "Network disabled"
                }
                TorWrapper.TorState.STOPPING -> {
                    bootstrapMessage.value = "Stopping..."
                }
                TorWrapper.TorState.STOPPED -> {
                    isStarting.value = false
                    isRunning.value = false
                    bootstrapProgress.value = 0
                    onionAddress.value = null
                }
            }
        }

        override fun onBootstrapPercentage(percentage: Int) {
            LogManager.d(TAG, "Bootstrap: $percentage%")
            bootstrapProgress.value = percentage
        }

        override fun onHsDescriptorUpload(onion: String) {
            LogManager.w(TAG, "onHsDescriptorUpload called with: '$onion' (length: ${onion.length})")
            onionAddress.value = onion
            LogManager.w(TAG, "onionAddress.value set to: ${onionAddress.value}")
        }

        override fun onClockSkewDetected(skewSeconds: Long) {
            LogManager.w(TAG, "Clock skew detected: ${skewSeconds}s")
        }
    }

    /**
     * Initialize TorManager with application context.
     */
    fun init(context: Context) {
        appContext = context.applicationContext as Application
        // Use getDir like OnionShare - creates private directory in app's data
        torDir = appContext.getDir("tor", Context.MODE_PRIVATE)
        LogManager.d(TAG, "TorManager initialized. Tor dir: ${torDir.absolutePath}")
    }

    /**
     * Clean the Tor data directory to ensure fresh state.
     */
    private fun cleanTorDirectory() {
        LogManager.d(TAG, "Cleaning Tor directory: ${torDir.absolutePath}")
        if (torDir.exists()) {
            torDir.listFiles()?.forEach { file ->
                if (file.isDirectory) {
                    file.deleteRecursively()
                } else {
                    file.delete()
                }
            }
        }
        LogManager.d(TAG, "Tor directory cleaned")
    }

    /**
     * Verify that Tor binaries are available.
     */
    private fun verifyTorBinary(): Boolean {
        val nativeLibDir = appContext.applicationInfo.nativeLibraryDir
        val torLib = File(nativeLibDir, "libtor.so")
        val lyrebirdLib = File(nativeLibDir, "liblyrebird.so")

        LogManager.d(TAG, "Native lib dir: $nativeLibDir")
        LogManager.d(TAG, "Tor binary exists: ${torLib.exists()}, size: ${if (torLib.exists()) torLib.length() else 0}")
        LogManager.d(TAG, "Lyrebird binary exists: ${lyrebirdLib.exists()}, size: ${if (lyrebirdLib.exists()) lyrebirdLib.length() else 0}")

        // List all files in native lib dir
        File(nativeLibDir).listFiles()?.forEach { file ->
            LogManager.d(TAG, "  Native lib: ${file.name} (${file.length()} bytes, executable: ${file.canExecute()})")
        }

        return torLib.exists()
    }

    /**
     * Start Tor and create a Hidden Service.
     */
    suspend fun startTor(): Result<String> = withContext(Dispatchers.IO) {
        if (isRunning.value || isStarting.value) {
            LogManager.w(TAG, "Tor already running or starting")
            return@withContext Result.failure(Exception("Tor already running"))
        }

        try {
            isStarting.value = true
            errorMessage.value = null
            bootstrapProgress.value = 0
            bootstrapMessage.value = "Initializing Tor..."

            LogManager.i(TAG, "Starting Tor...")

            // Verify Tor binary exists
            if (!verifyTorBinary()) {
                throw Exception("Tor binary not found in native library directory")
            }

            // Clean data directory for fresh state
            cleanTorDirectory()

            // Detect architecture
            val architecture = detectArchitecture()
            if (architecture == null) {
                throw Exception("Unsupported device architecture")
            }
            LogManager.d(TAG, "Detected architecture: $architecture")
            LogManager.d(TAG, "Tor data directory: ${torDir.absolutePath}")

            // Create WakeLockManager (required by AndroidTorWrapper)
            val wakeLockManager = AndroidWakeLockManagerFactory.createAndroidWakeLockManager(appContext)

            // Create TorWrapper (same configuration as OnionShare)
            val wrapper = AndroidTorWrapper(
                appContext,
                wakeLockManager,
                ioExecutor,
                ContextCompat.getMainExecutor(appContext), // Event executor on main thread
                architecture,
                torDir,
                SOCKS_PORT,
                CONTROL_PORT
            )

            wrapper.setObserver(torObserver)
            torWrapper = wrapper

            // Start Tor
            LogManager.d(TAG, "Calling wrapper.start()...")
            try {
                wrapper.start()
                LogManager.d(TAG, "wrapper.start() completed successfully")
            } catch (e: Exception) {
                LogManager.e(TAG, "wrapper.start() failed: ${e.javaClass.simpleName}: ${e.message}", e)
                throw e
            }
            bootstrapMessage.value = "Starting Tor daemon..."

            // Enable network (no delay needed - onionwrapper handles timing internally)
            LogManager.d(TAG, "Calling wrapper.enableNetwork(true)...")
            wrapper.enableNetwork(true)
            LogManager.d(TAG, "wrapper.enableNetwork(true) completed")
            bootstrapMessage.value = "Connecting to Tor network..."

            // Wait for connection (max 120 seconds)
            var waited = 0
            while (!isRunning.value && waited < 120000) {
                delay(500)
                waited += 500

                if (errorMessage.value != null) {
                    throw Exception(errorMessage.value)
                }
            }

            if (!isRunning.value) {
                throw Exception("Tor connection timeout")
            }

            // Publish hidden service
            LogManager.d(TAG, "Publishing hidden service on port $HIDDEN_SERVICE_PORT...")
            bootstrapMessage.value = "Creating hidden service..."

            try {
                wrapper.publishHiddenService(HIDDEN_SERVICE_PORT, 80, null)
                LogManager.d(TAG, "publishHiddenService() returned successfully")
            } catch (e: Exception) {
                LogManager.e(TAG, "publishHiddenService() failed: ${e.javaClass.simpleName}: ${e.message}", e)
                throw e
            }

            // Wait for onion address (max 60 seconds)
            LogManager.w(TAG, "Waiting for onHsDescriptorUpload callback (max 60s)...")
            waited = 0
            while (onionAddress.value == null && waited < 60000) {
                if (waited % 5000 == 0) {
                    LogManager.w(TAG, "Still waiting for hidden service... ${waited/1000}s elapsed, current value: ${onionAddress.value}")
                }
                delay(500)
                waited += 500
            }

            if (onionAddress.value == null) {
                LogManager.e(TAG, "Timeout waiting for hidden service (60s elapsed)")
                throw Exception("Failed to create hidden service - timeout")
            }

            val address = onionAddress.value!!
            LogManager.w(TAG, "Tor started successfully. Onion address: $address (length: ${address.length})")

            Result.success(address)

        } catch (e: Exception) {
            LogManager.e(TAG, "Failed to start Tor", e)
            errorMessage.value = e.message
            isStarting.value = false
            isRunning.value = false
            stopTor()
            Result.failure(e)
        }
    }

    /**
     * Stop Tor and clean up resources.
     */
    fun stopTor() {
        LogManager.i(TAG, "Stopping Tor...")

        try {
            torWrapper?.stop()
        } catch (e: Exception) {
            LogManager.e(TAG, "Error stopping Tor", e)
        }

        torWrapper = null
        isRunning.value = false
        isStarting.value = false
        bootstrapProgress.value = 0
        bootstrapMessage.value = ""
        onionAddress.value = null

        LogManager.i(TAG, "Tor stopped")
    }

    /**
     * Get the SOCKS proxy port for outbound connections.
     */
    fun getSocksPort(): Int = SOCKS_PORT

    /**
     * Get the Hidden Service port.
     */
    fun getHiddenServicePort(): Int = HIDDEN_SERVICE_PORT

    /**
     * Detect device architecture for Tor binary selection.
     */
    private fun detectArchitecture(): String? {
        for (abi in Build.SUPPORTED_ABIS) {
            when (abi) {
                "arm64-v8a" -> return "arm64_pie"
                "armeabi-v7a" -> return "arm_pie"
                "x86_64" -> return "x86_64_pie"
                "x86" -> return "x86_pie"
            }
        }
        LogManager.e(TAG, "Unsupported ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
        return null
    }
}
