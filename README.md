# Android Auto Connector

Universal bridge app for running **Android Auto** and **Apple CarPlay** (via MFi dongle) on CarbitLink/QDLink head units.

Built with **Kotlin Multiplatform (KMP)** and **Compose Multiplatform (CMP)** for clean architecture and shared business logic.

## Features (P0)

| Feature | Description |
|---------|-------------|
| **Auto-detect Mode** | Plug in anything — app detects AA vs CarPlay dongle automatically |
| **Auto-start AA Server** | No more manual "Start head unit server" after every reboot |
| **Bluetooth Auto-connect** | Automatically pairs A2DP + HFP when head unit connects |
| **Reverse Geocoding GPS** | Fills address fields (city, road, POI) that AA-Bridge left empty |
| **Adaptive Bitrate Video** | Dynamically adjusts H.264/H.265 bitrate based on FPS drops |
| **Multi-car Profiles** | Save different resolution/bitrate/audio configs per vehicle |
| **CarPlay Dongle Support** | Reads UVC stream from MFi dongles (Carlinkit, Autokit, etc.) |
| **Unified CMP UI** | One Compose codebase, Material 3, dark/light theme |

## Architecture

```
┌─────────────────────────────────────┐
│         CMP UI (commonMain)         │
│  HomeScreen · Settings · Diagnostics│
├─────────────────────────────────────┤
│       KMP Shared (commonMain)       │
│  ConnectionManager · ProtocolRouter │
│  VideoEncoder · AudioRoute          │
│  SettingsStore · ReverseGeocoder    │
├──────────────┬──────────────────────┤
│   Android    │      (Future)        │
│  MediaCodec  │    Desktop/Native    │
│  UsbManager  │                      │
│  BtAdapter   │                      │
└──────────────┴──────────────────────┘
```

## Building

Requires JDK 17+ and Android SDK (API 35).

```bash
./gradlew :androidApp:assembleDebug
```

## How It Works

### Android Auto Mode
Phone → AA Bridge (TLS + Protobuf) → CarbitLink/QDLink → Head Unit

### Apple CarPlay Mode
iPhone → (wireless) → CarPlay MFi Dongle → (USB UVC) → This App → CarbitLink/QDLink → Head Unit

The app auto-detects which mode based on USB descriptors or WiFi Direct service records. User never selects a mode manually.

## Project Structure

```
android-auto-connector/
├── composeApp/          # CMP shared UI (HomeScreen, Settings, Diagnostics)
├── shared/              # KMP shared logic + expect/actual declarations
│   ├── commonMain/      # Interfaces, state machines, data classes
│   └── androidMain/     # MediaCodec, UsbManager, Bluetooth, Geocoder actuals
├── androidApp/          # Android entry point, manifest, services, receivers
├── build.gradle.kts     # Root build script
├── settings.gradle.kts  # Module includes
└── gradle/libs.versions.toml  # Version catalog
```

## License

GPL-3.0

Android Auto is a trademark of Google LLC. Apple CarPlay is a trademark of Apple Inc.
This project is not affiliated with either company.
