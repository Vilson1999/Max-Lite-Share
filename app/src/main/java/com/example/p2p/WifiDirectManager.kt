package com.example.p2p

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.MacAddress
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pDeviceList
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

class WifiDirectManager(private val context: Context) {

    companion object {
        private const val SERVICE_INSTANCE = "_maxshare"
        private const val SERVICE_TYPE = "_presence._tcp"
        private const val PEER_TTL_MS = 60_000L
    }

    private val manager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiver: BroadcastReceiver? = null

    private val _isWifiP2pEnabled = MutableStateFlow(false)
    val isWifiP2pEnabled: StateFlow<Boolean> = _isWifiP2pEnabled.asStateFlow()

    private val _peers = MutableStateFlow<List<WifiP2pDevice>>(emptyList())
    val peers: StateFlow<List<WifiP2pDevice>> = _peers.asStateFlow()

    private val _peerUserNames = MutableStateFlow<Map<String, String>>(emptyMap())
    val peerUserNames: StateFlow<Map<String, String>> = _peerUserNames.asStateFlow()

    private val _peerAvatars = MutableStateFlow<Map<String, Int>>(emptyMap())
    val peerAvatars: StateFlow<Map<String, Int>> = _peerAvatars.asStateFlow()

    private val _connectionInfo = MutableStateFlow<WifiP2pInfo?>(null)
    val connectionInfo: StateFlow<WifiP2pInfo?> = _connectionInfo.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val systemPeers = ConcurrentHashMap<String, WifiP2pDevice>()
    private val servicePeers = ConcurrentHashMap<String, WifiP2pDevice>()
    private val servicePeerNames = ConcurrentHashMap<String, String>()
    private val servicePeerAvatars = ConcurrentHashMap<String, Int>()
    private val servicePeerLastSeen = ConcurrentHashMap<String, Long>()
    @Volatile
    private var isActivelyListening = false

    init {
        initChannel()
        registerReceiver()
    }

    private fun initChannel() {
        channel = manager?.initialize(context, context.mainLooper) {
            channel = null
        }
    }

    private inline fun onCompleteListener(crossinline block: () -> Unit): WifiP2pManager.ActionListener {
        return object : WifiP2pManager.ActionListener {
            override fun onSuccess() = block()
            override fun onFailure(reason: Int) = block()
        }
    }

    private fun ensureChannel(): WifiP2pManager.Channel? {
        if (channel == null) {
            initChannel()
        }
        return channel
    }

    fun ensureRegistered() {
        ensureChannel()
        if (receiver == null) {
            registerReceiver()
        }
    }

    private fun pruneStaleServicePeers() {
        val cutoff = System.currentTimeMillis() - PEER_TTL_MS
        val stale = servicePeerLastSeen.entries.filter { it.value < cutoff }.map { it.key }
        for (addr in stale) {
            servicePeerLastSeen.remove(addr)
            servicePeers.remove(addr)
            servicePeerNames.remove(addr)
            servicePeerAvatars.remove(addr)
        }
    }

    private fun publishMergedPeers() {
        pruneStaleServicePeers()
        val merged = LinkedHashMap<String, WifiP2pDevice>()
        for ((addr, device) in systemPeers) {
            val friendlyName = servicePeerNames[addr]
            if (!friendlyName.isNullOrBlank() && friendlyName != device.deviceName) {
                merged[addr] = WifiP2pDevice(device).apply {
                    deviceName = friendlyName
                }
            } else {
                merged[addr] = device
            }
        }
        for ((addr, device) in servicePeers) {
            if (!merged.containsKey(addr)) {
                val friendlyName = servicePeerNames[addr]
                merged[addr] = if (!friendlyName.isNullOrBlank()) {
                    WifiP2pDevice(device).apply { deviceName = friendlyName }
                } else {
                    device
                }
            }
        }
        // Show peers advertising Max Share first; skip redundant StateFlow emissions to save CPU & recompositions
        val nextNames = HashMap(servicePeerNames)
        if (_peerUserNames.value != nextNames) {
            _peerUserNames.value = nextNames
        }
        val nextAvatars = HashMap(servicePeerAvatars)
        if (_peerAvatars.value != nextAvatars) {
            _peerAvatars.value = nextAvatars
        }
        val nextPeers = merged.values.sortedByDescending {
            servicePeerNames.containsKey(it.deviceAddress) || servicePeers.containsKey(it.deviceAddress)
        }
        val currentPeers = _peers.value
        val peersChanged = currentPeers.size != nextPeers.size ||
            currentPeers.indices.any { i ->
                val a = currentPeers[i]
                val b = nextPeers[i]
                a.deviceAddress != b.deviceAddress || a.deviceName != b.deviceName || a.status != b.status
            }
        if (peersChanged) {
            _peers.value = nextPeers
        }
    }

