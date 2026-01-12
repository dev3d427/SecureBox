package com.securebox.secureshare

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.securebox.MainActivity
import com.securebox.logging.LogManager
import com.securebox.secureshare.models.SessionState
import kotlinx.coroutines.*

/**
 * Foreground Service for background SecureShare hosting.
 * Keeps the Tor connection and OnionServer alive when app is in background.
 */
class SecureShareService : Service() {

    companion object {
        private const val TAG = "SecureShareService"
        private const val CHANNEL_ID = "secureshare_hosting"
        private const val NOTIFICATION_ID = 7749

        // Service state
        var isRunning = false
            private set

        private var instance: SecureShareService? = null

        fun start(context: Context) {
            if (isRunning) {
                LogManager.w(TAG, "Service already running")
                return
            }
            LogManager.i(TAG, "Starting SecureShareService...")
            val intent = Intent(context, SecureShareService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            LogManager.i(TAG, "Stopping SecureShareService...")
            val intent = Intent(context, SecureShareService::class.java)
            context.stopService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        LogManager.i(TAG, "Service onCreate")
        createNotificationChannel()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stateMonitorJob: Job? = null
    private var lastState: SessionState? = null
    private var lastPeerConnected: Boolean? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        LogManager.i(TAG, "Service onStartCommand, action: ${intent?.action}")

        // Handle stop action from notification
        if (intent?.action == "STOP") {
            LogManager.i(TAG, "Stop action received from notification")
            SecureShareManager.backgroundHostingEnabled.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning = true
        instance = this

        // Start as foreground service with notification
        startForeground(NOTIFICATION_ID, createNotification())

        // Initialize TorManager if needed
        TorManager.init(applicationContext)

        // Start monitoring state changes to update notification
        startStateMonitor()

        return START_STICKY
    }

    private fun startStateMonitor() {
        stateMonitorJob?.cancel()
        stateMonitorJob = serviceScope.launch {
            while (isActive) {
                val currentState = SecureShareManager.sessionState.value
                val currentPeerConnected = SecureShareManager.peerConnected.value

                // Update notification if state changed
                if (currentState != lastState || currentPeerConnected != lastPeerConnected) {
                    LogManager.d(TAG, "State changed: $lastState -> $currentState, peer: $lastPeerConnected -> $currentPeerConnected")
                    lastState = currentState
                    lastPeerConnected = currentPeerConnected
                    updateNotification()
                }

                delay(1000) // Check every second
            }
        }
    }

    override fun onDestroy() {
        LogManager.i(TAG, "Service onDestroy")
        isRunning = false
        instance = null

        // Stop state monitor
        stateMonitorJob?.cancel()
        serviceScope.cancel()

        // Stop the session when service is killed
        SecureShareManager.stopSession()

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Private Share Hosting",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when Private Share is hosting in background"
                setShowBadge(false)
            }
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
            LogManager.d(TAG, "Notification channel created")
        }
    }

    private fun createNotification(): Notification {
        // Intent to open app when notification is tapped
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Stop action
        val stopIntent = Intent(this, SecureShareService::class.java).apply {
            action = "STOP"
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val statusText = when (SecureShareManager.sessionState.value) {
            SessionState.CONNECTED -> "Peer connected"
            SessionState.HOSTING -> "Waiting for peer..."
            SessionState.STARTING_TOR -> "Starting Tor..."
            else -> "Hosting session"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Private Share Active")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    /**
     * Update notification text (called when connection status changes).
     */
    private fun updateNotification() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, createNotification())
        LogManager.d(TAG, "Notification updated")
    }
}
