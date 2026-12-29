package com.example

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.cache.TempFileCacheManager
import com.example.model.AppScreen
import com.example.model.AppThemeMode
import com.example.picker.DeviceMediaScanner
import com.example.picker.PickerThumbnailCache
import com.example.ui.screens.FilePickerScreen
import com.example.ui.screens.getMediaScanPermissions
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.ReceiveScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TransferScreen
import com.example.transfer.AppApkSharer
import com.example.transfer.FileOpener
import com.example.ui.components.KeepScreenOnEffect
import com.example.ui.theme.AppTheme
import com.example.viewmodel.MainViewModel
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
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val useMaterialUi by viewModel.useMaterialUi.collectAsStateWithLifecycle()
            val useMaterialIcons by viewModel.useMaterialIcons.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                AppThemeMode.DEFAULT -> systemDark
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }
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

            AppTheme(
                darkTheme = darkTheme,
                useMaterialUi = useMaterialUi,
                useMaterialIcons = useMaterialIcons
            ) {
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

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            PickerThumbnailCache.clearMemoryCache()
            if (!viewModel.isTransferActive.value && level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                TempFileCacheManager.closeSessionAsync(applicationContext)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        PickerThumbnailCache.clearMemoryCache()
        if (!viewModel.isTransferActive.value) {
            TempFileCacheManager.closeSessionAsync(applicationContext)
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            PickerThumbnailCache.clearMemoryCache()
            if (!viewModel.isTransferActive.value) {
                TempFileCacheManager.closeSessionBlocking(applicationContext)
            }
        }
        super.onDestroy()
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
    val isWifiOn = wifiManager?.isWifiEnabled ?: true
    if (!isWifiOn) {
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

internal fun getRequiredPermissions(): Array<String> {
    return when {
        // Android 13 - 17 (API 33+): Wi-Fi Nearby + Bluetooth Nearby
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT
        )
        // Android 12 / 12L (API 31-32): Bluetooth Nearby + Location for Wi-Fi P2P
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        // Android 10 & 11 (API 29-30): Location runtime permission (BLUETOOTH is install-time, Scoped Storage for Downloads)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        // Android 9 (API 28): Location + WRITE_EXTERNAL_STORAGE for Downloads
        else -> arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
    }
}

private fun getMissingCorePermissions(context: Context): Array<String> {
    return getRequiredPermissions().filter { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
}

private fun hasAllPermissions(context: Context): Boolean {
    return getMissingCorePermissions(context).isEmpty()
}

private fun getMissingMediaPermissions(context: Context): Array<String> {
    return if (DeviceMediaScanner.hasAnyMediaReadPermission(context)) {
        emptyArray()
    } else {
        getMediaScanPermissions()
    }
}

private fun getMissingFilePickerPermissions(context: Context): Array<String> {
    return (getMissingCorePermissions(context).toList() +
        getMissingMediaPermissions(context).toList())
        .distinct()
        .toTypedArray()
}

private fun hasAllFilePickerPermissions(context: Context): Boolean {
    return getMissingFilePickerPermissions(context).isEmpty()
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
    val snackbarHostState = remember { SnackbarHostState() }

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
    val pickerImages by viewModel.pickerImages.collectAsStateWithLifecycle()
    val pickerVideos by viewModel.pickerVideos.collectAsStateWithLifecycle()
    val pickerMusic by viewModel.pickerMusic.collectAsStateWithLifecycle()
    val pickerFiles by viewModel.pickerFiles.collectAsStateWithLifecycle()
    val pickerInstalledApps by viewModel.pickerInstalledApps.collectAsStateWithLifecycle()
    val pickerApkFiles by viewModel.pickerApkFiles.collectAsStateWithLifecycle()
    val isScanningMedia by viewModel.isScanningMedia.collectAsStateWithLifecycle()
    val isScanningApps by viewModel.isScanningApps.collectAsStateWithLifecycle()
    val hasMediaPermission by viewModel.hasMediaPermission.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val receiveLocationUri by viewModel.receiveLocationUri.collectAsStateWithLifecycle()
    val receiveLocationLabel by viewModel.receiveLocationLabel.collectAsStateWithLifecycle()
    val showHiddenFolders by viewModel.showHiddenFolders.collectAsStateWithLifecycle()
    val useMaterialUi by viewModel.useMaterialUi.collectAsStateWithLifecycle()
    val useMaterialIcons by viewModel.useMaterialIcons.collectAsStateWithLifecycle()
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
    val isFilePickerScreen = currentScreen == AppScreen.FILE_PICKER
    val isPermissionAndSettingScreen = isSharingOrReceiveScreen || isFilePickerScreen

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
        } else if (isPermissionAndSettingScreen &&
            permissionPromptMode == null &&
            if (isFilePickerScreen) hasAllFilePickerPermissions(context) else hasAllPermissions(context)
        ) {
            if (missing == null) {
                if (missingSetting != null) {
                    missingSetting = null
                    if (isSharingOrReceiveScreen) {
                        viewModel.restartDiscoveryIfNeeded()
                    }
                }
            } else if (dismissedSettingsOnScreen != currentScreen) {
                missingSetting = missing
            }
        }
    }

    // Settings launcher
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
        if (DeviceMediaScanner.hasAnyMediaReadPermission(context)) {
            viewModel.refreshMediaPermissionAndLoad(forceRefresh = true)
        }
        val action = pendingAction
        val grantedForCurrentScreen = if (action == null && isFilePickerScreen) {
            hasAllFilePickerPermissions(context)
        } else {
            hasAllPermissions(context)
        }
        if (grantedForCurrentScreen) {
            permissionPromptMode = null
            if (action != null) {
                proceedWithChecks(action)
            } else if (isPermissionAndSettingScreen) {
                recheckPendingSetting()
                if (isSharingOrReceiveScreen) {
                    viewModel.restartDiscoveryIfNeeded()
                }
            }
        } else {
            pendingAction = null
            permissionPromptMode = null
            scope.launch {
                snackbarHostState.showSnackbar("Permissions are required for file sharing")
            }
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

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        awaitingExternalModal = false
        if (DeviceMediaScanner.hasAnyMediaReadPermission(context)) {
            viewModel.refreshMediaPermissionAndLoad(forceRefresh = true)
        }
        val action = pendingAction
        val requiredGranted = if (action == null && isFilePickerScreen) {
            hasAllFilePickerPermissions(context)
        } else {
            hasAllPermissions(context)
        }
        if (requiredGranted) {
            permissionPromptMode = null
            if (action != null) {
                proceedWithChecks(action)
            } else if (isPermissionAndSettingScreen) {
                recheckPendingSetting()
                if (isSharingOrReceiveScreen) {
                    viewModel.restartDiscoveryIfNeeded()
                }
            }
        } else {
            val missingPerms = if (action == null && isFilePickerScreen) {
                getMissingFilePickerPermissions(context)
            } else {
                getMissingCorePermissions(context)
            }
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
            val toRequest = getMissingCorePermissions(context)
            if (toRequest.isNotEmpty()) {
                awaitingExternalModal = true
                permissionLauncher.launch(toRequest)
            } else {
                proceedWithChecks(action)
            }
        }
    }

    // File picker launcher (Browse button inside FilePickerScreen)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        awaitingExternalModal = false
        if (uris.isNotEmpty()) {
            requestActionWithPermissionsAndSettings {
                viewModel.onFilesPicked(context, uris)
            }
        }
    }

    // Check necessary settings & permissions whenever File Picker, Radar, or Receive screen is active
    LaunchedEffect(currentScreen) {
        dismissedSettingsOnScreen = null
        if (!isPermissionAndSettingScreen) {
            promptedPermissionsOnScreen = null
            permissionPromptMode = null
            if (pendingAction == null) {
                missingSetting = null
            }
            return@LaunchedEffect
        }

        if (isFilePickerScreen) {
            if (!hasAllFilePickerPermissions(context)) {
                if (promptedPermissionsOnScreen != currentScreen) {
                    promptedPermissionsOnScreen = currentScreen
                    permissionPromptMode = PermissionPromptMode.RATIONALE
                }
            } else {
                val missing = getMissingRequiredSetting(context)
                if (missing != null) {
                    missingSetting = missing
                }
            }
        } else {
            if (!hasAllPermissions(context)) {
                if (promptedPermissionsOnScreen != currentScreen) {
                    promptedPermissionsOnScreen = currentScreen
                    val toRequest = getMissingCorePermissions(context)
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
    }

    // Watch live Wi-Fi, Bluetooth, and Location toggles while sharing/receive/picker screen or prompt is active
    val shouldWatchSystemToggles = isPermissionAndSettingScreen || missingSetting != null || pendingAction != null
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

    // Direct share when launched from Android Share menu
    LaunchedEffect(incomingSharedUris) {
        if (incomingSharedUris.isNotEmpty()) {
            val urisToShare = incomingSharedUris.toList()
            onConsumeSharedUris()
            requestActionWithPermissionsAndSettings {
                viewModel.onFilesPicked(context, urisToShare)
            }
        }
    }

    // Never run discovery, transfers, or broadcast receivers in background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    awaitingExternalModal = false
                    if (DeviceMediaScanner.hasAnyMediaReadPermission(context) && !hasMediaPermission) {
                        viewModel.refreshMediaPermissionAndLoad(forceRefresh = true)
                    }
                    if (missingSetting != null || isPermissionAndSettingScreen ||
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

    // Show error toast/snackbar if transfer encounters an error
    LaunchedEffect(transferError) {
        transferError?.let { err ->
            if (err.isNotBlank() && !err.contains("closed", ignoreCase = true)) {
                snackbarHostState.showSnackbar(err)
            }
        }
    }

    permissionPromptMode?.let { mode ->
        val colors = MaterialTheme.colorScheme
        val includeFilesPermissionCopy = pendingAction == null && isFilePickerScreen
        AlertDialog(
            onDismissRequest = {
                permissionPromptMode = null
                pendingAction = null
            },
            title = {
                Text(
                    text = if (mode == PermissionPromptMode.RATIONALE) {
                        "PERMISSIONS REQUIRED"
                    } else {
                        "ENABLE APP PERMISSIONS"
                    },
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = when {
                        mode == PermissionPromptMode.RATIONALE && includeFilesPermissionCopy ->
                            "Allow Files & Media, Wi-Fi, Bluetooth, and Location permissions to load your files and connect with nearby devices."
                        mode == PermissionPromptMode.RATIONALE ->
                            "Nearby Wi-Fi, Bluetooth, and Location permissions are required to find nearby devices and share or receive files."
                        includeFilesPermissionCopy ->
                            "Required permissions were denied. Open App Settings to allow Files & Media, Wi-Fi, Bluetooth, and Location permissions."
                        else ->
                            "Required permissions were denied. Open App Settings to allow Nearby Devices and Location permissions."
                    },
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionPromptMode = null
                        if (mode == PermissionPromptMode.RATIONALE) {
                            val toRequest = if (includeFilesPermissionCopy) {
                                getMissingFilePickerPermissions(context)
                            } else {
                                getMissingCorePermissions(context)
                            }
                            if (toRequest.isNotEmpty()) {
                                awaitingExternalModal = true
                                permissionLauncher.launch(toRequest)
                            } else {
                                val action = pendingAction
                                if (action != null) {
                                    proceedWithChecks(action)
                                } else {
                                    recheckPendingSetting()
                                }
                            }
                        } else {
                            launchAppPermissionSettings()
                        }
                    },
                    modifier = Modifier.testTag("permission_confirm_button")
                ) {
                    Text(
                        text = if (mode == PermissionPromptMode.RATIONALE) "ALLOW" else "OPEN SETTINGS",
                        color = colors.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        permissionPromptMode = null
                        pendingAction = null
                    },
                    modifier = Modifier.testTag("permission_cancel_button")
                ) {
                    Text("CANCEL", color = colors.onSurfaceVariant)
                }
            },
            containerColor = colors.surfaceVariant
        )
    }

    missingSetting?.let { setting ->
        val colors = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = {
                missingSetting = null
                pendingAction = null
                if (isPermissionAndSettingScreen) {
                    dismissedSettingsOnScreen = currentScreen
                }
            },
            title = {
                Text(
                    text = when (setting) {
                        RequiredSetting.WIFI -> "TURN ON WI-FI"
                        RequiredSetting.BLUETOOTH -> "TURN ON BLUETOOTH"
                        RequiredSetting.LOCATION -> "TURN ON LOCATION"
                    },
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = when (setting) {
                        RequiredSetting.WIFI -> "Wi-Fi is required to discover nearby devices and share or receive files."
                        RequiredSetting.BLUETOOTH -> "Bluetooth is required to detect nearby sharing and receiving devices."
                        RequiredSetting.LOCATION -> "Location is required to scan and connect with nearby Wi-Fi Direct devices."
                    },
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        launchRequiredSetting(setting)
                    },
                    modifier = Modifier.testTag("open_setting_button")
                ) {
                    Text("OPEN SETTINGS", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        missingSetting = null
                        pendingAction = null
                        if (isPermissionAndSettingScreen) {
                            dismissedSettingsOnScreen = currentScreen
                        }
                    },
                    modifier = Modifier.testTag("cancel_setting_button")
                ) {
                    Text("CANCEL", color = colors.onSurfaceVariant)
                }
            },
            containerColor = colors.surfaceVariant
        )
    }

    incomingRequest?.let { request ->
        val colors = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = { viewModel.respondToIncomingRequest(false) },
            title = {
                Text(
                    text = "INCOMING TRANSFER",
                    color = colors.onSurface,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val noun = if (request.fileCount == 1) "file" else "files"
                Text(
                    text = "${request.senderName} wants to send ${request.fileCount} $noun (${request.formattedTotal}).",
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.respondToIncomingRequest(true) },
                    modifier = Modifier.testTag("accept_transfer_button")
                ) {
                    Text("ACCEPT", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.respondToIncomingRequest(false) },
                    modifier = Modifier.testTag("decline_transfer_button")
                ) {
                    Text("DECLINE", color = colors.onSurfaceVariant)
                }
            },
            containerColor = colors.surfaceVariant
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Crossfade(
            targetState = shouldShowSplash,
            animationSpec = tween(durationMillis = 260),
            label = "splash_transition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) { splashActive ->
            if (splashActive) {
                SplashScreen()
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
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
                        initialAvatarIndex = userAvatarIndex,
                        isFirstLaunch = !isProfileCompleted,
                        themeMode = themeMode,
                        receiveLocationLabel = receiveLocationLabel,
                        hasCustomReceiveLocation = !receiveLocationUri.isNullOrBlank(),
                        showHiddenFolders = showHiddenFolders,
                        useMaterialUi = useMaterialUi,
                        useMaterialIcons = useMaterialIcons,
                        autoAcceptTransfers = autoAcceptTransfers,
                        onShowHiddenFoldersChange = { viewModel.updateShowHiddenFolders(it) },
                        onUseMaterialUiChange = { viewModel.updateUseMaterialUi(it) },
                        onUseMaterialIconsChange = { viewModel.updateUseMaterialIcons(it) },
                        onAutoAcceptTransfersChange = { viewModel.updateAutoAcceptTransfers(it) },
                        onThemeModeSelect = { mode -> viewModel.updateThemeMode(mode) },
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
                                        snackbarHostState.showSnackbar("Unable to share app APK")
                                    }
                                }
                            }
                        },
                        onSendClick = {
                            viewModel.openFilePicker()
                        },
                        onReceiveClick = {
                            requestActionWithPermissionsAndSettings {
                                viewModel.onReceiveClicked()
                            }
                        }
                    )
                }

                AppScreen.FILE_PICKER -> {
                    BackHandler {
                        viewModel.resetToHome()
                    }
                    FilePickerScreen(
                        images = pickerImages,
                        videos = pickerVideos,
                        music = pickerMusic,
                        files = pickerFiles,
                        installedApps = pickerInstalledApps,
                        apkFiles = pickerApkFiles,
                        isScanningMedia = isScanningMedia,
                        isScanningApps = isScanningApps,
                        hasMediaPermission = hasMediaPermission,
                        showHiddenFolders = showHiddenFolders,
                        onEnsureLoaded = { viewModel.ensurePickerFilesLoaded() },
                        onMediaPermissionResult = { viewModel.refreshMediaPermissionAndLoad(forceRefresh = true) },
                        onBackClick = { viewModel.resetToHome() },
                        onSystemBrowseClick = {
                            awaitingExternalModal = true
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        onExternalPermissionLaunch = {
                            awaitingExternalModal = true
                        },
                        onConfirmSelection = { items ->
                            requestActionWithPermissionsAndSettings {
                                viewModel.onFileItemsPicked(items)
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
                                val msg = if (err is android.content.ActivityNotFoundException) {
                                    "No app found to open this file"
                                } else {
                                    err?.message ?: "Unable to open this file"
                                }
                                scope.launch {
                                    snackbarHostState.showSnackbar(msg)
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
                }
            }
        }
    }
}
