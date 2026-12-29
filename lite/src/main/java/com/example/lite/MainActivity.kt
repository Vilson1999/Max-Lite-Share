package com.example.lite

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.lite.model.AppScreen
import com.example.lite.transfer.AppApkSharer
import com.example.lite.transfer.FileOpener
import com.example.lite.ui.components.KeepScreenOnEffect
import com.example.lite.ui.components.LiteDialog
import com.example.lite.ui.components.LiteText
import com.example.lite.ui.screens.HomeScreen
import com.example.lite.ui.screens.ProfileScreen
import com.example.lite.ui.screens.RadarScreen
import com.example.lite.ui.screens.ReceiveScreen
import com.example.lite.ui.screens.SplashScreen
import com.example.lite.ui.screens.TransferScreen
import com.example.lite.ui.theme.ClassicLiteTheme
import com.example.lite.ui.theme.LiteTheme
import com.example.lite.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val incomingSharedUris = MutableStateFlow<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                splashView.remove()
            }
        }
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }

        setContent {
            val darkTheme = isSystemInDarkTheme()
            val pendingSharedUris by incomingSharedUris.collectAsStateWithLifecycle()

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
                onDispose {}
            }

            ClassicLiteTheme(darkTheme = darkTheme) {
                MainAppContent(
                    viewModel = viewModel,
                    incomingSharedUris = pendingSharedUris,
                    onConsumeSharedUris = { incomingSharedUris.value = emptyList() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        val uris = extractSharedUris(intent)
        if (uris.isNotEmpty()) {
            incomingSharedUris.value = uris
            intent?.action = Intent.ACTION_MAIN
        }
    }
}

private enum class RequiredSetting {
    WIFI,
    BLUETOOTH,
    LOCATION
}

private enum class PermissionPromptMode {
    RATIONALE,
    SETTINGS
}

private fun getMissingRequiredSetting(context: Context): RequiredSetting? {
    val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    if (wifiManager?.isWifiEnabled == false) {
        return RequiredSetting.WIFI
    }

    val btManager = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val btAdapter = btManager?.adapter
    if (btAdapter != null && !btAdapter.isEnabled) {
        return RequiredSetting.BLUETOOTH
    }

    val locationManager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    val isLocationOn = locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: true
    if (!isLocationOn) {
        return RequiredSetting.LOCATION
    }

    return null
}

private fun createSettingIntent(context: Context, setting: RequiredSetting): Intent {
    return when (setting) {
        RequiredSetting.WIFI -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val panelIntent = Intent(Settings.Panel.ACTION_WIFI)
                if (panelIntent.resolveActivity(context.packageManager) != null) {
                    panelIntent
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }
        }
        RequiredSetting.BLUETOOTH -> {
            val canRequestEnable = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
            val enableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            if (canRequestEnable && enableIntent.resolveActivity(context.packageManager) != null) {
                enableIntent
            } else {
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            }
        }
        RequiredSetting.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }
}

private fun extractSharedUris(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) {
        return emptyList()
    }
    val result = LinkedHashSet<Uri>()

    when (intent.action) {
        Intent.ACTION_SEND -> {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                result.add(it)
            }
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                result.addAll(it)
            }
        }
    }

    intent.clipData?.let { clipData ->
        for (i in 0 until clipData.itemCount) {
            clipData.getItemAt(i).uri?.let { result.add(it) }
        }
    }

    return result.toList()
}

private fun getRequiredPermissions(): Array<String> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        else -> arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
}

private fun getMissingPermissionsToRequest(context: Context): Array<String> {
    return getRequiredPermissions().filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
}

private fun hasAllPermissions(context: Context): Boolean {
    return getMissingPermissionsToRequest(context).isEmpty()
}

