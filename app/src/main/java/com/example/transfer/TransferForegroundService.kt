package com.example.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.model.TransferDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TransferForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                closeService()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_UPDATE, null -> {
                val fallback = latestParams
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: fallback?.title ?: "Max Share"
                val content = intent?.getStringExtra(EXTRA_CONTENT) ?: fallback?.content ?: "0 B / 0 B • 0%"
                val bigText = intent?.getStringExtra(EXTRA_BIG_TEXT) ?: fallback?.bigText
                val subText = intent?.getStringExtra(EXTRA_SUB_TEXT) ?: fallback?.subText
                val progress = if (intent?.hasExtra(EXTRA_PROGRESS) == true) {
                    intent.getIntExtra(EXTRA_PROGRESS, 0).coerceIn(0, 100)
                } else {
                    fallback?.progressPercent ?: 0
                }
                val indeterminate = if (intent?.hasExtra(EXTRA_INDETERMINATE) == true) {
                    intent.getBooleanExtra(EXTRA_INDETERMINATE, false)
                } else {
                    fallback?.indeterminate ?: false
                }
                val isReceiving = if (intent?.hasExtra(EXTRA_IS_RECEIVING) == true) {
                    intent.getBooleanExtra(EXTRA_IS_RECEIVING, false)
                } else {
                    fallback?.isReceiving ?: false
                }

                acquireLocks()
                postNotification(
                    title = title,
                    content = content,
                    bigText = bigText,
                    subText = subText,
                    progress = progress,
                    indeterminate = indeterminate,
                    isReceiving = isReceiving
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        closeService()
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        releaseLocks()
        stopForegroundCompat()
        isForegroundRequested = false
        latestParams = null
        _isRunning.value = false
        if (TransferSessionManager.isTransferActive.value) {
            TransferSessionManager.cancelAllTransfers(applicationContext)
        }
        super.onDestroy()
    }

    private fun closeService() {
        releaseLocks()
        stopForegroundCompat()
        isForegroundRequested = false
        latestParams = null
        _isRunning.value = false
        if (TransferSessionManager.isTransferActive.value) {
            TransferSessionManager.cancelAllTransfers(applicationContext)
        }
        stopSelf()
    }

    private fun postNotification(
        title: String,
        content: String,
        bigText: String?,
        subText: String?,
        progress: Int,
        indeterminate: Boolean,
        isReceiving: Boolean
    ) {
        val notification = buildNotification(
            title = title,
            content = content,
            bigText = bigText,
            subText = subText,
            progress = progress,
            indeterminate = indeterminate,
            isReceiving = isReceiving
        )
        if (!isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundStarted = true
            _isRunning.value = true
        } else {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotificationDirect(params: NotificationParams) {
        postNotification(
            title = params.title,
            content = params.content,
            bigText = params.bigText,
            subText = params.subText,
            progress = params.progressPercent,
            indeterminate = params.indeterminate,
            isReceiving = params.isReceiving
        )
    }

    private fun stopForegroundCompat() {
        if (isForegroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "File Transfers",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows file transfer progress, size, and percentage"
                setShowBadge(false)
                setSound(null, null)
                enableLights(false)
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        title: String,
        content: String,
        bigText: String?,
        subText: String?,
        progress: Int,
        indeterminate: Boolean,
        isReceiving: Boolean
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val smallIcon = if (isReceiving) {
            android.R.drawable.stat_sys_download
        } else {
            android.R.drawable.stat_sys_upload
        }

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .setContentIntent(pendingIntent)

        if (!subText.isNullOrBlank()) {
            builder.setSubText(subText)
        }
        if (!bigText.isNullOrBlank()) {
            builder.setStyle(Notification.BigTextStyle().bigText(bigText))
        }

        return builder.build()
    }

    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "MaxShare:TransferWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        } catch (_: Exception) {}

        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "MaxShare:TransferWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        } catch (_: Exception) {}
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        wakeLock = null

        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        } catch (_: Exception) {}
        wifiLock = null
    }

    private data class NotificationParams(
        val title: String,
        val content: String,
        val bigText: String?,
        val subText: String?,
        val progressPercent: Int,
        val indeterminate: Boolean,
        val isReceiving: Boolean
    )

    companion object {
        private const val CHANNEL_ID = "max_share_transfer_progress"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.example.transfer.action.START"
        private const val ACTION_UPDATE = "com.example.transfer.action.UPDATE"
        private const val ACTION_STOP = "com.example.transfer.action.STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_CONTENT = "extra_content"
        private const val EXTRA_BIG_TEXT = "extra_big_text"
        private const val EXTRA_SUB_TEXT = "extra_sub_text"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_INDETERMINATE = "extra_indeterminate"
        private const val EXTRA_IS_RECEIVING = "extra_is_receiving"

        @Volatile
        private var activeInstance: TransferForegroundService? = null

        @Volatile
        private var latestParams: NotificationParams? = null

        @Volatile
        private var isForegroundRequested = false

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(
            context: Context,
            direction: TransferDirection,
            title: String,
            content: String,
            bigText: String?,
            subText: String?,
            progressPercent: Int,
            indeterminate: Boolean
        ) {
            val isReceiving = direction == TransferDirection.RECEIVE
            val params = NotificationParams(
                title = title,
                content = content,
                bigText = bigText,
                subText = subText,
                progressPercent = progressPercent.coerceIn(0, 100),
                indeterminate = indeterminate,
                isReceiving = isReceiving
            )
            latestParams = params
            isForegroundRequested = true

            val existing = activeInstance
            if (existing != null && existing.isForegroundStarted) {
                existing.updateNotificationDirect(params)
                return
            }

            val intent = Intent(context, TransferForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, params.title)
                putExtra(EXTRA_CONTENT, params.content)
                putExtra(EXTRA_BIG_TEXT, params.bigText)
                putExtra(EXTRA_SUB_TEXT, params.subText)
                putExtra(EXTRA_PROGRESS, params.progressPercent)
                putExtra(EXTRA_INDETERMINATE, params.indeterminate)
                putExtra(EXTRA_IS_RECEIVING, params.isReceiving)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {}
        }

        fun update(
            context: Context,
            direction: TransferDirection,
            title: String,
            content: String,
            bigText: String?,
            subText: String?,
            progressPercent: Int,
            indeterminate: Boolean
        ) {
            if (!_isRunning.value && !isForegroundRequested) return
            val isReceiving = direction == TransferDirection.RECEIVE
            val params = NotificationParams(
                title = title,
                content = content,
                bigText = bigText,
                subText = subText,
                progressPercent = progressPercent.coerceIn(0, 100),
                indeterminate = indeterminate,
                isReceiving = isReceiving
            )
            latestParams = params

            // Update directly in-process if service is alive so background ticks never call startService()
            val existing = activeInstance
            if (existing != null) {
                existing.updateNotificationDirect(params)
            }
        }

        fun stop(context: Context) {
            isForegroundRequested = false
            latestParams = null
            _isRunning.value = false
            try {
                context.stopService(Intent(context, TransferForegroundService::class.java))
            } catch (_: Exception) {}
        }
    }
}
