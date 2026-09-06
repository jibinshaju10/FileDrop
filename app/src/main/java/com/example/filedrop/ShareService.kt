package com.example.filedrop

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.random.Random

/**
 * Foreground service that owns the [FileShareServer] instance. Running it as a foreground
 * service (rather than just inside the Activity) is what keeps the socket alive once the
 * screen locks or the user switches apps mid-transfer.
 */
class ShareService : LifecycleService() {

    private var server: FileShareServer? = null
    private var countdownJob: Job? = null
    private var currentToken: String? = null
    private var currentPort: Int = DEFAULT_PORT

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> stopSharing()
            else -> {
                val timeoutMinutes = intent?.getIntExtra(EXTRA_TIMEOUT_MINUTES, DEFAULT_TIMEOUT_MINUTES)
                    ?: DEFAULT_TIMEOUT_MINUTES
                startSharing(timeoutMinutes)
            }
        }
        return START_NOT_STICKY
    }

    private fun startSharing(timeoutMinutes: Int) {
        if (server?.isAlive == true) return
        createNotificationChannel()

        val token = generateToken()
        var port = DEFAULT_PORT
        var attempts = 0
        var newServer: FileShareServer? = null

        while (newServer == null && attempts < 10) {
            try {
                val candidate = FileShareServer(applicationContext, port, token) { client ->
                    SharedFileStore.onClientConnected(client)
                }
                candidate.start(NANOHTTPD_SOCKET_TIMEOUT_MS, false)
                newServer = candidate
            } catch (_: IOException) {
                port += 1
                attempts += 1
            }
        }

        if (newServer == null) {
            _isRunning.value = false
            stopSelf()
            return
        }

        server = newServer
        currentToken = token
        currentPort = port
        updateServerUrl()
        _isRunning.value = true
        _remainingSeconds.value = timeoutMinutes * 60
        SharedFileStore.clearClients()

        startForeground(NOTIFICATION_ID, buildNotification(_remainingSeconds.value))

        countdownJob?.cancel()
        countdownJob = lifecycleScope.launch {
            while (_remainingSeconds.value > 0) {
                delay(1000)
                _remainingSeconds.value = (_remainingSeconds.value - 1).coerceAtLeast(0)
                // Re-check every tick: the server itself already listens on all interfaces,
                // so if the user turns Wi-Fi/hotspot on (or off) mid-share, this picks the
                // change up and updates (or clears) the URL shown, without restarting anything.
                updateServerUrl()
                val nm = getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIFICATION_ID, buildNotification(_remainingSeconds.value))
            }
            stopSharing()
        }
    }

    /** Refreshes [_serverUrl] from the current Wi-Fi/hotspot IP (never a mobile-data one). */
    private fun updateServerUrl() {
        val token = currentToken ?: return
        val ip = NetworkUtils.getLocalIpAddress()
        _serverUrl.value = if (ip != null) "http://$ip:$currentPort/$token/" else null
    }

    private fun stopSharing() {
        countdownJob?.cancel()
        countdownJob = null
        server?.stop()
        server = null
        currentToken = null
        _isRunning.value = false
        _serverUrl.value = null
        _remainingSeconds.value = 0
        SharedFileStore.clearClients()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        server?.stop()
        server = null
        currentToken = null
        _isRunning.value = false
        _serverUrl.value = null
        super.onDestroy()
    }

    private fun buildNotification(remainingSeconds: Int): Notification {
        val stopIntent = Intent(this, ShareService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = Intent(this, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val minutes = remainingSeconds / 60
        val seconds = remainingSeconds % 60
        val timeText = String.format("%02d:%02d", minutes, seconds)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FileDrop is sharing")
            .setContentText("Auto-stop in $timeText — tap Stop to end now")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "File sharing", NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shown while FileDrop is sharing files on your network"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun generateToken(length: Int = 8): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return (1..length).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    companion object {
        const val ACTION_START = "com.example.filedrop.action.START"
        const val ACTION_STOP = "com.example.filedrop.action.STOP"
        const val EXTRA_TIMEOUT_MINUTES = "timeout_minutes"
        const val DEFAULT_TIMEOUT_MINUTES = 10

        private const val DEFAULT_PORT = 8080
        private const val CHANNEL_ID = "filedrop_share"
        private const val NOTIFICATION_ID = 1001
        private const val NANOHTTPD_SOCKET_TIMEOUT_MS = 5000

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _serverUrl = MutableStateFlow<String?>(null)
        val serverUrl: StateFlow<String?> = _serverUrl.asStateFlow()

        private val _remainingSeconds = MutableStateFlow(0)
        val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()
    }
}