@Composable
fun MainAppContent(
    viewModel: MainViewModel,
    incomingSharedUris: List<Uri> = emptyList(),
    onConsumeSharedUris: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var bannerMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(bannerMessage) {
        if (bannerMessage != null) {
            delay(3000L)
            bannerMessage = null
        }
    }

    val peers by viewModel.peers.collectAsStateWithLifecycle()
    val peerUserNames by viewModel.peerUserNames.collectAsStateWithLifecycle()
    val peerAvatars by viewModel.peerAvatars.collectAsStateWithLifecycle()
    val isScanning by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val selectedFiles by viewModel.selectedFiles.collectAsStateWithLifecycle()
    val transferFiles by viewModel.transferFiles.collectAsStateWithLifecycle()
    val transferStats by viewModel.transferStats.collectAsStateWithLifecycle()
    val transferDirection by viewModel.transferDirection.collectAsStateWithLifecycle()
    val isTransferActive by viewModel.isTransferActive.collectAsStateWithLifecycle()
    val isTransferComplete by viewModel.isTransferComplete.collectAsStateWithLifecycle()
    val transferError by viewModel.transferError.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val userAvatarIndex by viewModel.userAvatarIndex.collectAsStateWithLifecycle()
    val isProfileCompleted by viewModel.isProfileCompleted.collectAsStateWithLifecycle()
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val connectingDeviceAddress by viewModel.connectingDeviceAddress.collectAsStateWithLifecycle()
    val receiveLocationUri by viewModel.receiveLocationUri.collectAsStateWithLifecycle()
    val receiveLocationLabel by viewModel.receiveLocationLabel.collectAsStateWithLifecycle()
    val autoAcceptTransfers by viewModel.autoAcceptTransfers.collectAsStateWithLifecycle()
    val incomingRequest by viewModel.incomingRequest.collectAsStateWithLifecycle()

    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var awaitingExternalModal by remember { mutableStateOf(false) }
    var isSharingApp by remember { mutableStateOf(false) }
    var missingSetting by remember { mutableStateOf<RequiredSetting?>(null) }
    var permissionPromptMode by remember { mutableStateOf<PermissionPromptMode?>(null) }
    var dismissedSettingsOnScreen by remember { mutableStateOf<AppScreen?>(null) }
    var promptedPermissionsOnScreen by remember { mutableStateOf<AppScreen?>(null) }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val shouldShowSplash = showSplash &&
        incomingSharedUris.isEmpty() &&
        !isTransferActive &&
        !isTransferComplete

    LaunchedEffect(shouldShowSplash) {
        if (shouldShowSplash) {
            delay(1250L)
            showSplash = false
        } else {
            showSplash = false
        }
    }

    val isSharingOrReceiveScreen = currentScreen == AppScreen.RADAR ||
        currentScreen == AppScreen.RECEIVE

    val proceedWithChecks: (() -> Unit) -> Unit = remember(context) {
        { action ->
            val missing = getMissingRequiredSetting(context)
            if (missing == null) {
                missingSetting = null
                pendingAction = null
                action()
            } else {
                pendingAction = action
                missingSetting = missing
            }
        }
    }

    val recheckPendingSetting: () -> Unit = {
        val action = pendingAction
        val missing = getMissingRequiredSetting(context)
        if (action != null && hasAllPermissions(context) && permissionPromptMode == null) {
            if (missing == null) {
                missingSetting = null
                pendingAction = null
                action()
            } else {
                missingSetting = missing
            }
        } else if (isSharingOrReceiveScreen && hasAllPermissions(context)) {
            if (missing == null) {
                if (missingSetting != null) {
                    missingSetting = null
                    viewModel.restartDiscoveryIfNeeded()
                }
            } else if (dismissedSettingsOnScreen != currentScreen) {
                missingSetting = missing
            }
        }
    }

    val settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        awaitingExternalModal = false
        recheckPendingSetting()
    }

    fun launchRequiredSetting(setting: RequiredSetting) {
        awaitingExternalModal = true
        val primary = createSettingIntent(context, setting)
        val launched = try {
            settingsLauncher.launch(primary)
            true
        } catch (_: Exception) {
            false
        }
        if (!launched) {
            val fallbackAction = when (setting) {
                RequiredSetting.WIFI -> Settings.ACTION_WIFI_SETTINGS
                RequiredSetting.BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS
                RequiredSetting.LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            }
            val fallbackLaunched = try {
                settingsLauncher.launch(Intent(fallbackAction))
                true
            } catch (_: Exception) {
                false
            }
            if (!fallbackLaunched) {
                try {
                    settingsLauncher.launch(Intent(Settings.ACTION_SETTINGS))
                } catch (_: Exception) {
                    awaitingExternalModal = false
                }
            }
        }
    }

    val appPermissionSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        awaitingExternalModal = false
        val action = pendingAction
        if (hasAllPermissions(context)) {
            permissionPromptMode = null
            if (action != null) {
                proceedWithChecks(action)
            } else if (isSharingOrReceiveScreen) {
                recheckPendingSetting()
                viewModel.restartDiscoveryIfNeeded()
            }
        } else {
            pendingAction = null
            permissionPromptMode = null
            bannerMessage = "Permissions are required for file sharing"
        }
    }

    fun launchAppPermissionSettings() {
        awaitingExternalModal = true
        val detailsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        val launched = try {
            appPermissionSettingsLauncher.launch(detailsIntent)
            true
        } catch (_: Exception) {
            false
        }
        if (!launched) {
            try {
                appPermissionSettingsLauncher.launch(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                awaitingExternalModal = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        awaitingExternalModal = false
        val requiredGranted = hasAllPermissions(context)
        val action = pendingAction
        if (requiredGranted) {
            permissionPromptMode = null
            if (action != null) {
                proceedWithChecks(action)
            } else if (isSharingOrReceiveScreen) {
                recheckPendingSetting()
                viewModel.restartDiscoveryIfNeeded()
            }
        } else {
            val missingPerms = getMissingPermissionsToRequest(context)
            val activity = context as? Activity
            val canShowRationale = activity != null && missingPerms.any {
                ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
            }
            permissionPromptMode = if (canShowRationale) {
                PermissionPromptMode.RATIONALE
            } else {
                PermissionPromptMode.SETTINGS
            }
        }
    }

    val requestActionWithPermissionsAndSettings: (() -> Unit) -> Unit = { action ->
        if (hasAllPermissions(context)) {
            permissionPromptMode = null
            proceedWithChecks(action)
        } else {
            pendingAction = action
            val toRequest = getMissingPermissionsToRequest(context)
            if (toRequest.isNotEmpty()) {
                awaitingExternalModal = true
                permissionLauncher.launch(toRequest)
            } else {
                proceedWithChecks(action)
            }
        }
    }

    val systemFileBrowserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        awaitingExternalModal = false
        if (uris.isNotEmpty()) {
            requestActionWithPermissionsAndSettings {
                viewModel.onFilesPicked(context, uris)
            }
        }
    }

    LaunchedEffect(currentScreen) {
        dismissedSettingsOnScreen = null
        if (!isSharingOrReceiveScreen) {
            promptedPermissionsOnScreen = null
            if (pendingAction == null) {
                missingSetting = null
            }
            return@LaunchedEffect
        }

        if (!hasAllPermissions(context)) {
            if (promptedPermissionsOnScreen != currentScreen) {
                promptedPermissionsOnScreen = currentScreen
                val toRequest = getMissingPermissionsToRequest(context)
                if (toRequest.isNotEmpty()) {
                    awaitingExternalModal = true
                    permissionLauncher.launch(toRequest)
                }
            }
        } else {
            val missing = getMissingRequiredSetting(context)
            if (missing != null) {
                missingSetting = missing
            }
        }
    }

    val shouldWatchSystemToggles = isSharingOrReceiveScreen || missingSetting != null || pendingAction != null
    DisposableEffect(shouldWatchSystemToggles, currentScreen) {
        if (!shouldWatchSystemToggles) {
            onDispose {}
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    recheckPendingSetting()
                }
            }
            val filter = IntentFilter().apply {
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(LocationManager.MODE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            onDispose {
                try {
                    context.unregisterReceiver(receiver)
                } catch (_: Exception) {}
            }
        }
    }

    LaunchedEffect(incomingSharedUris) {
        if (incomingSharedUris.isNotEmpty()) {
            val urisToShare = incomingSharedUris.toList()
            onConsumeSharedUris()
            requestActionWithPermissionsAndSettings {
                viewModel.onFilesPicked(context, urisToShare)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    awaitingExternalModal = false
                    if (missingSetting != null || isSharingOrReceiveScreen ||
                        (pendingAction != null && hasAllPermissions(context) && permissionPromptMode == null)
                    ) {
                        recheckPendingSetting()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val activity = context as? Activity
                    val isConfigChange = activity?.isChangingConfigurations == true
                    if (!isConfigChange && !awaitingExternalModal) {
                        pendingAction = null
                        missingSetting = null
                        permissionPromptMode = null
                        viewModel.onAppBackgrounded()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(transferError) {
        transferError?.let { err ->
            if (err.isNotBlank() && !err.contains("closed", ignoreCase = true)) {
                bannerMessage = err
            }
        }
    }

    permissionPromptMode?.let { mode ->
        LiteDialog(
            title = if (mode == PermissionPromptMode.RATIONALE) {
                "PERMISSIONS REQUIRED"
            } else {
                "ENABLE APP PERMISSIONS"
            },
            message = if (mode == PermissionPromptMode.RATIONALE) {
                "Nearby Wi-Fi, Bluetooth, and Location permissions are required to find nearby devices and share or receive files."
            } else {
                "Required permissions were denied. Open App Settings to allow Nearby Devices and Location permissions."
            },
            confirmText = if (mode == PermissionPromptMode.RATIONALE) "ALLOW" else "OPEN SETTINGS",
            dismissText = "CANCEL",
            confirmTestTag = "permission_confirm_button",
            dismissTestTag = "permission_cancel_button",
            onConfirm = {
                permissionPromptMode = null
                if (mode == PermissionPromptMode.RATIONALE) {
                    val toRequest = getMissingPermissionsToRequest(context)
                    if (toRequest.isNotEmpty()) {
                        awaitingExternalModal = true
                        permissionLauncher.launch(toRequest)
                    } else {
                        pendingAction?.let { proceedWithChecks(it) }
                    }
                } else {
                    launchAppPermissionSettings()
                }
            },
            onDismiss = {
                permissionPromptMode = null
                pendingAction = null
            }
        )
    }

    missingSetting?.let { setting ->
        LiteDialog(
            title = when (setting) {
                RequiredSetting.WIFI -> "TURN ON WI-FI"
                RequiredSetting.BLUETOOTH -> "TURN ON BLUETOOTH"
                RequiredSetting.LOCATION -> "TURN ON LOCATION"
            },
            message = when (setting) {
                RequiredSetting.WIFI -> "Wi-Fi is required to discover nearby devices and share or receive files."
                RequiredSetting.BLUETOOTH -> "Bluetooth is required to detect nearby sharing and receiving devices."
                RequiredSetting.LOCATION -> "Location is required to scan and connect with nearby Wi-Fi Direct devices."
            },
            confirmText = "OPEN SETTINGS",
            dismissText = "CANCEL",
            onConfirm = {
                launchRequiredSetting(setting)
            },
            onDismiss = {
                missingSetting = null
                pendingAction = null
                if (isSharingOrReceiveScreen) {
                    dismissedSettingsOnScreen = currentScreen
                }
            }
        )
    }

    incomingRequest?.let { request ->
        val noun = if (request.fileCount == 1) "file" else "files"
        LiteDialog(
            title = "INCOMING TRANSFER",
            message = "${request.senderName} wants to send ${request.fileCount} $noun (${request.formattedTotal}).",
            confirmText = "ACCEPT",
            dismissText = "DECLINE",
            confirmTestTag = "accept_transfer_button",
            dismissTestTag = "decline_transfer_button",
            onConfirm = { viewModel.respondToIncomingRequest(true) },
            onDismiss = { viewModel.respondToIncomingRequest(false) }
        )
    }

    val colors = LiteTheme.colors

    Crossfade(
        targetState = shouldShowSplash,
        animationSpec = tween(durationMillis = 260),
        label = "lite_splash_transition",
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) { splashActive ->
        if (splashActive) {
            SplashScreen()
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                when (currentScreen) {
            AppScreen.PROFILE -> {
                if (isProfileCompleted) {
                    BackHandler {
                        viewModel.resetToHome()
                    }
                }
                ProfileScreen(
                    initialName = userName,
                    isFirstLaunch = !isProfileCompleted,
                    receiveLocationLabel = receiveLocationLabel,
                    hasCustomReceiveLocation = !receiveLocationUri.isNullOrBlank(),
                    autoAcceptTransfers = autoAcceptTransfers,
                    onAutoAcceptTransfersChange = { viewModel.updateAutoAcceptTransfers(it) },
                    onReceiveLocationSelected = { treeUri ->
                        viewModel.updateReceiveLocation(context, treeUri)
                    },
                    onExternalModalLaunch = { awaitingExternalModal = true },
                    onBackClick = if (isProfileCompleted) {
                        { viewModel.resetToHome() }
                    } else null,
                    onSaveProfile = { name, avatarIndex ->
                        viewModel.saveUserProfile(name, avatarIndex)
                    }
                )
            }

            AppScreen.HOME -> {
                HomeScreen(
                    userName = userName,
                    userAvatarIndex = userAvatarIndex,
                    isSharingApp = isSharingApp,
                    onProfileClick = { viewModel.openProfile() },
                    onShareAppClick = {
                        if (!isSharingApp) {
                            isSharingApp = true
                            awaitingExternalModal = true
                            scope.launch {
                                val result = AppApkSharer.shareAppApk(context)
                                isSharingApp = false
                                if (result.isFailure) {
                                    awaitingExternalModal = false
                                    bannerMessage = "Unable to share app APK"
                                }
                            }
                        }
                    },
                    onSendClick = {
                        awaitingExternalModal = true
                        systemFileBrowserLauncher.launch(arrayOf("*/*"))
                    },
                    onReceiveClick = {
                        requestActionWithPermissionsAndSettings {
                            viewModel.onReceiveClicked()
                        }
                    }
                )
            }

            AppScreen.RADAR -> {
                KeepScreenOnEffect()
                BackHandler {
                    viewModel.resetToHome()
                }
                RadarScreen(
                    peers = peers,
                    peerUserNames = peerUserNames,
                    peerAvatars = peerAvatars,
                    selectedFiles = selectedFiles,
                    isScanning = isScanning,
                    userName = userName,
                    userAvatarIndex = userAvatarIndex,
                    connectingDeviceAddress = connectingDeviceAddress,
                    onBackClick = { viewModel.resetToHome() },
                    onDeviceClick = { device -> viewModel.connectAndSend(device) }
                )
            }

            AppScreen.RECEIVE -> {
                KeepScreenOnEffect()
                BackHandler {
                    viewModel.resetToHome()
                }
                ReceiveScreen(
                    userName = userName,
                    userAvatarIndex = userAvatarIndex,
                    receiveLocationLabel = receiveLocationLabel,
                    onBackClick = { viewModel.resetToHome() }
                )
            }

            AppScreen.TRANSFER -> {
                if (isTransferActive && !isTransferComplete) {
                    KeepScreenOnEffect()
                }
                BackHandler {
                    if (isTransferComplete || !isTransferActive) {
                        viewModel.resetToHome()
                    } else {
                        viewModel.cancelAllTransfers()
                    }
                }
                TransferScreen(
                    files = transferFiles,
                    stats = transferStats,
                    direction = transferDirection,
                    isActive = isTransferActive,
                    isComplete = isTransferComplete,
                    onCancelFile = { fileId -> viewModel.cancelTransferringFile(fileId) },
                    onCancelAll = { viewModel.resetToHome() },
                    onDone = { viewModel.resetToHome() },
                    onOpenFile = { fileItem ->
                        val result = FileOpener.openFile(context, fileItem)
                        if (result.isFailure) {
                            val err = result.exceptionOrNull()
                            bannerMessage = if (err is android.content.ActivityNotFoundException) {
                                "No app found to open this file"
                            } else {
                                err?.message ?: "Unable to open this file"
                            }
                        }
                    },
                    onRetryFailed = {
                        requestActionWithPermissionsAndSettings {
                            viewModel.retryFailedTransfers()
                        }
                    }
                )
            }
        }

        bannerMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant)
                    .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                LiteText(
                    text = msg,
                    style = LiteTheme.typography.bodyMedium,
                    color = colors.onSurface
                )
            }
                }
            }
        }
    }
}
