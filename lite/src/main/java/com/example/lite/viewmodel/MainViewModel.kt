package com.example.lite.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.lite.model.AppScreen
import com.example.lite.model.FileItem
import com.example.lite.model.TransferDirection
import com.example.lite.model.TransferStats
import com.example.lite.model.TransferStatus
import com.example.lite.p2p.BluetoothDiscoveryHelper
import com.example.lite.p2p.WifiDirectManager
import com.example.lite.transfer.LiteTransferSessionManager
import com.example.lite.ui.components.UserAvatarCatalog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val wifiDirectManager = WifiDirectManager(application)
    private val bluetoothDiscoveryHelper = BluetoothDiscoveryHelper(application)

    private val prefs = application.getSharedPreferences("user_prefs_lite", Context.MODE_PRIVATE)
    private val _isProfileCompleted = MutableStateFlow(
        prefs.getBoolean("profile_completed", false)
    )
    val isProfileCompleted: StateFlow<Boolean> = _isProfileCompleted.asStateFlow()

    private val _currentScreen = MutableStateFlow(
        when {
            !_isProfileCompleted.value -> AppScreen.PROFILE
            LiteTransferSessionManager.isTransferActive.value ||
                LiteTransferSessionManager.isTransferComplete.value -> AppScreen.TRANSFER
            else -> AppScreen.HOME
        }
    )
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedFiles = MutableStateFlow<List<FileItem>>(emptyList())
    val selectedFiles: StateFlow<List<FileItem>> = _selectedFiles.asStateFlow()

    val transferFiles: StateFlow<List<FileItem>> = LiteTransferSessionManager.transferFiles
    val transferStats: StateFlow<TransferStats> = LiteTransferSessionManager.transferStats
    val transferDirection: StateFlow<TransferDirection> = LiteTransferSessionManager.transferDirection
    val isTransferActive: StateFlow<Boolean> = LiteTransferSessionManager.isTransferActive
    val isTransferComplete: StateFlow<Boolean> = LiteTransferSessionManager.isTransferComplete
    val transferError: StateFlow<String?> = LiteTransferSessionManager.transferError
    val incomingRequest = LiteTransferSessionManager.incomingRequest

    fun respondToIncomingRequest(accepted: Boolean) {
        LiteTransferSessionManager.respondToIncomingRequest(accepted)
    }

    private val _connectingDeviceAddress = MutableStateFlow<String?>(null)
    val connectingDeviceAddress: StateFlow<String?> = _connectingDeviceAddress.asStateFlow()

    private var discoveryJob: Job? = null
    private var connectTimeoutJob: Job? = null

    val peers = wifiDirectManager.peers
    val peerUserNames = wifiDirectManager.peerUserNames
    val peerAvatars = wifiDirectManager.peerAvatars
    val isDiscovering = wifiDirectManager.isDiscovering

    private fun getDeviceModelName(): String {
        return android.os.Build.MODEL?.trim()?.takeIf { it.isNotBlank() } ?: "Android Device"
    }

    private val _userName = MutableStateFlow(getDeviceModelName())
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _userAvatarIndex = MutableStateFlow(UserAvatarCatalog.DEFAULT_AVATAR_INDEX)
    val userAvatarIndex: StateFlow<Int> = _userAvatarIndex.asStateFlow()

    private val _receiveLocationUri = MutableStateFlow(
        prefs.getString("receive_tree_uri", null)?.takeIf { it.isNotBlank() }
    )
    val receiveLocationUri: StateFlow<String?> = _receiveLocationUri.asStateFlow()

    private val _receiveLocationLabel = MutableStateFlow(
        prefs.getString("receive_location_label", null)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_RECEIVE_LOCATION_LABEL
    )
    val receiveLocationLabel: StateFlow<String> = _receiveLocationLabel.asStateFlow()

    private val _autoAcceptTransfers = MutableStateFlow(
        prefs.getBoolean("auto_accept_transfers", false)
    )
    val autoAcceptTransfers: StateFlow<Boolean> = _autoAcceptTransfers.asStateFlow()

    fun updateAutoAcceptTransfers(enabled: Boolean) {
        _autoAcceptTransfers.value = enabled
        prefs.edit().putBoolean("auto_accept_transfers", enabled).apply()
    }

    companion object {
        const val DEFAULT_RECEIVE_LOCATION_LABEL = "Downloads/Max Lite"
    }

    init {
        LiteTransferSessionManager.onTransferStartedUi = {
            _connectingDeviceAddress.value = null
            _currentScreen.value = AppScreen.TRANSFER
        }
        LiteTransferSessionManager.onTransferFinishedInBackground = {
            _connectingDeviceAddress.value = null
            stopBackgroundActivity()
        }

        viewModelScope.launch {
            wifiDirectManager.connectionInfo.collect { info ->
                if (info != null && info.groupFormed) {
                    val host = info.groupOwnerAddress?.hostAddress ?: "192.168.49.1"
                    val isGo = info.isGroupOwner
                    when (_currentScreen.value) {
                        AppScreen.RADAR -> {
                            if (_selectedFiles.value.isNotEmpty() && !LiteTransferSessionManager.isTransferActive.value) {
                                connectTimeoutJob?.cancel()
                                stopDiscoveryLoop()
                                wifiDirectManager.stopDiscovery()
                                startSendingFiles(isGroupOwner = isGo, hostAddress = host)
                            }
                        }
                        AppScreen.RECEIVE -> {
                            if (!LiteTransferSessionManager.isTransferActive.value) {
                                stopDiscoveryLoop()
                                wifiDirectManager.stopDiscovery()
                                wifiDirectManager.stopReceiveListening()
                                startReceivingFiles(isGroupOwner = isGo, hostAddress = host)
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun openProfile() {
        LiteTransferSessionManager.clearError()
        _currentScreen.value = AppScreen.PROFILE
    }

    fun updateReceiveLocation(context: Context, treeUri: Uri?) {
        if (treeUri == null) {
            _receiveLocationUri.value = null
            _receiveLocationLabel.value = DEFAULT_RECEIVE_LOCATION_LABEL
            prefs.edit()
                .remove("receive_tree_uri")
                .remove("receive_location_label")
                .apply()
            return
        }

        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {}
        }

        val resolvedLabel = resolveFolderDisplayLabel(context, treeUri)
        val uriString = treeUri.toString()
        _receiveLocationUri.value = uriString
        _receiveLocationLabel.value = resolvedLabel
        prefs.edit()
            .putString("receive_tree_uri", uriString)
            .putString("receive_location_label", resolvedLabel)
            .apply()
    }

    private fun resolveFolderDisplayLabel(context: Context, treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            var displayName: String? = null
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    displayName = c.getString(0)?.trim()?.takeIf { it.isNotBlank() }
                }
            }
            val volumePrefix = when {
                docId.startsWith("primary:", ignoreCase = true) -> "Internal"
                docId.contains(':') -> "External"
                else -> ""
            }
            val rawPath = docId.substringAfter(':', docId).trim('/').ifBlank { displayName ?: "Selected Folder" }
            val cleanName = displayName ?: rawPath.substringAfterLast('/')
            if (volumePrefix.isNotEmpty() && !rawPath.equals(cleanName, ignoreCase = true)) {
                "$volumePrefix / $rawPath"
            } else if (volumePrefix.isNotEmpty()) {
                "$volumePrefix / $cleanName"
            } else {
                cleanName
            }
        } catch (_: Exception) {
            "Custom Folder"
        }
    }

    fun saveUserProfile(
        @Suppress("UNUSED_PARAMETER") name: String,
        @Suppress("UNUSED_PARAMETER") avatarIndex: Int
    ) {
        val deviceName = getDeviceModelName()
        val defaultAvatar = UserAvatarCatalog.DEFAULT_AVATAR_INDEX
        _userName.value = deviceName
        _userAvatarIndex.value = defaultAvatar
        _isProfileCompleted.value = true
        prefs.edit()
            .putString("user_name", deviceName)
            .putInt("user_avatar_index", defaultAvatar)
            .putBoolean("profile_completed", true)
            .apply()
        _currentScreen.value = AppScreen.HOME
    }

    fun onFilesPicked(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        val items = uris.mapNotNull { uri -> extractFileItem(context, uri) }
        onFileItemsPicked(items)
    }

    private fun onFileItemsPicked(items: List<FileItem>) {
        if (items.isNotEmpty()) {
            connectTimeoutJob?.cancel()
            stopDiscoveryLoop()
            cancelAllTransfers()
            _connectingDeviceAddress.value = null
            _selectedFiles.value = items
            LiteTransferSessionManager.prepareOutgoingSelection(items)
            _currentScreen.value = AppScreen.RADAR
            wifiDirectManager.prepareCleanSession {
                if (_currentScreen.value == AppScreen.RADAR) {
                    startDiscoveryLoop()
                }
            }
        }
    }

    private fun extractFileItem(context: Context, uri: Uri): FileItem? {
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L
        val mime = context.contentResolver.getType(uri) ?: "*/*"

        if (uri.scheme == ContentResolver.SCHEME_FILE) {
            uri.path?.let { path ->
                val file = File(path)
                if (file.name.isNotBlank()) name = file.name
                if (file.exists()) size = file.length()
            }
        } else {
            try {
                val cursor: Cursor? = context.contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex != -1) name = it.getString(nameIndex) ?: name
                        if (sizeIndex != -1) size = it.getLong(sizeIndex)
                    }
                }
            } catch (e: Exception) {
                Log.e("LiteViewModel", "Error query URI", e)
            }
        }

        if (size <= 0) {
            try {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) size = afd.length
                }
            } catch (_: Exception) {}
        }
        if (size <= 0) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    size = stream.available().toLong()
                }
            } catch (_: Exception) {}
        }

        return FileItem(
            id = UUID.randomUUID().toString(),
            name = name,
            sizeBytes = size,
            uriString = uri.toString(),
            mimeType = mime,
            status = TransferStatus.PENDING
        )
    }

    private fun startDiscoveryLoop() {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            var firstRun = true
            var lastPeerDiscoveryAt = 0L
            var lastServiceDiscoveryAt = 0L
            var serviceWindowUntil = 0L
            while (isActive &&
                !LiteTransferSessionManager.isTransferActive.value &&
                (_currentScreen.value == AppScreen.RADAR || _currentScreen.value == AppScreen.RECEIVE)
            ) {
                val isReceive = _currentScreen.value == AppScreen.RECEIVE
                val isRadar = _currentScreen.value == AppScreen.RADAR
                val now = System.currentTimeMillis()

                if (isReceive && firstRun) {
                    firstRun = false
                    lastPeerDiscoveryAt = now
                    bluetoothDiscoveryHelper.startAdvertising()
                    wifiDirectManager.registerLocalReceiveService(_userName.value, _userAvatarIndex.value) {
                        wifiDirectManager.startReceiveListening(
                            onFailure = { reason ->
                                if (reason == WifiP2pManager.P2P_UNSUPPORTED) {
                                    LiteTransferSessionManager.setError("Wi-Fi Direct not supported")
                                }
                            }
                        )
                    }
                } else if (isRadar && _connectingDeviceAddress.value == null) {
                    if (firstRun) {
                        bluetoothDiscoveryHelper.startScanning {
                            wifiDirectManager.requestPeers()
                        }
                    }
                    val needsPeerRefresh = firstRun ||
                        (!wifiDirectManager.isDiscovering.value && now >= serviceWindowUntil) ||
                        (now - lastPeerDiscoveryAt >= 25000L && now >= serviceWindowUntil)

                    if (needsPeerRefresh) {
                        firstRun = false
                        lastPeerDiscoveryAt = now
                        lastServiceDiscoveryAt = 0L
                        wifiDirectManager.discoverPeers(
                            onFailure = { reason ->
                                if (reason == WifiP2pManager.P2P_UNSUPPORTED) {
                                    LiteTransferSessionManager.setError("Wi-Fi Direct not supported")
                                }
                            }
                        )
                    } else if (now - lastServiceDiscoveryAt >= 8000L) {
                        lastServiceDiscoveryAt = now
                        serviceWindowUntil = now + 3500L
                        wifiDirectManager.discoverMiniShareServices()
                    }
                } else if (isReceive) {
                    val needsReceiveRefresh = !wifiDirectManager.isDiscovering.value ||
                        (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU &&
                            now - lastPeerDiscoveryAt >= 25000L)
                    if (needsReceiveRefresh) {
                        lastPeerDiscoveryAt = now
                        wifiDirectManager.startReceiveListening()
                    }
                }

                if (_connectingDeviceAddress.value != null || isReceive) {
                    wifiDirectManager.requestConnectionInfo()
                }
                delay(if (_connectingDeviceAddress.value != null) 1800L else 3000L)
            }
        }
    }

    private fun stopDiscoveryLoop() {
        discoveryJob?.cancel()
        discoveryJob = null
        bluetoothDiscoveryHelper.stopAll()
    }

    fun restartDiscoveryIfNeeded() {
        val screen = _currentScreen.value
        if ((screen == AppScreen.RADAR || screen == AppScreen.RECEIVE) &&
            !LiteTransferSessionManager.isTransferActive.value &&
            _connectingDeviceAddress.value == null
        ) {
            wifiDirectManager.ensureRegistered()
            stopDiscoveryLoop()
            wifiDirectManager.prepareCleanSession {
                if (_currentScreen.value == screen && !LiteTransferSessionManager.isTransferActive.value) {
                    startDiscoveryLoop()
                }
            }
        }
    }

    fun onReceiveClicked() {
        _connectingDeviceAddress.value = null
        LiteTransferSessionManager.clearError()
        LiteTransferSessionManager.setDirection(TransferDirection.RECEIVE)
        _currentScreen.value = AppScreen.RECEIVE
        wifiDirectManager.prepareCleanSession {
            if (_currentScreen.value == AppScreen.RECEIVE) {
                startDiscoveryLoop()
            }
        }
    }

    fun connectAndSend(device: WifiP2pDevice) {
        if (_connectingDeviceAddress.value == device.deviceAddress) return
        _connectingDeviceAddress.value = device.deviceAddress
        LiteTransferSessionManager.clearError()

        if (device.status == WifiP2pDevice.CONNECTED) {
            connectTimeoutJob?.cancel()
            connectTimeoutJob = viewModelScope.launch {
                delay(20_000L)
                if (_connectingDeviceAddress.value == device.deviceAddress &&
                    _currentScreen.value == AppScreen.RADAR &&
                    !LiteTransferSessionManager.isTransferActive.value
                ) {
                    _connectingDeviceAddress.value = null
                    wifiDirectManager.cancelConnect()
                }
            }
            wifiDirectManager.requestConnectionInfo { info ->
                if (info.groupFormed && _currentScreen.value == AppScreen.RADAR && !LiteTransferSessionManager.isTransferActive.value) {
                    stopDiscoveryLoop()
                    wifiDirectManager.stopDiscovery()
                    val host = info.groupOwnerAddress?.hostAddress ?: "192.168.49.1"
                    startSendingFiles(isGroupOwner = info.isGroupOwner, hostAddress = host)
                }
            }
            return
        }

        val try5GhzFirst = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && wifiDirectManager.is5GhzSupported()
        val fallenBackTo24Ghz = AtomicBoolean(false)

        fun isAttemptStillValid(): Boolean =
            _connectingDeviceAddress.value == device.deviceAddress &&
                _currentScreen.value == AppScreen.RADAR &&
                !LiteTransferSessionManager.isTransferActive.value

        fun scheduleTimeout(durationMs: Long, onTimeout: () -> Unit) {
            connectTimeoutJob?.cancel()
            connectTimeoutJob = viewModelScope.launch {
                delay(durationMs)
                if (isAttemptStillValid()) {
                    onTimeout()
                }
            }
        }

        lateinit var attemptConnect: (Int) -> Unit

        fun fallbackTo24Ghz() {
            if (!fallenBackTo24Ghz.compareAndSet(false, true)) return
            scheduleTimeout(15_000L) {
                _connectingDeviceAddress.value = null
                wifiDirectManager.cancelConnect()
            }
            wifiDirectManager.cancelConnect {
                viewModelScope.launch {
                    delay(450L)
                    if (isAttemptStillValid()) {
                        attemptConnect(WifiP2pConfig.GROUP_OWNER_BAND_2GHZ)
                    }
                }
            }
        }

        attemptConnect = { preferredBand ->
            wifiDirectManager.connectToDevice(
                device = device,
                groupOwnerIntent = 0,
                preferredBand = preferredBand,
                onFailure = { reason ->
                    if (!isAttemptStillValid()) return@connectToDevice
                    if (preferredBand == WifiP2pConfig.GROUP_OWNER_BAND_5GHZ) {
                        fallbackTo24Ghz()
                    } else if (reason == WifiP2pManager.BUSY || reason == WifiP2pManager.ERROR) {
                        wifiDirectManager.cancelConnect {
                            viewModelScope.launch {
                                delay(700L)
                                if (isAttemptStillValid()) {
                                    wifiDirectManager.connectToDevice(
                                        device = device,
                                        groupOwnerIntent = 0,
                                        preferredBand = WifiP2pConfig.GROUP_OWNER_BAND_2GHZ,
                                        onFailure = { retryReason ->
                                            connectTimeoutJob?.cancel()
                                            _connectingDeviceAddress.value = null
                                            LiteTransferSessionManager.setError("Connect failed (${reasonText(retryReason)})")
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        connectTimeoutJob?.cancel()
                        _connectingDeviceAddress.value = null
                        LiteTransferSessionManager.setError("Connect failed (${reasonText(reason)})")
                    }
                }
            )
        }

        if (try5GhzFirst) {
            scheduleTimeout(10_000L) {
                fallbackTo24Ghz()
            }
        } else {
            scheduleTimeout(20_000L) {
                _connectingDeviceAddress.value = null
                wifiDirectManager.cancelConnect()
            }
        }

        val initialBand = if (try5GhzFirst) {
            WifiP2pConfig.GROUP_OWNER_BAND_5GHZ
        } else {
            WifiP2pConfig.GROUP_OWNER_BAND_2GHZ
        }

        if (device.status == WifiP2pDevice.INVITED) {
            wifiDirectManager.cancelConnect {
                viewModelScope.launch {
                    delay(500L)
                    if (isAttemptStillValid()) {
                        attemptConnect(initialBand)
                    }
                }
            }
        } else {
            attemptConnect(initialBand)
        }
    }

    private fun reasonText(reason: Int): String = when (reason) {
        WifiP2pManager.BUSY -> "Busy"
        WifiP2pManager.P2P_UNSUPPORTED -> "Unsupported"
        else -> "Error"
    }

    private fun startSendingFiles(isGroupOwner: Boolean, hostAddress: String) {
        LiteTransferSessionManager.startSendingFiles(
            context = getApplication(),
            isGroupOwner = isGroupOwner,
            hostAddress = hostAddress,
            files = _selectedFiles.value,
            senderName = _userName.value
        ) {
            _connectingDeviceAddress.value = null
            _currentScreen.value = AppScreen.TRANSFER
        }
    }

    private fun startReceivingFiles(isGroupOwner: Boolean, hostAddress: String) {
        LiteTransferSessionManager.startReceivingFiles(
            context = getApplication(),
            isGroupOwner = isGroupOwner,
            hostAddress = hostAddress,
            autoAccept = _autoAcceptTransfers.value
        ) {
            _currentScreen.value = AppScreen.TRANSFER
        }
    }

    fun retryFailedTransfers() {
        val failed = transferFiles.value
            .filter {
                (it.status == TransferStatus.FAILED || it.status == TransferStatus.CANCELLED) &&
                    !it.uriString.isNullOrBlank()
            }
            .map {
                it.copy(
                    transferredBytes = 0L,
                    status = TransferStatus.PENDING,
                    errorNote = null
                )
            }
        if (failed.isNotEmpty()) {
            onFileItemsPicked(failed)
        }
    }

    fun cancelTransferringFile(fileId: String) {
        LiteTransferSessionManager.cancelTransferringFile(fileId)
    }

    fun cancelAllTransfers() {
        LiteTransferSessionManager.cancelAllTransfers(getApplication())
        if (LiteTransferSessionManager.isAppInBackground) {
            stopBackgroundActivity()
        }
    }

    fun onAppForegrounded() {
        LiteTransferSessionManager.isAppInBackground = false
        if (LiteTransferSessionManager.isTransferActive.value) {
            _currentScreen.value = AppScreen.TRANSFER
        }
        wifiDirectManager.ensureRegistered()
    }

    fun onAppBackgrounded() {
        LiteTransferSessionManager.isAppInBackground = true
        if (LiteTransferSessionManager.isTransferActive.value) {
            return
        }
        resetToHome()
        wifiDirectManager.unregister()
    }

    private fun stopBackgroundActivity() {
        connectTimeoutJob?.cancel()
        stopDiscoveryLoop()
        wifiDirectManager.stopDiscovery()
        wifiDirectManager.disconnect()
        wifiDirectManager.unregister()
    }

    fun resetToHome() {
        connectTimeoutJob?.cancel()
        stopDiscoveryLoop()
        LiteTransferSessionManager.resetSessionState(getApplication())
        wifiDirectManager.stopDiscovery()
        wifiDirectManager.disconnect()
        _connectingDeviceAddress.value = null
        _selectedFiles.value = emptyList()
        _currentScreen.value = if (_isProfileCompleted.value) AppScreen.HOME else AppScreen.PROFILE
    }

    override fun onCleared() {
        super.onCleared()
        LiteTransferSessionManager.onTransferStartedUi = null
        LiteTransferSessionManager.onTransferFinishedInBackground = null
        stopDiscoveryLoop()
        if (!LiteTransferSessionManager.isTransferActive.value) {
            wifiDirectManager.unregister()
        }
    }
}
