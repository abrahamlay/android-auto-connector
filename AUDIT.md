# Audit Android Auto Connector

## Temuan dan keputusan

| Temuan | Tindakan |
|---|---|
| Home bisa menampilkan terhubung dari router yang tidak membuka transport. | Status Home, widget, dan diagnostik berasal dari sesi bridge yang berjalan. Home membedakan frame bridge yang dikirim dari video Android Auto yang sudah dirender. |
| Jalur USB dapat mencoba aksesori yang lepas atau belum diberi izin, dan service dapat tertinggal saat gagal. Pada detach, `UsbAccessory.equals()` melempar karena mencoba membaca serial setelah izin dicabut. | Bandingkan deskriptor tanpa serial, validasi aksesori dan izin, minta persetujuan di HP, hentikan pekerjaan pada detach, batasi retry, dan bersihkan notifikasi, timer, socket, serta wake lock. |
| Wi-Fi Direct tidak memulai pencarian ketika kendaraan belum tersimpan. Penutupan sesi dapat meninggalkan pekerjaan lama. | Tampilkan perangkat untuk dipilih, batasi waktu pencarian dan sambungan, dan batalkan callback serta pekerjaan milik sesi sebelumnya. |
| Video dapat dianggap aktif sebelum ada frame, atau tersangkut saat codec atau server Android Auto gagal. | Tunggu frame untuk status streaming, tampilkan loading dan petunjuk, sediakan **Try again** di HUD saat server belum siap, dan lepaskan resource codec yang gagal. |
| Izin aksesori, lokasi, mikrofon, notifikasi, dan Bluetooth mempunyai prasyarat berbeda. | Tampilkan izin yang belum tersedia di HP. USB memakai persetujuan aksesori. Wi-Fi Direct memeriksa izin sesuai versi Android. Service memakai tipe `connectedDevice`, serta `location` dan `microphone` ketika diizinkan. |
| Auto-start developer server saat boot mengandalkan peluncuran Activity internal Android Auto dari latar belakang. | Hapus jalur boot dan gunakan tombol pengaturan Android Auto untuk menjalankan server secara manual. |
| Audio tersendat saat reconnect. Log menunjukkan percobaan A2DP/HFP terhadap lima perangkat dipasangkan serta retry berulang setelah perangkat Bluetooth lain putus. | Batasi auto-connect ke satu perangkat yang mengiklankan kelas audio mobil, pertahankan rute A2DP yang sudah aktif, dan jadwalkan retry dari perubahan profil A2DP perangkat itu. |
| CarPlay hanya berisi scaffold. Filter USB lama juga menangkap perangkat kelas video umum. | Lepaskan filter dan entry point dongle dari manifest. Tandai **Coming Soon**. |
| Aplikasi memproyeksikan Android Auto melalui bridge CarbitLink/QDLink. | Pertahankan arsitektur bridge dan layar status yang dirender ke HUD. API `CarAppService`, deklarasi `automotive_app_desc.xml`, `minCarApiLevel`, `HostValidator`, dan `ConstraintManager` berlaku untuk aplikasi Car App Library dengan kategori yang didukung. [Kategori resmi Android for Cars](https://developer.android.com/training/cars) |

## Perubahan per file

| File | Perubahan |
|---|---|
| `README.md` | Peta fitur, label **Coming Soon**, dan langkah instalasi serta uji HUD. |
| `androidApp/…/AndroidManifest.xml` | Pertahankan komponen bridge dan tipe foreground service, batasi izin Bluetooth lama, hapus registrasi receiver boot dan filter CarPlay. |
| `ConnectorApplication.kt` | Segarkan widget dan tile dari state bridge pada main thread. |
| `MainActivity.kt` | Kelola izin, intent widget dan USB, permintaan aksesori, UI state, navigasi Back, ekspor log di thread I/O, dan pengaturan Android Auto. |
| `androidApp/…/res/xml/file_paths.xml` | Izinkan FileProvider membagikan arsip yang dibuat di cache laporan. |
| `PermissionHelper.kt` | Bedakan izin yang dibutuhkan untuk Wi-Fi Direct dan izin fitur opsional. |
| `BootReceiver.kt` | Hapus percobaan peluncuran Android Auto saat boot. |
| `AndroidProtocolRouter.kt` | Hapus router stub yang melaporkan koneksi tanpa transport. |
| `ConnectorForegroundService.kt` | Hapus service placeholder yang tidak terdaftar. |
| `ConnectionTileService.kt` | Perbarui API peluncuran pada Android 14+, sinkronkan aksi sambung dan putus. |
| `usb_device_filter.xml` | Hapus filter lampiran dongle dari paket Android. |
| `composeApp/…/App.kt` | Teruskan state aktual dan callback onboarding ke layar. |
| `ConnectionCard.kt` | Tampilkan status izin USB, aksi batal, dan tombol **Uji Koneksi**. |
| `StatusIndicator.kt` | Tambah status reconnect. |
| `DiagnosticsScreen.kt` | Buat daftar status dan laporan tes dapat digulir. |
| `HomeScreen.kt` | Tampilkan persiapan izin, perangkat Wi-Fi Direct, status proyeksi, dan **Coming Soon**. |
| `SettingsScreen.kt` | Sediakan editor profil dan perbarui indikator profil aktif saat dipilih. |
| `AaAudioPlayer.kt` | Catat underrun dan jenis rute saat AudioTrack milik bridge dihentikan. |
| `AaMicCapture.kt` | Tangani kegagalan pembuatan recorder, start, dan error baca. |
| `AaSessionProbe.kt` | Putuskan video sink lama dan periksa izin sebelum membuka mikrofon. |
| `AaVideoDecoder.kt` | Lepaskan codec dan thread jika konfigurasi gagal. |
| `AABridgeConnectionState.kt` | Paparkan snapshot lewat StateFlow, daftar perangkat, dan tahap proyeksi. |
| `AdbTransport.kt` | Hentikan retry tulis pada file descriptor aksesori yang sudah mengembalikan ENODEV. |
| `CarFeatures.kt` | Tangani kegagalan setiap listener lokasi dan lepaskan listener yang sempat didaftarkan. |
| `CarSession.kt` | Kelola aktivasi bridge dan video, batalkan pekerjaan AA lama, dan hentikan prompt dukungan yang dulu muncul otomatis di HUD. |
| `SocketTransport.kt` | Wajibkan semua port bridge berhasil dibuka sebelum memulai streaming dan bersihkan socket saat gagal. |
| `BtAutoConnect.kt` | Baca preferensi UI, pilih satu perangkat audio mobil, pertahankan rute A2DP aktif, dan batasi waktu menunggu proxy. |
| `UsbLinkForegroundService.kt` | Satukan lifecycle, ownership sesi USB/Wi-Fi, promosi FGS, timeout, retry, dan teardown. |
| `CarProfiles.kt` | Tangani profil lama yang rusak dan sembunyikan metadata internal dari daftar. |
| `PreferencesSettingsStore.kt` | Terapkan pengaturan profil aktif saat sesi berikutnya dimulai dan pertahankan fallback ke profil lama. |
| `AutoStartAAServer.kt` | Hapus scaffold untuk peluncuran Activity internal Android Auto. |
| `AaCarPresentation.kt` | Laporkan frame pertama yang dirender. |
| `CarDisplay.kt` | Tangani kegagalan virtual display dan batalkan callback setelah display dilepas. |
| `CarStatusPresentation.kt` | Sediakan **Try again** untuk server yang belum aktif atau gagal merespons. |
| `CarVideoEncoder.kt` | Bersihkan encoder yang gagal dan gunakan konfigurasi fallback yang kompatibel API lama. |
| `UsbAccessoryConnection.kt` | Sediakan pencocokan deskriptor aksesori tanpa membaca serial. |
| `WirelessLink.kt` | Abaikan callback lama, tangani error API Wi-Fi Direct, dan tutup discovery serta channel. |
| `values/strings_bridge.xml` dan `values-ar/strings.xml` | Tambahkan teks aksi retry dalam bahasa Inggris dan Arab. |
| `ConnectionManager.kt` dan `ProtocolRouter.kt` | Hapus state machine tiruan dan kontrak transport yang tidak dipakai. |
| `ConnectionState.kt` | Tambahkan state reconnect untuk UI. |
| `shared/src/commonMain/…/settings/AppSettings.kt` | Hapus kontrak preferensi boot yang sudah tidak tersedia. |

## Verifikasi 12 Desember 2026

- `assembleDebug` berhasil dan tanda tangan APK debug terverifikasi.
- `:shared:testDebugUnitTest` lulus 15 tes, tanpa kegagalan.
- `:androidApp:lintDebug` melaporkan 0 error dan 43 warning. Warning mencakup dependensi dan target SDK yang lebih lama serta pemeriksaan trust manager TLS pada implementasi bridge lokal. Kompatibilitas perubahan kebijakan trust dengan server Android Auto masih perlu uji perangkat.
- Samsung SM-N975F menjalankan Android 12. Instalasi ADB, tampilan **Coming Soon**, **Test Connection**, dan jawaban pengecekan server Android Auto terverifikasi. Pencarian Wi-Fi Direct memulai foreground service, berakhir `NOT_FOUND` setelah sekitar 30 detik, lalu service berhenti.
- Emulator ponsel Android 17 menampilkan prompt Nearby Devices. Penolakan izin menghasilkan pesan yang spesifik dan tombol **Coba Lagi**. Emulator ditutup setelah pemeriksaan tersebut.
- HUD fisik `Carbit/CarbitDriverOversea` terdeteksi lewat USB dan meminta tampilan 1024×600. TLS Android Auto berhasil pada 09.52 WIB, lebih dari 1.500 frame dikirim, dan log mencatat input sentuh dari HUD.
- Uji cabut-pasang terkontrol dengan ADB Wi-Fi dimulai saat video aktif. Sesi lama menutup pada 10.00.33 WIB, aksesori kembali terbuka pada 10.00.43, dan TLS baru aktif pada 10.00.46. Home kembali menampilkan “Video Android Auto diterima” dan sesi kedua melewati 900 frame. Crash buffer mengungkap proses lama berhenti karena `UsbAccessory.equals()` pada detach. Setelah pembanding deskriptor diperbaiki, pengujian diulang pada 10.08 WIB. PID Connector tetap sama, service kembali ke foreground, TLS terbentuk pada 10.08.03, dan video kembali aktif pada HUD.
- Kode kini menghentikan penulisan pada file descriptor yang mengembalikan `ENODEV`. Log live pada uji cabut-pasang menunjukkan satu kegagalan tulis pada descriptor lama sebelum sesi pengganti dibuka.
- Ekspor diagnostik menghasilkan arsip dengan lima entri yang lolos pemeriksaan CRC pada Samsung.
- Pada APK terbaru, log setelah replug menunjukkan rute audio diserahkan ke Android karena tidak ada satu perangkat berkelas car audio yang bisa dipilih dengan pasti. Percobaan A2DP/HFP ke beberapa perangkat tidak muncul pada sesi ulang tersebut.
- Uji audio bebas tersendat, pemulihan link tanpa mencabut kabel, QDLink, streaming Wi-Fi Direct, lock screen, mikrofon, lokasi, night mode, dan promosi FGS pada perangkat fisik Android 14+ masih **Coming Soon**.

Lihat [langkah instalasi dan pengujian di mobil](README.md#install-and-test-with-a-real-head-unit).
