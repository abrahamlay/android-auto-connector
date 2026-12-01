# Plan: Menyelesaikan Android Auto Connector

## Tujuan
Aplikasi fungsional: Android Auto jalan di head unit CarbitLink/QDLink, dengan semua fitur P0.

## Fase

### Fase 1 — Port core AA-Bridge (SEKARANG)
Copy file inti dari AA-Bridge (GPL-3.0, atribusi dipertahankan), rename package `dev.caraalink` → `com.aaconnector`:
- `aa/` — AA session: TLS channel, framing, protobuf, service discovery, audio/mic/video (13 file, ~3.200 baris)
- `link/` — Transport: ADB, PXC channel, CarSession, MirrorChannels, QDLink (8 file, ~2.400 baris)
- `usb/` — USB accessory connection + attach receiver (2 file)
- `video/` — Virtual display + encoder untuk mirror (5 file)
- `wireless/` — Wi-Fi Direct discovery + link (3 file)
- `protocol/` + `diagnostics/` (dependency) + assets (sertifikat head unit AA)
- Wire `HomeScreen` tombol → `UsbLinkForegroundService` nyata

**Exit criteria:** build CI hijau, tombol Connect USB memicu service nyata.

### Fase 2 — Fitur P0 di atas core (setelah Fase 1 hijau)
1. Auto-start AA server → `BootReceiver` (sudah ada) + accessibility tap
2. BT auto-connect saat sesi nyala (kelas sudah ada, panggil dari service)
3. Reverse geocoding isi field GPS CarbitLink (gabungkan `CarFeatures` + `ReverseGeocoder`)
4. Adaptive bitrate di encoder mirror (hook `PerfStats` fps drop → `requestBitrateChange`)
5. Multi-car profile → `AppSettings` (port settings AA-Bridge, tambah pilihan profil di UI)

### Fase 3 — CarPlay via dongle (riset)
Deteksi VID/PID dongle, baca stream UVC. Tergantung reverse-engineering; tidak dijanjikan jalan tanpa hardware test.

### Fase 4 — Stabilisasi
Diagnostics screen live, crash reporting, uji perangkat nyata (butuh HP + mobil).

## Verifikasi
Tiap fase: CI build hijau sebelum lanjut. Fase 3–4 butuh hardware fisik.
