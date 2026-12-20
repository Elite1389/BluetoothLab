# Bluetooth Lab - BLE Peripheral Simulator

Native Android app (Kotlin, Jetpack Compose, MVVM + Clean-style layering) that turns a phone into a real,
configurable Bluetooth Low Energy peripheral: connectable advertising, a real GATT server with custom services,
and a live event monitor. Every status shown in the UI comes from Android callbacks.

## Build and install
1. Install Android Studio (current stable) with Android SDK Platform 35.
2. `File > Open` and select this folder. Studio downloads Gradle and generates the Gradle wrapper on first sync
   (the wrapper jar is not included in this source archive).
3. If sync complains about versions, accept Studio's AGP/Kotlin upgrade suggestions (pinned: AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.10.01).
4. Connect a physical phone (Android 8.0+ / API 26+, BLE peripheral support), enable USB debugging, press Run.
   Emulators cannot advertise as a BLE peripheral.
5. On first launch tap **Grant permissions** (Android 12+: Nearby devices), then **Turn on Bluetooth** if needed.

## Architecture
```
presentation/  dashboard device gatt monitor settings + LabViewModel
domain/        model, usecase (StartPeripheral, StopPeripheral, ConfigValidator)
data/          bluetooth (LabBluetoothManager, BleAdvertiserManager, GattServerManager), repository, logging
core/          permissions, navigation, ui (theme + components), utilities
LabApp.kt      AppContainer: manual DI + lifecycle supervision (adapter off, advertise failure, GATT failure)
```
Notes: one shared `LabViewModel` serves all five screens (single source of truth for one peripheral session);
dependency injection is a hand-written container to avoid Hilt/KSP build complexity; the domain layer uses the
data classes directly rather than interfaces.

## Behaviour worth knowing
- Start order: checks -> GATT server -> service registration (awaited) -> advertising. UI shows ADVERTISING only after `onStartSuccess`.
- Advertised service UUID(s) go in the advertising packet; the device name and optional manufacturer data go in the scan response
  (31-byte limits are validated before start).
- Android has no free interval setting: the three modes are LOW_POWER (~1 s), BALANCED (~250 ms), LOW_LATENCY (~100 ms).
- The advertised name is the **adapter name**. The app sets it at start and restores the previous name at stop.
- Advertising does not trigger a pairing popup on other phones; connecting and bonding are separate. The app never pairs, bonds,
  or connects on its own. Access control: per-characteristic READ/WRITE flags, CCCD validation, length validation,
  no prepared writes, configurable max simultaneous clients (extra connections are cancelled).
- Advertising stops when the app process is killed. A foreground service is the natural extension for background operation.
- Permissions: Android 12+ BLUETOOTH_CONNECT + BLUETOOTH_ADVERTISE only (no scan, no location). Android 11 and lower use install-time legacy permissions.

## Fonts
Inter and JetBrains Mono files are not bundled. Download them, put them in `app/src/main/res/font/`
(e.g. `inter_regular.ttf`, `jetbrains_mono_regular.ttf`) and change `InterFamily` / `MonoFamily` in `core/ui/Theme.kt`
to `FontFamily(Font(R.font.inter_regular))` etc. Until then system sans-serif and monospace are used.

## Unit tests
`./gradlew test` runs value codec, UUID parsing and configuration-validation tests.
