# Android Auto Connector

Universal bridge app for running **Android Auto** on CarbitLink/QDLink head units from an Android phone. Built with **Kotlin Multiplatform (KMP)** and **Compose Multiplatform (CMP)**.

This project ports the proven core protocol implementation from [AA-Bridge](https://github.com/nicko170/aa-bridge) (GPL-3.0) and adds features that the upstream does not have.

[![Release](https://img.shields.io/github/v/release/abrahamlay/android-auto-connector)](https://github.com/abrahamlay/android-auto-connector/releases/latest)
[![Build](https://github.com/abrahamlay/android-auto-connector/actions/workflows/release.yml/badge.svg)](https://github.com/abrahamlay/android-auto-connector/actions/workflows/release.yml)

## Download

Get the latest APK from [GitHub Releases](https://github.com/abrahamlay/android-auto-connector/releases/latest).

## Feature map

| Feature | Where to find it | Status |
|---|---|---|
| Phone onboarding and permissions | Home → Periksa izin, Pengaturan izin | Permission status verified on Samsung. Nearby Devices denial and retry UI verified on Android 17. USB accessory approval is separate. |
| Connection status and diagnostics | Home and Diagnostics | Connection checks, live status, and the exported ZIP verified on Samsung. |
| CarbitLink USB | Home → Uji Koneksi, or launch from a matching USB accessory | Projection and cable unplug/replug verified on one physical CarbitLink HUD. Recovery from a transport failure with the cable still plugged in and lock-screen behavior are **Coming Soon**. |
| QDLink USB | Attach a matching QDLink USB accessory | **Coming Soon.** QDLink requires its own hardware test. |
| CarbitLink Wi-Fi Direct | Home → Uji Koneksi with no USB accessory, then select the car | **Coming Soon.** Phone scan and the no-device timeout passed. Pairing, wireless video, and reconnect still need HUD validation. |
| Android Auto video and touch | Compatible HUD via the bridge | Video transmission and touch input verified in the CarbitLink USB session. Night mode and recovery are **Coming Soon**. |
| Audio and microphone | Android Auto session, with paired Bluetooth audio when supported | **Coming Soon.** Listening tests and microphone validation are pending. Auto-connect targets one identifiable paired car for A2DP and preserves an existing media route. |
| GPS and reverse geocoding | Bridge replies to GPS queries from the HUD | **Coming Soon.** Uses location when granted. Address lookup depends on the device's Geocoder. |
| Vehicle profiles and adaptive bitrate | Settings → Car Profiles | **Coming Soon** for their effect on the HUD. The selected profile applies on the next connection. |
| Widget and Quick Settings | Android Home screen widget picker and Quick Settings editor | **Coming Soon** for device validation of their connection actions. |
| Developer tools, local preview and update checker | Shared legacy code | **Coming Soon.** These entry points are outside the current APK UI. |
| Apple CarPlay dongle | Shared protocol scaffold | **Coming Soon.** The dongle protocol is incomplete. |
| Auto-start the head unit server after boot | Android Auto settings in this build | **Coming Soon.** Start the server manually after reboot. |

The APK runs on the phone and bridges Android Auto projection to a compatible CarbitLink/QDLink head unit. Android Auto owns the projected application launcher. The bridge uses a virtual display for its status screens and does not declare a Car App Library category.

## How It Works

```
Phone → USB/WiFi → ADB → PXC Channel → AA TLS Session → Video/Audio/Mic Mirror → Head Unit
```

The phone app receives Android Auto projection from the local developer head unit server. It renders video to a private virtual display and streams that display to the HUD. CarbitLink uses USB accessory mode or Wi-Fi Direct, and QDLink uses its own USB transport. Head-unit input is forwarded to the projection session.

## Architecture

```
┌─────────────────────────────────────────┐
│          CMP UI (composeApp)            │
│   HomeScreen · Settings · Diagnostics   │
├─────────────────────────────────────────┤
│         KMP Shared (shared/)            │
│  ConnectionStateHolder · SettingsStore     │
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
| `shared/` | KMP shared logic: AA-Bridge port, transport and session lifecycle, settings, diagnostics |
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
│   └── src/androidMain/
│       ├── AndroidManifest.xml
│       └── kotlin/                # MainActivity, Services, Receivers, Activities
├── .github/workflows/release.yml  # CI/CD pipeline
├── build.gradle.kts               # Root build script
├── settings.gradle.kts            # Module includes
├── gradle/libs.versions.toml      # Version catalog
├── PLAN.md                        # Development roadmap
└── TECH_SPEC.md                   # Technical specification
```

## Install and test with a real head unit

1. Build the APK with `./gradlew assembleDebug`. The artifact is `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.
2. Connect the phone to your development machine. Run `adb devices -l`, then `adb -s PHONE_SERIAL install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk`. Open **Android Auto Connector** on the phone and review the permission list. Android may separately ask for permission to open the USB accessory.
3. On the phone, open Android Auto settings. Enable developer mode by tapping the version entry ten times. Open the overflow menu and select **Start head unit server**. [Android Auto developer server instructions](https://developer.android.com/training/cars/testing/dhu).
4. While parked, open **CarbitLink** or **QDLink** on the physical HUD and connect the phone with a data cable. Tap **Uji Koneksi** if the USB prompt did not launch the Connector. For CarbitLink wireless testing, enable Wi-Fi and choose the HUD from the Wi-Fi Direct device list. On Android 12 or earlier, also enable the phone's location service and grant precise location to the app.
5. Verify that the Android Auto image appears and responds to touch. Check audio and microphone with a paired device. Lock the phone, disconnect and reconnect the cable, then repeat over Wi-Fi Direct where supported. **Diagnostics** shows the connection phase and any error. ADB Wireless Debugging on the phone allows collecting logs while its USB cable is connected to the HUD.

**Unknown Sources** is under Android Auto's developer settings. The bridge APK is installed on the phone and opened through CarbitLink/QDLink on the HUD. Google's Unknown Sources option applies to eligible media, messaging notification and parked apps. For apps built with the Car App Library, Google documents Internal App Sharing and Internal Testing for real vehicles. [Real vehicle testing and Unknown Sources](https://developer.android.com/training/cars/testing#test-real-vehicles).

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