    private fun registerReceiver() {
        if (receiver != null) return
        val intentFilter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION)
        }

        receiver = object : BroadcastReceiver() {
            @Suppress("DEPRECATION")
            @SuppressLint("MissingPermission")
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                        _isWifiP2pEnabled.value = (state == WifiP2pManager.WIFI_P2P_STATE_ENABLED)
                    }

                    WifiP2pManager.WIFI_P2P_DISCOVERY_CHANGED_ACTION -> {
                        val state = intent.getIntExtra(WifiP2pManager.EXTRA_DISCOVERY_STATE, -1)
                        _isDiscovering.value = (state == WifiP2pManager.WIFI_P2P_DISCOVERY_STARTED)
                    }

                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                        val extraPeers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_P2P_DEVICE_LIST, WifiP2pDeviceList::class.java)
                        } else {
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_P2P_DEVICE_LIST)
                        }
                        if (extraPeers != null) {
                            systemPeers.clear()
                            extraPeers.deviceList.forEach { dev ->
                                systemPeers[dev.deviceAddress] = dev
                            }
                            publishMergedPeers()
                        }
                        requestPeers()
                    }

                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                        val p2pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO, WifiP2pInfo::class.java)
                        } else {
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO)
                        }

                        if (p2pInfo?.groupFormed == true && p2pInfo.groupOwnerAddress != null) {
                            _connectionInfo.value = p2pInfo
                            requestConnectionInfo()
                        } else if (p2pInfo?.groupFormed == true) {
                            requestConnectionInfo()
                        } else {
                            _connectionInfo.value = null
                        }
                    }
                }
            }
        }

        // RECEIVER_EXPORTED is required for system/APEX Wi-Fi P2P broadcasts across Android 13-17
        ContextCompat.registerReceiver(
            context,
            receiver,
            intentFilter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    @SuppressLint("MissingPermission")
    fun registerLocalReceiveService(
        userName: String,
        avatarIndex: Int = 0,
        onDone: (() -> Unit)? = null
    ) {
        val ch = ensureChannel() ?: run {
            onDone?.invoke()
            return
        }
        val safeName = userName.trim().ifEmpty { "Max Share User" }
        val record = mapOf(
            "name" to safeName,
            "avatar" to avatarIndex.coerceIn(0, 9).toString()
        )
        val info = WifiP2pDnsSdServiceInfo.newInstance(SERVICE_INSTANCE, SERVICE_TYPE, record)

        manager?.clearLocalServices(ch, onCompleteListener {
            manager.addLocalService(ch, info, onCompleteListener { onDone?.invoke() })
        })
    }

    @SuppressLint("MissingPermission")
    fun startReceiveListening(onSuccess: (() -> Unit)? = null, onFailure: ((Int) -> Unit)? = null) {
        val ch = ensureChannel() ?: run {
            onFailure?.invoke(WifiP2pManager.ERROR)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (isActivelyListening) {
                _isDiscovering.value = true
                onSuccess?.invoke()
                return
            }
            manager?.startListening(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    isActivelyListening = true
                    _isDiscovering.value = true
                    onSuccess?.invoke()
                }

                override fun onFailure(reason: Int) {
                    isActivelyListening = false
                    // Fallback to discoverPeers if vendor HAL rejects startListening
                    discoverPeers(onSuccess = onSuccess, onFailure = onFailure)
                }
            })
        } else {
            discoverPeers(onSuccess = onSuccess, onFailure = onFailure)
        }
    }

    @SuppressLint("MissingPermission")
    fun stopReceiveListening() {
        isActivelyListening = false
        val ch = channel ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager?.stopListening(ch, null)
        }
        manager?.clearLocalServices(ch, null)
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers(onSuccess: (() -> Unit)? = null, onFailure: ((Int) -> Unit)? = null) {
        val ch = ensureChannel() ?: run {
            onFailure?.invoke(WifiP2pManager.ERROR)
            return
        }
        _isDiscovering.value = true
        manager?.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                _isDiscovering.value = true
                requestPeers()
                onSuccess?.invoke()
            }

            override fun onFailure(reason: Int) {
                _isDiscovering.value = false
                onFailure?.invoke(reason)
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun discoverMiniShareServices() {
        val ch = ensureChannel() ?: return
        val txtListener = WifiP2pManager.DnsSdTxtRecordListener { _, record, device ->
            val name = record["name"]?.trim()
            val avatar = record["avatar"]?.toIntOrNull()?.coerceIn(0, 9)
            var updated = false
            if (!name.isNullOrBlank()) {
                servicePeerNames[device.deviceAddress] = name
                updated = true
            }
            if (avatar != null) {
                servicePeerAvatars[device.deviceAddress] = avatar
                updated = true
            }
            if (updated) {
                servicePeers[device.deviceAddress] = device
                servicePeerLastSeen[device.deviceAddress] = System.currentTimeMillis()
                publishMergedPeers()
            }
        }
        val servListener = WifiP2pManager.DnsSdServiceResponseListener { instanceName, _, resourceType ->
            if (instanceName.equals(SERVICE_INSTANCE, ignoreCase = true)) {
                servicePeers[resourceType.deviceAddress] = resourceType
                servicePeerLastSeen[resourceType.deviceAddress] = System.currentTimeMillis()
                publishMergedPeers()
            }
        }
        manager?.setDnsSdResponseListeners(ch, servListener, txtListener)

        val request = WifiP2pDnsSdServiceRequest.newInstance()
        manager?.clearServiceRequests(ch, onCompleteListener {
            manager.addServiceRequest(ch, request, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    manager.discoverServices(ch, null)
                }

                override fun onFailure(reason: Int) {}
            })
        })
    }

    fun stopDiscovery() {
        val ch = channel ?: return
        manager?.stopPeerDiscovery(ch, onCompleteListener { _isDiscovering.value = false })
        manager?.clearServiceRequests(ch, null)
    }

    @SuppressLint("MissingPermission")
    fun requestPeers() {
        val ch = ensureChannel() ?: return
        manager?.requestPeers(ch) { peersList: WifiP2pDeviceList? ->
            val list = peersList?.deviceList?.toList() ?: emptyList()
            systemPeers.clear()
            list.forEach { dev ->
                systemPeers[dev.deviceAddress] = dev
            }
            publishMergedPeers()
        }
    }

    fun is5GhzSupported(): Boolean {
        val wifiManager =
            context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return wifiManager?.is5GHzBandSupported == true
    }

    private fun buildPeerConnectConfig(
        address: String,
        groupOwnerIntent: Int,
        preferredBand: Int
    ): WifiP2pConfig {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            preferredBand != WifiP2pConfig.GROUP_OWNER_BAND_AUTO
        ) {
            try {
                val config = WifiP2pConfig.Builder()
                    .setDeviceAddress(MacAddress.fromString(address))
                    .setGroupOperatingBand(preferredBand)
                    .build()
                config.wps.setup = WpsInfo.PBC
                config.groupOwnerIntent = groupOwnerIntent
                return config
            } catch (_: Throwable) {
                // Fallback to standard WifiP2pConfig if OEM/API 29 rejects address-only Builder
            }
        }
        return WifiP2pConfig().apply {
            deviceAddress = address
            wps.setup = WpsInfo.PBC
            this.groupOwnerIntent = groupOwnerIntent
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(
        device: WifiP2pDevice,
        groupOwnerIntent: Int = 0,
        preferredBand: Int = WifiP2pConfig.GROUP_OWNER_BAND_AUTO,
        onSuccess: (() -> Unit)? = null,
        onFailure: ((Int) -> Unit)? = null
    ) {
        val ch = ensureChannel() ?: run {
            onFailure?.invoke(WifiP2pManager.ERROR)
            return
        }
        val config = buildPeerConnectConfig(
            address = device.deviceAddress,
            groupOwnerIntent = groupOwnerIntent,
            preferredBand = preferredBand
        )

        manager?.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                onSuccess?.invoke()
            }

            override fun onFailure(reason: Int) {
                onFailure?.invoke(reason)
            }
        })
    }

    fun cancelConnect(onComplete: (() -> Unit)? = null) {
        val ch = channel ?: run {
            onComplete?.invoke()
            return
        }
        manager?.cancelConnect(ch, onCompleteListener { onComplete?.invoke() })
    }

    fun requestConnectionInfo(onReady: ((WifiP2pInfo) -> Unit)? = null) {
        val ch = ensureChannel() ?: return
        manager?.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
            if (info != null && info.groupFormed) {
                _connectionInfo.value = info
                onReady?.invoke(info)
            }
        }
    }

    fun resetConnectionState() {
        isActivelyListening = false
        _connectionInfo.value = null
        systemPeers.clear()
        servicePeers.clear()
        servicePeerNames.clear()
        servicePeerAvatars.clear()
        servicePeerLastSeen.clear()
        _peerUserNames.value = emptyMap()
        _peerAvatars.value = emptyMap()
        _peers.value = emptyList()
    }

    @SuppressLint("MissingPermission")
    fun prepareCleanSession(onReady: () -> Unit) {
        resetConnectionState()
        val ch = ensureChannel() ?: run {
            onReady()
            return
        }
        manager?.cancelConnect(ch, onCompleteListener { clearStaleGroupIfAny(ch, onReady) }) ?: onReady()
    }

    @SuppressLint("MissingPermission")
    private fun clearStaleGroupIfAny(ch: WifiP2pManager.Channel, onReady: () -> Unit) {
        manager?.requestConnectionInfo(ch) { info ->
            if (info?.groupFormed == true) {
                manager.removeGroup(ch, onCompleteListener(onReady))
            } else {
                onReady()
            }
        } ?: onReady()
    }

    fun disconnect() {
        isActivelyListening = false
        _connectionInfo.value = null
        val ch = channel ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager?.stopListening(ch, null)
        }
        manager?.clearLocalServices(ch, null)
        manager?.clearServiceRequests(ch, null)
        manager?.cancelConnect(ch, null)
        manager?.removeGroup(ch, onCompleteListener {
            _connectionInfo.value = null
        })
    }

    fun unregister() {
        try {
            receiver?.let { context.unregisterReceiver(it) }
        } catch (_: Exception) {
        }
        receiver = null
    }
}
