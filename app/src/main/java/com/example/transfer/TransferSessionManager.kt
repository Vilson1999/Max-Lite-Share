package com.example.transfer

import android.content.Context
import com.example.model.FileItem
import com.example.model.TransferDirection
import com.example.model.TransferStats
import com.example.model.TransferStatus
import com.example.model.formatBytes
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
 * Process-scoped transfer coordinator so active sends/receives continue uninterrupted
 * in the background when the user switches directly to another app.
 */
object TransferSessionManager {

    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var engine: FileTransferEngine? = null
    private var transferJob: Job? = null
    private var lastNotificationUpdateAt = 0L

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

        startForegroundNotification(
            context = appContext,
            direction = TransferDirection.SEND,
            files = files,
            stats = _transferStats.value
        )

        transferJob?.cancel()
        transferJob = sessionScope.launch {
            transferEngine.sendFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                files = files,
                onTransferStarted = { initialFiles, initialStats ->
                    _transferFiles.value = initialFiles
                    _transferStats.value = initialStats
                    onConnectedStarted()
                    onTransferStartedUi?.invoke()
                    updateForegroundNotification(
                        context = appContext,
                        direction = TransferDirection.SEND,
                        files = initialFiles,
                        stats = initialStats,
                        force = true
                    )
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                    updateForegroundNotification(
                        context = appContext,
                        direction = TransferDirection.SEND,
                        files = updatedFiles,
                        stats = stats,
                        force = stats.overallProgress >= 1f
                    )
                },
                onComplete = { success, error ->
                    handleTransferComplete(appContext, success, error)
                }
            )
        }
    }

    fun startReceivingFiles(
        context: Context,
        isGroupOwner: Boolean,
        hostAddress: String,
        onConnectedStarted: () -> Unit = {}
    ) {
        if (_isTransferActive.value) return
        val appContext = context.applicationContext
        val transferEngine = getOrCreateEngine(appContext)

        _transferDirection.value = TransferDirection.RECEIVE
        _isTransferActive.value = true
        _isTransferComplete.value = false
        _transferError.value = null
        _transferFiles.value = emptyList()
        _transferStats.value = TransferStats()

        startForegroundNotification(
            context = appContext,
            direction = TransferDirection.RECEIVE,
            files = emptyList(),
            stats = TransferStats()
        )

        transferEngine.stopTransfer()
        transferJob?.cancel()
        transferJob = sessionScope.launch {
            transferEngine.receiveFiles(
                isGroupOwner = isGroupOwner,
                hostAddress = hostAddress,
                onTransferStarted = { initialFiles, initialStats ->
                    _transferFiles.value = initialFiles
                    _transferStats.value = initialStats
                    onConnectedStarted()
                    onTransferStartedUi?.invoke()
                    updateForegroundNotification(
                        context = appContext,
                        direction = TransferDirection.RECEIVE,
                        files = initialFiles,
                        stats = initialStats,
                        force = true
                    )
                },
                onProgress = { updatedFiles, stats ->
                    _transferFiles.value = updatedFiles
                    _transferStats.value = stats
                    updateForegroundNotification(
                        context = appContext,
                        direction = TransferDirection.RECEIVE,
                        files = updatedFiles,
                        stats = stats,
                        force = stats.overallProgress >= 1f
                    )
                },
                onComplete = { success, error ->
                    handleTransferComplete(appContext, success, error)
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

    fun cancelAllTransfers(context: Context) {
        engine?.stopTransfer()
        transferJob?.cancel()
        transferJob = null
        _isTransferActive.value = false
        TransferForegroundService.stop(context.applicationContext)
        _transferFiles.update { list ->
            list.map {
                if (it.status == TransferStatus.TRANSFERRING || it.status == TransferStatus.PENDING) {
                    it.copy(status = TransferStatus.CANCELLED)
                } else it
            }
        }
    }

    fun refreshNotification(context: Context) {
        if (!_isTransferActive.value && !TransferForegroundService.isRunning.value) return
        updateForegroundNotification(
            context = context.applicationContext,
            direction = _transferDirection.value,
            files = _transferFiles.value,
            stats = _transferStats.value,
            force = true
        )
    }

    private fun handleTransferComplete(
        appContext: Context,
        success: Boolean,
        error: String?
    ) {
        _isTransferActive.value = false
        _isTransferComplete.value = success
        TransferForegroundService.stop(appContext)
        if (isAppInBackground) {
            onTransferFinishedInBackground?.invoke()
        }
        if (!success && error != null && !error.contains("closed", ignoreCase = true)) {
            _transferError.value = error
        }
    }

    private data class NotificationPayload(
        val title: String,
        val content: String,
        val bigText: String,
        val subText: String,
        val progressPercent: Int,
        val indeterminate: Boolean
    )

    private fun buildNotificationPayload(
        direction: TransferDirection,
        files: List<FileItem>,
        stats: TransferStats
    ): NotificationPayload {
        val actionLabel = if (direction == TransferDirection.RECEIVE) "Receiving" else "Sending"
        val totalBytes = stats.totalBytes.takeIf { it > 0L } ?: files.sumOf { it.sizeBytes }
        val transferredBytes = stats.transferredBytes.coerceIn(0L, totalBytes.coerceAtLeast(0L))
        val percent = if (totalBytes > 0L) {
            (stats.overallProgress * 100f).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val indeterminate = totalBytes <= 0L

        val activeFile = files.firstOrNull { it.status == TransferStatus.TRANSFERRING }
            ?: files.firstOrNull { it.status == TransferStatus.PENDING }
            ?: files.lastOrNull()

        val folderPath = activeFile?.relativeFolder?.trim('/').orEmpty()
        val topFolder = folderPath.substringBefore('/').trim()
        val targetDisplayName = when {
            activeFile != null && topFolder.isNotEmpty() -> "$topFolder / ${activeFile.name}"
            activeFile != null -> activeFile.name
            else -> if (direction == TransferDirection.RECEIVE) "Waiting for files..." else "Preparing files..."
        }

        val completedCount = files.count { it.status == TransferStatus.COMPLETED }
        val totalCount = files.size
        val countSuffix = if (totalCount > 1) {
            val currentIdx = (completedCount + if (activeFile?.status == TransferStatus.TRANSFERRING) 1 else 0)
                .coerceIn(1, totalCount)
            " ($currentIdx/$totalCount)"
        } else {
            ""
        }

        val title = "$actionLabel: $targetDisplayName"
        val sizeText = if (totalBytes > 0L) {
            "${formatBytes(transferredBytes)} / ${formatBytes(totalBytes)}"
        } else {
            "Connecting..."
        }
        val content = "$sizeText • $percent%"
        val speedPart = if (stats.speedBytesPerSec > 0L) " • ${formatBytes(stats.speedBytesPerSec)}/s" else ""
        val bigText = buildString {
            if (folderPath.isNotEmpty()) {
                append("Folder: $folderPath\n")
            }
            if (activeFile != null) {
                append("File: ${activeFile.name}$countSuffix\n")
            }
            append("Progress: $sizeText ($percent%)$speedPart")
        }

        return NotificationPayload(
            title = title,
            content = content,
            bigText = bigText,
            subText = "$percent%",
            progressPercent = percent,
            indeterminate = indeterminate
        )
    }

    private fun startForegroundNotification(
        context: Context,
        direction: TransferDirection,
        files: List<FileItem>,
        stats: TransferStats
    ) {
        lastNotificationUpdateAt = System.currentTimeMillis()
        val payload = buildNotificationPayload(direction, files, stats)
        TransferForegroundService.start(
            context = context,
            direction = direction,
            title = payload.title,
            content = payload.content,
            bigText = payload.bigText,
            subText = payload.subText,
            progressPercent = payload.progressPercent,
            indeterminate = payload.indeterminate
        )
    }

    private fun updateForegroundNotification(
        context: Context,
        direction: TransferDirection,
        files: List<FileItem>,
        stats: TransferStats,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationUpdateAt < 500L) return
        lastNotificationUpdateAt = now
        val payload = buildNotificationPayload(direction, files, stats)
        TransferForegroundService.update(
            context = context,
            direction = direction,
            title = payload.title,
            content = payload.content,
            bigText = payload.bigText,
            subText = payload.subText,
            progressPercent = payload.progressPercent,
            indeterminate = payload.indeterminate
        )
    }
}
