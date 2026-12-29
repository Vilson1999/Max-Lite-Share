package com.example.lite.transfer

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import com.example.lite.model.FileItem
import com.example.lite.model.IncomingTransferRequest
import com.example.lite.model.TransferDirection
import com.example.lite.model.TransferStats
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object LiteTransferSessionManager {

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var activeEngine: FileTransferEngine? = null
    private var transferJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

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

    @Volatile
    var isAppInBackground: Boolean = false

    var onTransferStartedUi: (() -> Unit)? = null
    var onTransferFinishedInBackground: (() -> Unit)? = null

    fun setDirection(direction: TransferDirection) {
        _transferDirection.value = direction
    }

    fun clearError() {
        _transferError.value = null
    }

    fun setError(message: String?) {
        _transferError.value = message
    }

    fun prepareOutgoingSelection(items: List<FileItem>) {
        _transferDirection.value = TransferDirection.SEND
        _transferFiles.value = items
        _transferStats.value = TransferStats(totalBytes = items.sumOf { it.sizeBytes })
        _isTransferComplete.value = false
        _transferError.value = null
    }

    fun startSendingFiles(
        context: Context,
        isGroupOwner: Boolean,
        hostAddress: String,
        files: List<FileItem>,
        senderName: String = "Nearby device",
        onStarted: () -> Unit
    ) {
        val appContext = context.applicationContext
        val engine = resetEngine(appContext)
        _transferDirection.value = TransferDirection.SEND
        _transferFiles.value = files
        _transferStats.value = TransferStats(totalBytes = files.sumOf { it.sizeBytes })
        _isTransferComplete.value = false
        _isTransferActive.value = true
        _transferError.value = null

        acquireTransferLocks(appContext)
        onStarted()

        transferJob = sessionScope.launch {
            engine.sendFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                files = files,
                senderName = senderName,
                onTransferStarted = { startedFiles, stats ->
                    _transferFiles.value = startedFiles
                    _transferStats.value = stats
                    onTransferStartedUi?.invoke()
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                },
                onComplete = { success, errorMsg ->
                    pendingIncomingDecision?.complete(false)
                    pendingIncomingDecision = null
                    _incomingRequest.value = null
                    activeEngine = null
                    transferJob = null
                    _isTransferActive.value = false
                    _isTransferComplete.value = success
                    _transferError.value = errorMsg
                    releaseTransferLocks()
                    if (isAppInBackground) {
                        onTransferFinishedInBackground?.invoke()
                    }
                }
            )
        }
    }

    fun startReceivingFiles(
        context: Context,
        isGroupOwner: Boolean,
        hostAddress: String,
        autoAccept: Boolean = false,
        onStarted: () -> Unit
    ) {
        val appContext = context.applicationContext
        val engine = resetEngine(appContext)
        _transferDirection.value = TransferDirection.RECEIVE
        _transferFiles.value = emptyList()
        _transferStats.value = TransferStats()
        _isTransferComplete.value = false
        _isTransferActive.value = true
        _transferError.value = null
        _incomingRequest.value = null

        acquireTransferLocks(appContext)
        onStarted()

        transferJob = sessionScope.launch {
            engine.receiveFiles(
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
                onTransferStarted = { receivedFiles, stats ->
                    _transferFiles.value = receivedFiles
                    _transferStats.value = stats
                    onTransferStartedUi?.invoke()
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                },
                onComplete = { success, errorMsg ->
                    pendingIncomingDecision?.complete(false)
                    pendingIncomingDecision = null
                    _incomingRequest.value = null
                    activeEngine = null
                    transferJob = null
                    _isTransferActive.value = false
                    _isTransferComplete.value = success
                    _transferError.value = errorMsg
                    releaseTransferLocks()
                    if (isAppInBackground) {
                        onTransferFinishedInBackground?.invoke()
                    }
                }
            )
        }
    }

    fun cancelTransferringFile(fileId: String) {
        activeEngine?.cancelFile(fileId)
    }

    fun cancelAllTransfers(@Suppress("UNUSED_PARAMETER") context: Context) {
        pendingIncomingDecision?.complete(false)
        pendingIncomingDecision = null
        _incomingRequest.value = null
        transferJob?.cancel()
        transferJob = null
        activeEngine?.stopTransfer()
        activeEngine = null
        _isTransferActive.value = false
        _isTransferComplete.value = false
        releaseTransferLocks()
    }

    fun resetSessionState(context: Context) {
        cancelAllTransfers(context)
        _transferFiles.value = emptyList()
        _transferStats.value = TransferStats()
        _transferError.value = null
    }

    private fun resetEngine(appContext: Context): FileTransferEngine {
        transferJob?.cancel()
        transferJob = null
        activeEngine?.stopTransfer()
        return FileTransferEngine(appContext).also { activeEngine = it }
    }

    private fun acquireTransferLocks(context: Context) {
        try {
            if (wakeLock == null) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "MaxLite:TransferWakeLock"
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
                wifiLock = wm?.createWifiLock(mode, "MaxLite:TransferWifiLock")?.apply {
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
