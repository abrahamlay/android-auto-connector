# Android Auto Connector

Universal bridge app for running **Android Auto** on CarbitLink/QDLink head units from an Android phone. Built with **Kotlin Multiplatform (KMP)** and **Compose Multiplatform (CMP)**.

This project ports the proven core protocol implementation from [AA-Bridge](https://github.com/nicko170/aa-bridge) (GPL-3.0) and adds features that the upstream does not have.

[![Release](https://img.shields.io/github/v/release/abrahamlay/android-auto-connector)](https://github.com/abrahamlay/android-auto-connector/releases/latest)
[![Build](https://github.com/abrahamlay/android-auto-connector/actions/workflows/release.yml/badge.svg)](https://github.com/abrahamlay/android-auto-connector/actions/workflows/release.yml)

## Download

Get the latest APK from [GitHub Releases](https://github.com/abrahamlay/android-auto-connector/releases/latest).

## Features

| Feature | Description |
|---------|-------------|
| **Android Auto via CarbitLink/QDLink** | Full AA session: TLS, protobuf, video mirror, audio, mic |
| **USB & Wireless Connection** | ADB over USB accessory or Wi-Fi Direct |
| **Auto-start AA Server** | `BootReceiver` automatically starts the head unit server after reboot |
| **Bluetooth Auto-connect** | Connects A2DP + HFP to all bonded devices when streaming starts |
| **Reverse Geocoding GPS** | Fills address fields (province, city, road, POI) via platform Geocoder, throttled 30s / 50m |
| **Adaptive Bitrate Video** | Drops 1000 kbps after 5s of FPS < 12, recovers after 20s healthy; clamped 1–10 Mbps |
| **Multi-car Profiles** | Per-vehicle resolution, DPI, fill mode, bitrate, and audio route; auto-applies default profile |
| **Unified CMP UI** | Home, Settings, Diagnostics screens in Compose Multiplatform, Material 3 |
| **Unit Tests** | 15 JVM tests covering AA framing, PXC protocol, and adaptive bitrate state machine |
| **CI/CD** | GitHub Actions: unit test → release build → APK artifact on every tag push |

Apple CarPlay dongle support is scaffolded but not yet implemented (requires hardware reverse-engineering).

## How It Works

```
Phone → USB/WiFi → ADB → PXC Channel → AA TLS Session → Video/Audio/Mic Mirror → Head Unit
```

The app acts as a man-in-the-middle bridge between the Android Auto protocol on your phone and the CarbitLink or QDLink protocol spoken by aftermarket head units. It handles TLS negotiation, protobuf service discovery, video encoding (MediaCodec with adaptive bitrate), audio routing, and microphone forwarding.

## Architecture

```
┌─────────────────────────────────────────┐
│          CMP UI (composeApp)            │
│   HomeScreen · Settings · Diagnostics   │
├─────────────────────────────────────────┤
│         KMP Shared (shared/)            │
│  ConnectionManager · ProtocolRouter     │
│  AA-Bridge core (aa/, link/, usb/)      │
│  BtAutoConnect · AdaptiveBitrate        │
│  GeocoderCache · CarProfiles            │
│  SettingsStore · DiagnosticLogger       │
├──────────────────┬──────────────────────┤
│    Android       │      (Future)        │
│  MediaCodec      │    Desktop/Native    │
│  UsbManager      │                      │
│  BtAdapter       │                      │
│  Foreground Svc  │                      │
└──────────────────┴──────────────────────┘
```

### Modules

| Module | Purpose |
|--------|---------|
| `shared/` | KMP shared logic: AA-Bridge port (~6,700 lines), connection management, P0 features, expect/actual declarations |
| `composeApp/` | CMP UI screens (Home, Settings, Diagnostics) and navigation |
| `androidApp/` | Android entry point: `MainActivity`, `ConnectorApplication`, services, receivers, manifest |

## Building

Requires JDK 17+ and Android SDK (API 35).

```bash
# Debug APK
./gradlew :androidApp:assembleDebug

# Release APK
./gradlew :androidApp:assembleRelease

# Run unit tests
./gradlew :shared:testDebugUnitTest
```

CI builds run automatically on GitHub Actions when you push a `v*` tag. The workflow runs unit tests first, then builds a signed release APK and attaches it to a GitHub Release.

## Project Structure

```
android-auto-connector/
├── composeApp/                    # CMP shared UI
├── shared/                        # KMP shared logic
│   ├── commonMain/                # Interfaces, state machines, data classes
│   └── androidMain/               # Android actuals (MediaCodec, USB, BT, Geocoder)
│       └── kotlin/com/aaconnector/
│           ├── aa/                # AA TLS channel, framing, protobuf, session
│           ├── link/              # ADB transport, PXC channel, CarSession, QDLink
│           ├── usb/               # USB accessory connection
│           ├── video/             # Video encoder, adaptive bitrate
│           ├── wireless/          # Wi-Fi Direct transport
│           ├── diagnostics/       # Logging and performance stats
│           └── settings/          # App preferences, car profiles
├── androidApp/                    # Android entry point
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── kotlin/                # MainActivity, Services, Receivers, Activities
├── .github/workflows/release.yml  # CI/CD pipeline
├── build.gradle.kts               # Root build script
├── settings.gradle.kts            # Module includes
├── gradle/libs.versions.toml      # Version catalog
├── PLAN.md                        # Development roadmap
└── TECH_SPEC.md                   # Technical specification
```

## Comparison with AA-Bridge

This project started as a port of [AA-Bridge](https://github.com/nicko170/aa-bridge) and adds several improvements:

| Area | AA-Bridge | Android Auto Connector |
|------|-----------|----------------------|
| Core AA protocol | ✓ | ✓ Ported directly |
| Auto-start server | Manual after reboot | Automatic via BootReceiver |
| Bluetooth auto-connect | Not included | A2DP + HFP on stream start |
| GPS geocoding | Empty address fields | Platform Geocoder integration |
| Video bitrate | Static manual setting | Adaptive (FPS-based) |
| Car profiles | Manual selection | Auto-apply default profile |
| Architecture | Single module Android | KMP/CMP multi-module |
| UI framework | Jetpack Compose | Compose Multiplatform |
| Unit tests | None | 15 JVM tests |
| CI/CD | None | GitHub Actions per tag |

## Development Roadmap

See [PLAN.md](PLAN.md) for the full phased roadmap. See [TECH_SPEC.md](TECH_SPEC.md) for detailed architecture decisions and data flow diagrams.

| Phase | Status | Scope |
|-------|--------|-------|
| 1 — Core port | ✅ Done | AA-Bridge transport, session, video, audio |
| 2 — P0 features | ✅ Done | BT auto-connect, geocoder, adaptive bitrate, multi-car |
| 3 — CarPlay dongle | 🔲 Planned | Reverse-engineer MFi dongle protocol |
| 4 — Stabilization | 🔲 Planned | Hardware testing, edge cases, polish |

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/name`)
3. Commit your changes
4. Push and open a Pull Request

All contributions must maintain GPL-3.0 compatibility and preserve AA-Bridge attribution headers.

## License

**GPL-3.0** — see [LICENSE](LICENSE).

This project contains code ported from [AA-Bridge](https://github.com/nicko170/aa-bridge) by nicko170, licensed under GPL-3.0. Attribution headers are preserved in each source file.

Android Auto is a trademark of Google LLC. Apple CarPlay is a trademark of Apple Inc. This project is not affiliated with either company.

</content>