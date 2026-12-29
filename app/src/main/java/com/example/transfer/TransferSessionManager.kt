package com.example.transfer

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import com.example.model.FileItem
import com.example.model.IncomingTransferRequest
import com.example.model.TransferDirection
import com.example.model.TransferStats
import com.example.model.TransferStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * In-process transfer coordinator holding lightweight Wi-Fi and CPU locks
 * strictly while a P2P transfer is active, with zero notifications.
 */
object TransferSessionManager {

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var engine: FileTransferEngine? = null
    private var transferJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    @Volatile
    var isAppInBackground: Boolean = false

    @Volatile
    var onTransferStartedUi: (() -> Unit)? = null

    @Volatile
    var onTransferFinishedInBackground: (() -> Unit)? = null

    private val _transferFiles = MutableStateFlow<List<FileItem>>(emptyList())
    val transferFiles: StateFlow<List<FileItem>> = _transferFiles.asStateFlow()

    private val _transferStats = MutableStateFlow(TransferStats())
    val transferStats: StateFlow<TransferStats> = _transferStats.asStateFlow()

    private val _transferDirection = MutableStateFlow(TransferDirection.SEND)
    val transferDirection: StateFlow<TransferDirection> = _transferDirection.asStateFlow()

    private val _isTransferActive = MutableStateFlow(false)
    val isTransferActive: StateFlow<Boolean> = _isTransferActive.asStateFlow()

    private val _isTransferComplete = MutableStateFlow(false)
    val isTransferComplete: StateFlow<Boolean> = _isTransferComplete.asStateFlow()

    private val _transferError = MutableStateFlow<String?>(null)
    val transferError: StateFlow<String?> = _transferError.asStateFlow()

    private val _incomingRequest = MutableStateFlow<IncomingTransferRequest?>(null)
    val incomingRequest: StateFlow<IncomingTransferRequest?> = _incomingRequest.asStateFlow()

    @Volatile
    private var pendingIncomingDecision: CompletableDeferred<Boolean>? = null

    fun respondToIncomingRequest(accepted: Boolean) {
        _incomingRequest.value = null
        pendingIncomingDecision?.complete(accepted)
        pendingIncomingDecision = null
    }

    private fun getOrCreateEngine(context: Context): FileTransferEngine {
        val current = engine
        if (current != null) return current
        return synchronized(this) {
            engine ?: FileTransferEngine(context.applicationContext).also { engine = it }
        }
    }

    fun setDirection(direction: TransferDirection) {
        _transferDirection.value = direction
    }

    fun prepareOutgoingSelection(files: List<FileItem>) {
        _transferError.value = null
        _transferFiles.value = files
        _transferStats.value = TransferStats()
        _isTransferComplete.value = false
        _transferDirection.value = TransferDirection.SEND
    }

    fun clearError() {
        _transferError.value = null
    }

    fun setError(message: String?) {
        _transferError.value = message
    }

    fun resetSessionState(context: Context) {
        cancelAllTransfers(context)
        _transferFiles.value = emptyList()
        _transferStats.value = TransferStats()
        _isTransferComplete.value = false
        _transferError.value = null
    }

    fun startSendingFiles(
        context: Context,
        isGroupOwner: Boolean,
        hostAddress: String,
        files: List<FileItem>,
        senderName: String = "Nearby device",
        onConnectedStarted: () -> Unit = {}
    ) {
        if (_isTransferActive.value) return
        val appContext = context.applicationContext
        val transferEngine = getOrCreateEngine(appContext)

        _transferDirection.value = TransferDirection.SEND
        _isTransferActive.value = true
        _isTransferComplete.value = false
        _transferError.value = null
        _transferFiles.value = files
        _transferStats.value = TransferStats(totalBytes = files.sumOf { it.sizeBytes })

        acquireTransferLocks(appContext)

        transferJob?.cancel()
        transferJob = sessionScope.launch {
            transferEngine.sendFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                files = files,
                senderName = senderName,
                onTransferStarted = { initialFiles, initialStats ->
                    _transferFiles.value = initialFiles
                    _transferStats.value = initialStats
                    onConnectedStarted()
                    onTransferStartedUi?.invoke()
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                },
                onComplete = { success, error ->
                    handleTransferComplete(success, error)
                }
            )
        }
    }

    fun startReceivingFiles(
        context: Context,
        isGroupOwner: Boolean,
        hostAddress: String,
        autoAccept: Boolean = false,
        onConnectedStarted: () -> Unit = {}
    ) {
        if (_isTransferActive.value) return
        val appContext = context.applicationContext
        val transferEngine = getOrCreateEngine(appContext)

        _transferDirection.value = TransferDirection.RECEIVE
        _isTransferActive.value = true
        _isTransferComplete.value = false
        _transferError.value = null
        _incomingRequest.value = null
        _transferFiles.value = emptyList()
        _transferStats.value = TransferStats()

        acquireTransferLocks(appContext)

        transferEngine.stopTransfer()
        transferJob?.cancel()
        transferJob = sessionScope.launch {
            transferEngine.receiveFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                onConfirmIncoming = { request ->
                    if (autoAccept) {
                        true
                    } else {
                        val deferred = CompletableDeferred<Boolean>()
                        pendingIncomingDecision = deferred
                        _incomingRequest.value = request
                        try {
                            deferred.await()
                        } finally {
                            if (pendingIncomingDecision === deferred) {
                                pendingIncomingDecision = null
                                _incomingRequest.value = null
                            }
                        }
                    }
                },
                onTransferStarted = { initialFiles, initialStats ->
                    _transferFiles.value = initialFiles
                    _transferStats.value = initialStats
                    onConnectedStarted()
                    onTransferStartedUi?.invoke()
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                },
                onComplete = { success, error ->
                    handleTransferComplete(success, error)
                }
            )
        }
    }

    fun cancelTransferringFile(fileId: String) {
        engine?.cancelFile(fileId)
        _transferFiles.update { list ->
            list.map { item ->
                if (item.id == fileId) item.copy(status = TransferStatus.CANCELLED) else item
            }
        }
    }

    fun cancelAllTransfers(@Suppress("UNUSED_PARAMETER") context: Context) {
        pendingIncomingDecision?.complete(false)
        pendingIncomingDecision = null
        _incomingRequest.value = null
        engine?.stopTransfer()
        engine = null
        transferJob?.cancel()
        transferJob = null
        _isTransferActive.value = false
        releaseTransferLocks()
        _transferFiles.update { list ->
            list.map {
                if (it.status == TransferStatus.TRANSFERRING || it.status == TransferStatus.PENDING) {
                    it.copy(status = TransferStatus.CANCELLED)
                } else it
            }
        }
    }

    private fun handleTransferComplete(
        success: Boolean,
        error: String?
    ) {
        pendingIncomingDecision?.complete(false)
        pendingIncomingDecision = null
        _incomingRequest.value = null
        engine = null
        transferJob = null
        _isTransferActive.value = false
        _isTransferComplete.value = success
        releaseTransferLocks()
        if (isAppInBackground) {
            onTransferFinishedInBackground?.invoke()
        }
        if (!success && error != null && !error.contains("closed", ignoreCase = true)) {
            _transferError.value = error
        }
    }

    private fun acquireTransferLocks(context: Context) {
        try {
            if (wakeLock == null) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "MaxShare:TransferWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(10 * 60 * 1000L)
            }
        } catch (_: Exception) {}

        try {
            if (wifiLock == null) {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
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

    private fun releaseTransferLocks() {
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
}
