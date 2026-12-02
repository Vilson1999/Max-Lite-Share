<table align="center">
  <tr>
    <td align="center" width="190">
      <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Max Share app icon" width="136" /><br />
      <strong>Max Share</strong>
    </td>
    <td align="center" width="190">
      <img src="lite/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="Max Lite app icon" width="136" /><br />
      <strong>Max Lite</strong>
    </td>
  </tr>
</table>

<h1 align="center">Max Share &amp; Max Lite</h1>

<p align="center">
  <strong>Developer:</strong> Vilson Sonkar<br />
  <strong>Latest Release:</strong> <a href="https://github.com/Vilson1999/Big-Share/releases/latest">Releases</a><br />
  <strong>Max Share Package:</strong> <code>com.maxshare.vilson</code> &nbsp;|&nbsp; <strong>Max Lite Package:</strong> <code>com.maxlite.vilson</code><br />
  <strong>Language:</strong> Kotlin (Jetpack Compose)
</p>

<p align="center">Fast offline peer-to-peer file sharing between nearby Android devices using Wi-Fi Direct and Bluetooth discovery — available in both full-featured <strong>Max Share</strong> and ultra-lightweight <strong>Max Lite</strong> editions that install side by side and share seamlessly with each other.</p>

## Editions Overview

| Feature | Max Share (`com.maxshare.vilson`) | Max Lite (`com.maxlite.vilson`) |
|---|---|---|
| **App Icon** | Rounded liquid-glass dual-phone icon with dark-red **MAX** badge | Rounded liquid-glass dual-phone icon with dark-red **LITE** badge |
| **File Selection** | Swipeable File Picker (Images, Videos, Music, Apps, APKs, Internal & External/SD Storage Browser, Show Hidden Folders) + System Browser | Android System File Browser (`OpenMultipleDocuments`) + System Share Intent |
| **UI & Icons** | Material Design UI & Material Icon toggles (plus Classic mode) & Dynamic Colors | Classic Compose Foundation UI & Classic Icons only (zero Material Design library) |
| **Notifications** | Disabled (distraction-free transfers) | Disabled (distraction-free transfers) |
| **Transfer Stability** | Foreground wake & Wi-Fi locks kept active during transfers | Foreground wake & Wi-Fi locks kept active during transfers |
| **Memory & Optimization** | Pre-scans device media/files/apps with thumbnail & disk index caching | Zero startup scanning, zero thumbnail/disk caches, single DJ Panda default avatar, 32 KB buffers |
| **Cross-App Sharing** | Sends & receives directly with Max Share and Max Lite | Sends & receives directly with Max Share and Max Lite |

## Key Features

### Send & Receive
- **Wi-Fi Direct + BLE Discovery:** Discovers nearby receivers offline without internet or a router (preferring 5 GHz with 2.4 GHz fallback), displaying device names and avatars over DNS-SD & BLE beacons.
- **Required Settings Check:** Automatically prompts to enable Wi-Fi, Bluetooth, or Location when sending or receiving files.
- **Folder & Multi-File Transfers:** Preserves nested folder structure when sending directories and saves received files to `Downloads/Max Share`, `Downloads/Max Lite`, or a user-chosen SAF folder.
- **Share App APK:** Built-in **Share App** button to send the installed APK directly to nearby devices.

### Me & Settings
- **Profile Customization:** Uses the device model name automatically; choose from 10 bundled avatars in Max Share or the default DJ Panda avatar in Max Lite.
- **Flat Settings Layout:** All settings (`Theme`, `Material Design`, `Show hidden folder`, and `Storage Location`) sit directly on the Me screen outside collapsible folders and persist across app exits.
- **Material & Theme Toggles (Max Share):** Switch between System Default, Dark, and Light themes, and toggle Material Design UI and Material Design Icons independently.
- **Storage Controls:** Choose a custom receive folder via Android's Storage Access Framework, and browse separated Internal Storage & External/SD Card roots in Max Share.

## Releases & APK Downloads

GitHub Actions (`.github/workflows/build-apk.yml`) builds compressed, R8-minified **Arm (`armeabi-v7a`)**, **Arm64 (`arm64-v8a`)**, and **Universal** APKs for both **Max Share** and **Max Lite**, compares the new version against the previous release, and publishes all 6 APKs with a full change log:

- **Max Share:** `MaxShare-<version>-Arm.apk`, `MaxShare-<version>-Arm64.apk`, `MaxShare-<version>-universal.apk`
- **Max Lite:** `MaxLite-<version>-Arm.apk`, `MaxLite-<version>-Arm64.apk`, `MaxLite-<version>-universal.apk`

Open the [latest release](https://github.com/Vilson1999/Big-Share/releases/latest) to download the edition and architecture for your device.

## Technology

- **Language:** Kotlin 2.2
- **UI:** Jetpack Compose (`material3` + `foundation` in Max Share; pure `foundation` without Material Design in Max Lite)
- **Connectivity:** Android Wi-Fi Direct (`WifiP2pManager`), DNS-SD service discovery, and Bluetooth LE beacons
- **Min / Target / Compile SDK:** Android 9.0 (API 28) – Android 16 (API 36)
- **Build & Compression:** AGP 9.1, R8 Full Mode (`isMinifyEnabled = true`, `isShrinkResources = true`), PNG crunching, legacy DEX/JNI compression, and optimized WebP assets

## Project Structure

```text
app/src/main/java/com/example/        # Max Share (com.maxshare.vilson)
├── cache/       # Media thumbnail & index disk cache
├── model/       # Transfer models & UI settings enums
├── p2p/         # Wi-Fi Direct & BLE discovery
├── picker/      # Swipeable device media, APK & storage browser
├── transfer/    # P2P socket engine & transfer wake/Wi-Fi session locks
├── ui/          # Jetpack Compose screens, Material/Classic themes & icons
└── viewmodel/   # App state & transfer coordination

lite/src/main/java/com/example/lite/  # Max Lite (com.maxlite.vilson)
├── model/       # Lightweight transfer models
├── p2p/         # Compatible Wi-Fi Direct & BLE discovery
├── transfer/    # Low-RAM transfer engine & transfer wake/Wi-Fi session locks
├── ui/          # Pure Compose Foundation screens & Classic icons (no Material3)
└── viewmodel/   # Lite state coordination
```

## Build Configuration

- **Max Share Application ID:** `com.maxshare.vilson`
- **Max Lite Application ID:** `com.maxlite.vilson`
- **Gradle Version Code / Name:** `12` / `1.0.12` (overridden per release in CI)
- **Minimum SDK:** `28`
- **Target / Compile SDK:** `36`

## License

This project is licensed under the [GNU General Public License v3.0](LICENSE).
