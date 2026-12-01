# Tech Spec — Android Auto Connector

## Gambaran
App Android (KMP/CMP) yang menjembatani sesi Android Auto lokal ke head unit CarbitLink/QDLink.
Fork arsitektur dari [AA-Bridge](https://github.com/alimorgaan/AA-Bridge) (GPL-3.0).

## Arsitektur

```
androidApp (entry, service, receiver)
    └── composeApp (CMP UI: Home/Settings/Diagnostics)
            └── shared
                ├── commonMain: ConnectionManager, ProtocolRouter, models
                └── androidMain (ported from AA-Bridge):
                    ├── aa/         AA session: TLS, framing, protobuf, discovery, AV/mic
                    ├── link/       ADB + PXC + CarSession + QDLink transports
                    ├── usb/        USB accessory
                    ├── video/      Virtual display + encoder/decoder
                    ├── wireless/   Wi-Fi Direct
                    ├── protocol/   CarbitLink wire protocol
                    └── diagnostics/ Logging, perf, sniffer
```

## Data flow (Android Auto mode)
1. HP colok USB → head unit = USB host, HP = accessory
2. `UsbAccessoryConnection` → `AdbTransport` (ADB over USB, streams per channel)
3. `PxcChannel` (tcp:10922 control, 16-byte LE head: cmd, len, cmd^len, extra)
4. AA: HP start "head unit server" (developer mode) → `AaTlsChannel` (SSLEngine,
   plaintext framing header, encrypted payload) → `AaServiceDiscovery` handshake
5. Video: AA video H.264 → decode → `CarDisplay` virtual display → `CarVideoEncoder`
   → mirror channel ke head unit
6. Touch: head unit → PXC → `CarSession` → AA input channel
7. Audio/mic: `AaAudioPlayer`, `AaMicCapture` langsung dari sesi AA

## Keputusan teknis
- **Copy + rename, bukan rewrite**: 6.700 baris kode RE'd (teruji di mobil) tidak diulis ulang.
  Package `dev.caraalink.*` → `com.aaconnector.*`, atribusi GPL dipertahankan di header file.
- **KMP tetap**: UI/logika di commonMain, kode ported hidup di androidMain (semua Android-specific).
- **CMP UI wire**: `HomeScreen` tombol → start `UsbLinkForegroundService` (intent action) →
  service memanggil `CarSession` — pola sama dengan AA-Bridge.
- **Adaptive bitrate**: `PerfStats.fps < threshold` selama N detik → `CarVideoEncoder.requestBitrateChange`.
- **Geocoder**: `CarFeatures.gps()` isi `province/city/road/...` via `ReverseGeocoder` (cache 30 s/lokasi).
- **Multi-car**: `CarProfile` di SharedPreferences, dipilih otomatis by VID/PID atau nama Wi-Fi.

## Dependensi (existing)
AGP 8.7.3, Kotlin 2.1.0, Compose MP 1.7.3, JDK 17, minSdk 26, target 35.

## Risiko
- AA developer mode bisa rusak oleh update AA (diluar kendali kita, dokumentasikan di UI).
- QDLink hanya kabel (RE-nya besar; fase terpisah).
- CarPlay dongle: protokol HID/UVC per-model harus di-RD dengan hardware nyata (Fase 3).
- Sertifikat head unit AA dari aasdk — provenance file disalin bareng assets.
