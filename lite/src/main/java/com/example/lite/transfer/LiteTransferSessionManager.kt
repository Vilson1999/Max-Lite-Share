package com.example.lite.transfer

import android.content.Context
import com.example.lite.model.FileItem
import com.example.lite.model.TransferDirection
import com.example.lite.model.TransferStats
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

        LiteTransferService.start(appContext)
        onStarted()

        transferJob = sessionScope.launch {
            engine.sendFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                files = files,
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
                    _isTransferActive.value = false
                    _isTransferComplete.value = success
                    _transferError.value = errorMsg
                    LiteTransferService.stop(appContext)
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

        LiteTransferService.start(appContext)
        onStarted()

        transferJob = sessionScope.launch {
            engine.receiveFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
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
                    _isTransferActive.value = false
                    _isTransferComplete.value = success
                    _transferError.value = errorMsg
                    LiteTransferService.stop(appContext)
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

    fun cancelAllTransfers(context: Context) {
        val appContext = context.applicationContext
        transferJob?.cancel()
        transferJob = null
        activeEngine?.stopTransfer()
        activeEngine = null
        _isTransferActive.value = false
        _isTransferComplete.value = false
        LiteTransferService.stop(appContext)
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
}
