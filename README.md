# MediaRo: Social Downloader

MediaRo adalah aplikasi Android native untuk menyimpan media sosial ke perangkat. Aplikasi ini dirancang **local-first** dan **hybrid online-offline**: data pengguna dan file unduhan tetap di perangkat, tanpa akun, tanpa backend privat, dan tanpa database cloud.

Phase 1 membangun fondasi project yang bersih, aman, dan siap dikembangkan. Phase 2 membangun sistem antarmuka dan pengalaman pengguna untuk empat layar utama. Phase 3 menambahkan penyimpanan lokal untuk metadata unduhan dan preferensi tema. Phase 4 menambahkan pemantauan konektivitas dan fondasi HTTP yang hanya mengizinkan HTTPS. Phase 5 menambahkan pemeriksaan tautan lokal, pengenalan platform, dan penerimaan tautan dari Android Sharesheet. Phase 6 menambahkan pengambilan metadata publik langsung dari perangkat dengan batas keamanan dan tanpa backend. Phase 6.1 memperketat validasi IPv6 dan menolak Content-Type non-HTML sebelum body dibaca. Phase 6.2 mengganti validasi IPv6 menjadi allowlist alokasi IANA dengan prinsip default deny. Phase 7 menambahkan ekstraksi referensi media publik dari HTML yang sama tanpa request tambahan. Phase 8 menambahkan pengelolaan unduhan lokal yang persisten, aman, dan dapat dilanjutkan tanpa backend. Phase 9 menyelesaikan rebranding dari DOLO menjadi MediaRo, memindahkan identitas aplikasi ke `id.my.mediaro`, dan mendokumentasikan keputusan arsitektur ekstraksi serta unduhan.

## Status pengembangan

- Phase 1 (Foundation): selesai dan terverifikasi CI (unit test, lint, dan debug APK).
- Phase 2 (UI/UX design system): selesai. Material 3, empat layar, navigasi bawah, tema terang/gelap, empty state, dan dokumentasi desain tersedia.
- Phase 3 (Local storage system): implemented. Room menyimpan metadata unduhan dan Preferences DataStore menyimpan tema secara persisten.
- Phase 4 (Network & connectivity system): implemented. Beranda menampilkan status konektivitas, repository menyediakan `StateFlow`, dan OkHttp client menolak koneksi non-HTTPS.
- Phase 5 (URL detection engine): implemented. Beranda memeriksa tautan secara lokal, mengenali platform dan jenis konten, serta menerima teks dari Android Sharesheet. Tidak ada request jaringan saat pemeriksaan.
- Phase 6 (Scraper engine): implemented. Setelah tautan valid, Beranda dapat mengambil metadata publik seperti judul, deskripsi, penulis, dan URL pratinjau melalui HTTPS. Hasil hanya berada di memori dan tidak disimpan.
- Phase 6.1 (Security hardening): implemented. Validasi IPv6 dibatasi ke Global Unicast yang aman, dan Content-Type non-HTML ditolak sebelum body dibaca.
- Phase 6.2 (IPv6 allocation hardening): implemented. IPv6 hanya diterima jika cocok dengan alokasi IANA yang diizinkan; reserved range, unallocated gap, special-purpose, dan IPv4-mapped IPv6 ditolak. NAT64 `64:ff9b::/96` divalidasi melalui IPv4 embedded agar alamat publik tetap dapat diakses tanpa membuka SSRF.
- Phase 7 - Media extractor: implemented. Beranda menampilkan kandidat video, audio, dan gambar dari Open Graph, Twitter Card, HTML, JSON-LD, dan data publik platform. URL divalidasi tanpa koneksi, DRM hanya dideteksi, dan manifest tidak diambil.
- Platform dengan parser khusus: TikTok, Instagram, YouTube, X, dan Reddit. Facebook dan Pinterest secara eksplisit memakai jalur generik Open Graph/HTML; tidak ada ekstraktor platform kosong yang didaftarkan sebagai didukung.
- Phase 8 - Download manager: implemented. Media yang eligible dapat diunduh dengan validasi ulang URL/DNS/pengalihan, progres nyata, jeda/lanjutkan/coba lagi/batalkan, notifikasi, penyimpanan MediaStore/SAF, dan riwayat lokal. URL sumber aktif dienkripsi dengan Android Keystore.
- Pasca-Phase 8 - Repository hardening: implemented pada branch `maintenance/full-repository-hardening`. Kapasitas penyimpanan tidak lagi diabaikan saat pemeriksaan gagal, pemeriksaan kapasitas untuk panjang tidak diketahui dan perhitungan byte yang aman dari overflow ditambahkan, finalisasi MediaStore memverifikasi ukuran sebelum publikasi, penyimpanan riwayat menjadi bagian dari jalur sukses, status ekstraksi platform tidak lagi menelan error, dan Facebook/Pinterest secara eksplisit memakai jalur generik. Detail: [docs/POST-PHASE-8-REMEDIATION.md](docs/POST-PHASE-8-REMEDIATION.md).
- Phase 9 - MediaRo rebranding dan arsitektur: implemented pada branch `feature/phase-9-mediaro`. Identitas aplikasi menjadi MediaRo dengan applicationId/namespace `id.my.mediaro`, seluruh paket, kelas, resource, path unduhan, kanal notifikasi, kunci Keystore, schema Room, CI, dan dokumentasi diselaraskan. Ekstraksi dan unduhan tetap modular dan local-first. Keputusan arsitektur dicatat pada ADR. Detail: [docs/PHASE-9-MEDIARO.md](docs/PHASE-9-MEDIARO.md).
- Phase 10 - CDN request spoofing dan fallback URL: implemented secara kode pada branch `feature/ssstik-provider-integration`; build, unit test, lint, dan Room schema terverifikasi di GitHub Actions; live test dan device test belum dijalankan. Unduhan ke CDN TikTok/Instagram memakai header browser selayaknya permintaan media publik. Jika URL utama ditolak 401/403, engine mencoba URL alternatif dari kandidat yang sama sebelum menyerah. Fallback disimpan terenkripsi di Room v5; aksi pengguna tersedia saat semua URL ditolak.
- Phase 11 - Provider ssstik.io untuk TikTok: implemented secara kode pada branch `feature/ssstik-provider-integration`; build, unit test, lint, dan APK debug terverifikasi di GitHub Actions; live HTTP provider terverifikasi; device test belum dijalankan. Untuk kandidat TikTok, `DownloadCoordinator` meminta tautan unduhan tanpa watermark ke ssstik.io memakai token sesi dan cookie in-memory, lalu menyimpan URL asli sebagai fallback. Pengaturan memuat disclaimer layanan pihak ketiga. Detail: [docs/adr/0004-ssstik-provider-adopted.md](docs/adr/0004-ssstik-provider-adopted.md).
- Phase 12 - Premium UX dan pemutar media: implemented secara kode pada branch `feature/premium-mediastore-overhaul`; build, unit test, dan lint terverifikasi di GitHub Actions; device test belum dijalankan. Tahap 1 menambahkan palet tema Ocean/Midnight/Sunset + Dynamic Color dengan fallback API lama, Beranda hero satu kartu dengan search bar mengambang dan filter video 720p+, bottom sheet kualitas, pratinjau Media3 5 detik, shimmer loading, deteksi tautan papan klip, mode unduh massal hingga 12 tautan, pemilihan kualitas pintar, pemutar Media3 in-app dengan gestur kecerahan/volume, cache gambar Coil, wake lock unduhan, serta layar pemulihan crash di proses terpisah. Rilis memakai R8 dan signing config dari environment variable. Detail: [docs/PHASE-12-PREMIUM-OVERHAUL.md](docs/PHASE-12-PREMIUM-OVERHAUL.md).

Antarmuka tidak menampilkan data palsu. Tombol periksa tautan aktif untuk validasi lokal, tombol metadata aktif setelah tautan valid, dan tombol Unduh hanya tampil untuk kandidat yang eligible. Kandidat media tetap ditandai sebagai referensi yang belum diverifikasi jaringan sampai proses unduhan memvalidasi ulang tautan, DNS, pengalihan, tipe konten, dan tanda tangan file.

## Prinsip arsitektur

- Data pengguna disimpan secara lokal di perangkat.
- File unduhan disimpan di perangkat.
- Tidak ada private backend, VPS, Firebase, Supabase, atau database cloud.
- Tidak ada sistem akun pengguna.
- Internet hanya digunakan oleh fitur yang memang membutuhkannya.
- Koneksi keluar hanya melalui HTTPS; cleartext dinonaktifkan.
- Pemeriksaan tautan berjalan lokal tanpa request, DNS lookup, redirect resolution, atau penyimpanan URL.
- Permintaan metadata hanya terjadi setelah pengguna memilihnya, hanya melalui HTTPS, dan hanya ke host platform yang didukung.
- HTML mentah, URL lengkap, dan metadata tidak disimpan atau dicatat ke log.
- URL media divalidasi secara sintaksis tanpa DNS lookup, koneksi, redirect, atau unduhan.
- DRM tidak pernah dilewati; HLS dan DASH hanya diidentifikasi sebagai manifest dan tidak diunduh langsung.
- URL unduhan divalidasi ulang saat eksekusi: HTTPS port 443, DNS publik, pengalihan manual maksimal lima kali, dan penolakan alamat lokal/privat.
- URL sumber aktif dienkripsi AES-GCM dengan Android Keystore sebelum disimpan di Room; URL dihapus setelah selesai atau dibatalkan.
- File selesai disimpan lewat MediaStore Downloads pada Android 10+ atau penyimpanan aplikasi dengan FileProvider pada Android 8-9; ekspor memakai Storage Access Framework.
- Permission mengikuti prinsip least privilege.

## Unduhan (Phase 8)

- Antrean: maksimal dua unduhan aktif bersamaan; task lain menunggu di antrean. Setiap job menjalani admission di bawah `Mutex` per task dan hanya berjalan jika task masih `QUEUED`, sehingga job JobScheduler/foreground service yang terlambat tidak dapat menjalankan task yang sudah pause, cancel, selesai, atau dihapus.
- Sumber: hanya kandidat `VIDEO`, `AUDIO`, atau `IMAGE` yang eligible. HLS/DASH, DRM, preview video, tipe tidak dikenal, dan URL yang ditolak tidak dapat diunduh langsung.
- Validasi: HTTPS port 443, hostname valid, tanpa kredensial/IP literal/localhost/.local, DNS publik untuk semua alamat, dan pengalihan manual maksimal lima kali dengan validasi ulang setiap hop.
- Transfer: OkHttp GET dengan TLS/hostname verification, `Accept-Encoding: identity`, `Range` untuk melanjutkan, validasi `206`/`Content-Range`, ETag/Last-Modified, dan deteksi `200`/`416`.
- Integritas: Content-Type, Content-Length, Content-Disposition, ekstensi terverifikasi, dan tanda tangan file (ISO BMFF, WebM, MP3, AAC, Ogg, WAV, FLAC, JPEG, PNG, WebP, GIF, AVIF, HEIC).
- Status: `QUEUED`, `VALIDATING`, `WAITING_FOR_NETWORK`, `DOWNLOADING`, `PAUSED`, `RETRY_WAIT`, `COMPLETED`, `FAILED`, `CANCELLED`, `NEEDS_USER_ACTION`, dan `INSUFFICIENT_STORAGE`, dengan transisi divalidasi satu state machine terpusat.
- Deduplikasi: URL ternormalisasi + format + jenis media menghasilkan key unik; permintaan identik memakai task yang ada, dan key dilepas setelah selesai atau dibatalkan.
- Retry: maksimal tiga kali untuk error sementara, status `RETRY_WAIT`, backoff eksponensial 1/2/4 detik dengan batas 30 detik, serta `Retry-After` maksimal 60 detik. Error akses 401/403/tautan hilang dan ketidakcocokan tanda tangan tidak diulang otomatis.
- Penyimpanan: Android 10+ memakai `MediaStore.Downloads` di `Download/MediaRo/` dengan `IS_PENDING`; Android 8-9 memakai `getExternalFilesDir(DIRECTORY_DOWNLOADS)/MediaRo` dan FileProvider. File sementara memakai `.part`. Kapasitas dicek dengan margin 64 MB untuk panjang yang diketahui maupun tidak diketahui, diperiksa ulang secara berkala berdasarkan byte aktual, dan error `ENOSPC` dipetakan ke `INSUFFICIENT_STORAGE`. Jika pemeriksaan kapasitas gagal, unduhan dihentikan dan tidak ditulis. Ukuran file MediaStore diverifikasi sebelum `IS_PENDING` dilepas; item yang ukurannya tidak cocok atau tidak dapat diverifikasi dihapus. `IS_PENDING` menjadi penanda commit MediaStore, sedangkan pada Android 8-9 file tujuan akhir dicadangkan saat prepare dan file `.part` baru dihapus setelah penyalinan serta verifikasi ukuran berhasil. Bila finalisasi berhasil tetapi status/riwayat gagal disimpan atau proses mati, eksekusi berikutnya memverifikasi file akhir (ukuran + signature) lalu menyelesaikan unduhan tanpa mengunduh ulang; artefak akhir yang rusak dihapus dan diunduh ulang. Pause mempertahankan artefak yang dapat dilanjutkan, sedangkan cancel menghapus file, riwayat, tujuan, dan URL sumber. Niat pembersihan disimpan lebih dulu di outbox Room `download_cleanup`; penghapusan file, riwayat, dan task diverifikasi sebelum referensi dikosongkan, lalu outbox diproses ulang saat aplikasi dibuka. Tidak ada batas ukuran unduhan arbitrer; pengamanan mengikuti kapasitas perangkat.
- Tindakan pengguna: tautan kedaluwarsa atau akses yang dibatasi server menjadi `NEEDS_USER_ACTION`; layar Unduhan menyediakan aksi Salin tautan dan Buka di browser. MediaRo tidak mengambil kredensial, cookie, atau melewati DRM/paywall.
- Privasi: URL sumber aktif dienkripsi AES-GCM 256-bit dengan kunci Android Keystore `mediaro_download_url_key_v1`. URL dihapus dari basis data setelah selesai atau dibatalkan; URL lengkap tidak ditulis ke log.
- Riwayat: penyimpanan riwayat adalah bagian dari jalur sukses. Insert yang gagal, update yang mengembalikan `false`, dan update yang melempar exception semuanya membuat unduhan ditandai gagal, file hasil dihapus, dan pengguna dapat mencoba lagi; kegagalan tidak lagi diabaikan diam-diam.
- Latar belakang: Android 14+ memakai JobScheduler user-initiated data transfer; Android 8-13 memakai foreground service `dataSync` saat diperlukan.
- Notifikasi: kanal `mediaro_downloads`, progres byte, aksi pause/resume/retry/cancel, dan tap untuk membuka layar Unduhan. Izin `POST_NOTIFICATIONS` diminta saat runtime pada Android 13+.
- Database: Room versi 5 dengan migrasi non-destruktif `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`, dan `MIGRATION_4_5`; data lama, `download_history`, preferensi, serta outbox pembersihan tetap dipertahankan.
- Header CDN: `User-Agent`, `Accept`, `Accept-Language`, dan `Referer` browser hanya dipasang pada `DownloadHttpClient` untuk host media TikTok/Instagram yang dikenal. Request metadata dan scraper tidak memakai header ini, dan `Accept-Encoding: identity` serta `Range` tidak diubah agar resume tetap aman.
- Fallback: HTTP 401/403 pada URL utama memicu percobaan URL alternatif dari kandidat media yang sama (jenis, format, platform, judul, durasi), maksimal empat URL. Setiap URL divalidasi ulang dengan aturan HTTPS/DNS/redirect yang sama; URL tidak aman dilewati. Fallback disimpan terenkripsi di kolom Room v5 dan dikosongkan saat selesai/batal. Jika semua URL ditolak, status `NEEDS_USER_ACTION` menampilkan aksi Salin tautan dan Buka di browser.

Batas yang disengaja: tidak ada backend, akun, cloud, telemetry, proxy, cookie extraction, DRM bypass, paywall/CAPTCHA/anti-bot bypass, atau penggabungan HLS/DASH. Unduhan langsung hanya untuk referensi media tunggal yang lolos validasi.

Detail implementasi ada di [docs/PHASE-8-DOWNLOAD-MANAGER.md](docs/PHASE-8-DOWNLOAD-MANAGER.md).

## Teknologi

| Komponen | Versi |
| --- | --- |
| Bahasa | Kotlin 2.4.21 (built-in Kotlin AGP) |
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.6.0 |
| UI | Jetpack Compose + Material 3 |
| Media playback | AndroidX Media3 ExoPlayer 1.11.1 |
| Image loading | Coil 2.7.0 (compose + video) |
| Compose BOM | 2026.12.00 |
| Database | Room 2.8.5 + KSP 2.3.12 |
| Preferensi | Preferences DataStore 1.3.0 |
| HTTP client | OkHttp 5.5.1 |
| HTTP test | MockWebServer3 5.5.1 + OkHttp TLS |
| HTML parser | jsoup 1.24.1 |
| compileSdk | 37.1 |
| targetSdk | 37 |
| minSdk | 26 (Android 8.0) |
| Java toolchain | JDK 17 |
| Unit test | JUnit 4.13.2 + Robolectric 4.18.1 |
| Instrumented test | AndroidX Test + Compose UI Test |
| CI | GitHub Actions |

Versi dependency dikunci melalui `gradle/libs.versions.toml`.

## Identitas aplikasi

- Nama: **MediaRo**
- Nama lengkap: **MediaRo: Social Downloader**
- Application ID: `id.my.mediaro`
- Namespace: `id.my.mediaro`
- versionName: `0.3.1`
- versionCode: `4`

Application ID bersifat permanen dan tidak boleh diubah setelah aplikasi didistribusikan.

## Navigasi dan layar

Navigasi utama menggunakan bottom navigation dengan empat destinasi yang semuanya tersedia:

1. **Beranda**: header gradien dengan indikator konektivitas, search bar mengambang, input/paste tautan, pemeriksaan lokal, satu kartu hero media dengan filter 720p+, bottom sheet kualitas, pratinjau 5 detik, catatan privasi, serta mode massal lewat menu tambahan.
2. **Riwayat**: antrean nyata dengan filter Semua/Aktif/Dijeda/Selesai/Gagal/Dibatalkan, progres byte, status, error, dan aksi jeda/lanjutkan/coba lagi/batalkan/hapus/buka.
3. **Galeri**: daftar file selesai dengan filter Semua/Video/Audio/Gambar, buka, ekspor lewat SAF, dan hapus dengan konfirmasi.
4. **Pengaturan**: pemilih tema Sistem/Terang/Gelap, palet Ocean/Midnight/Sunset/Dynamic, kualitas pintar, akses pengaturan baterai, dialog kebijakan privasi, izin aplikasi, bantuan, dan informasi versi.

Perilaku navigasi:

- Destinasi aktif ditandai dengan indikator, warna, dan label.
- State layar disimpan selama perpindahan tab menggunakan `rememberSaveableStateHolder`.
- Tombol kembali dari tab selain Beranda mengembalikan pengguna ke Beranda.
- Pilihan tema berlaku langsung dan disimpan di Preferences DataStore, sehingga bertahan setelah aplikasi dibuka ulang.
- Teks yang dibagikan melalui `ACTION_SEND` bertipe `text/plain` dibuka di Beranda, diperiksa sekali, lalu payload intent dibersihkan.
- Beberapa tautan dalam satu teks ditampilkan sebagai pilihan; pengguna memilih satu tautan untuk diperiksa.
- Setelah tautan valid, pengguna dapat mengambil metadata publik, membatalkan permintaan, dan mencoba ulang saat gagal. Metadata tidak disimpan setelah URL berubah.
- Setelah metadata berhasil, Beranda menampilkan satu hero media untuk kualitas video 720p ke atas (atau audio/gambar bila tidak ada video HD). Pengguna memilih kualitas lewat bottom sheet; pratinjau video berhenti otomatis setelah 5 detik. Jika izin notifikasi belum diberikan, MediaRo memintanya sekali; penolakan tidak menghentikan unduhan.
- Notifikasi progres membuka layar Unduhan dan menyediakan aksi jeda, lanjutkan, coba lagi, atau batalkan sesuai status.

## Design system

- Palet utama berasal dari identitas teal MediaRo `#0B756E`, dengan aksen teal terang pada mode gelap dan palet pilihan Ocean, Midnight, Sunset, atau Dynamic Color.
- Warna semantik Material 3 mencakup background, surface, surface container, outline, primary, secondary, dan error.
- Tipografi memakai font sistem dengan skala display, headline, title, body, dan label.
- Radius dibatasi pada 6, 10, 14, 20, dan 28 dp; chip filter menggunakan bentuk kapsul karena fungsi seleksinya.
- Komponen bersama: top bar, bottom bar, card, section header, icon tile, status tag, info row, action row, filter chip, empty state, dan dialog informasi.
- Ikon berupa vector drawable kustom; tidak memakai library ikon tambahan.
- Gradient hanya dipakai pada hero Beranda dan scrim pemutar; glass surface terbatas pada bottom bar. Tidak ada data contoh palsu.
- Kontras teks dan batas kontrol mengikuti WCAG AA; target sentuh utama minimal 48 dp.
- Layout memakai lebar maksimum 680 dp, scroll vertikal, safe inset, dan `imePadding` agar tetap nyaman di layar sempit maupun lebar.

Detail keputusan desain ada di [docs/PHASE-2-UI-UX-DESIGN-SYSTEM.md](docs/PHASE-2-UI-UX-DESIGN-SYSTEM.md).

## Struktur project

Semua kode produksi berada di `app/src/main/java/id/my/mediaro/` dan dipisahkan per tanggung jawab:

| Paket | Tanggung jawab |
|---|---|
| `ui/` | Compose screen, komponen, navigasi, tema. Tidak memuat logika jaringan atau scraping. |
| `domain/` | Model dan kontrak repository. Tidak bergantung pada Android framework. |
| `data/` | Implementasi repository, Room, DataStore, HTTP, scraper, ekstraksi media, dan engine unduhan. |
| `di/` | `AppContainer` sebagai composition root manual (tanpa framework DI tambahan). |
| `util/` | Helper stateless lintas layer yang benar-benar dipakai bersama, misalnya `ByteSizeFormatter`. |
| `MainActivity.kt`, `MediaRoApplication.kt` | Entry point aplikasi. |

Aturan arah dependensi: `ui → domain ← data`, dengan `di` merangkai keduanya. `util` tidak boleh bergantung pada `ui`, `data`, atau `domain`. Alur unduhan lengkap dijaga di `data/download/` dan hanya diekspos ke UI melalui kontrak `domain/`.

Struktur direktori ringkas:

```text
MediaRo/
├── .github/workflows/android-ci.yml
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/id/my/mediaro/
│       │   │   ├── MediaRoApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/
│       │   │   │   ├── download/
│       │   │   │   │   ├── crypto/
│       │   │   │   │   ├── engine/
│       │   │   │   │   ├── http/
│       │   │   │   │   ├── network/
│       │   │   │   │   ├── notification/
│       │   │   │   │   ├── scheduler/
│       │   │   │   │   ├── storage/
│       │   │   │   │   ├── DownloadContentValidator.kt
│       │   │   │   │   ├── DownloadCoordinator.kt
│       │   │   │   │   ├── DownloadFileNameSanitizer.kt
│       │   │   │   │   └── MediaSignatureValidator.kt
│       │   │   │   ├── local/database/
│       │   │   │   ├── local/preferences/
│       │   │   │   ├── media/
│       │   │   │   ├── network/connectivity/
│       │   │   │   ├── network/http/
│       │   │   │   ├── repository/
│       │   │   │   ├── scraper/
│       │   │   │   └── url/
│       │   │   ├── di/AppContainer.kt
│       │   │   ├── domain/
│       │   │   │   ├── model/
│       │   │   │   │   └── Download*.kt
│       │   │   │   └── repository/DownloadTaskRepository.kt
│       │   │   └── ui/
│       │   │       ├── MediaRoApp.kt
│       │   │       ├── components/
│       │   │       │   ├── MediaRoComponents.kt
│       │   │       │   ├── MediaRoConnectivityStatus.kt
│       │   │       │   ├── MediaRoMediaCandidatesSection.kt
│       │   │       │   ├── MediaRoScraperResultCard.kt
│       │   │       │   └── MediaRoUrlResultCard.kt
│       │   │       ├── navigation/MediaRoDestination.kt
│       │   │       ├── screens/
│       │   │       │   ├── home/HomeScreen.kt
│       │   │       │   ├── downloads/
│       │   │       │   │   ├── DownloadsScreen.kt
│       │   │       │   │   └── DownloadsViewModel.kt
│       │   │       │   ├── files/FilesScreen.kt
│       │   │       │   └── settings/SettingsScreen.kt
│       │   │       └── theme/
│       │   │           ├── Color.kt
│       │   │           ├── Shape.kt
│       │   │           ├── Theme.kt
│       │   │           └── Type.kt
│       │   └── res/
│       │       ├── drawable/
│       │       ├── mipmap-anydpi-v26/
│       │       ├── values/
│       │       ├── values-night/
│       │       └── xml/
│       │           ├── file_paths.xml
│       │           └── network_security_config.xml
│       ├── schemas/
│       ├── test/java/id/my/mediaro/
│       │   ├── AppIdentityTest.kt
│       │   ├── data/
│       │   │   ├── download/
│       │   │   └── repository/DownloadTaskRepositoryTest.kt
│       │   ├── domain/model/
│       │   │   ├── DownloadEligibilityTest.kt
│       │   │   └── DownloadTaskTest.kt
│       │   └── ui/navigation/MediaRoDestinationTest.kt
│       └── androidTest/java/id/my/mediaro/
│           ├── MediaRoMediaCandidatesSectionTest.kt
│           └── MainActivityTest.kt
├── docs/
│   ├── PHASE-1-FOUNDATION.md
│   ├── PHASE-2-UI-UX-DESIGN-SYSTEM.md
│   ├── PHASE-3-LOCAL-STORAGE.md
│   ├── PHASE-4-NETWORK-CONNECTIVITY.md
│   ├── PHASE-5-URL-DETECTION.md
│   ├── PHASE-6-SCRAPER-ENGINE.md
│   ├── PHASE-7-MEDIA-EXTRACTOR.md
│   ├── PHASE-8-DOWNLOAD-MANAGER.md
│   ├── PHASE-9-MEDIARO.md
│   ├── PHASE-9-QA-REPORT.md
│   ├── PHASE-1-EMBEDDED-JSON-PARSER.md
│   ├── TIKTOK-EXTRACTION-AUDIT.md
│   ├── SSSTIK-FEASIBILITY.md
│   └── adr/
│       ├── 0001-kotlin-only-core.md
│       ├── 0002-no-third-party-extractor.md
│       ├── 0003-ssstik-provider-no-go.md
│       └── 0004-ssstik-provider-adopted.md
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
└── README.md
```

## Cara membuka project

1. Install Android Studio versi terbaru yang mendukung Android Gradle Plugin 9.5.
2. Buka folder root project MediaRo.
3. Biarkan Gradle menyinkronkan dependency.
4. Pastikan SDK Platform 37.1 dan Build Tools 37.0.0 terpasang.
5. Jalankan konfigurasi `app` pada emulator atau perangkat dengan Android 8.0 ke atas.

## Cara menjalankan build

Prasyarat: JDK 17 dan Android SDK dengan platform 37.1 serta build tools 37.0.0.

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Debug APK dihasilkan di:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Untuk menjalankan instrumented test diperlukan emulator atau perangkat fisik:

```bash
./gradlew connectedDebugAndroidTest
```

## CI

Workflow `.github/workflows/android-ci.yml` berjalan pada push ke semua branch dan pada pull request yang menargetkan `main`. Workflow tersebut:

1. Checkout repository.
2. Menyiapkan JDK 17.
3. Menyiapkan Gradle.
4. Menyiapkan Android SDK 37.1.
5. Menjalankan unit test, termasuk test Room/migrasi, state machine, deduplikasi, network status, HTTP, URL detection, scraper security, metadata parser, media extractor, download validator/retry/content-range, engine unduhan, repository unduhan, dan ekstraksi share intent berbasis Robolectric/MockWebServer.
6. Mengompilasi instrumented test (`assembleDebugAndroidTest`) agar kode test tetap diperiksa.
7. Mengunggah schema Room sebagai artifact.
8. Menjalankan lint.
9. Membuat debug APK.
10. Memverifikasi identitas APK.
11. Mengunggah debug APK sebagai artifact.

Eksekusi emulator tidak dijalankan pada runner GitHub-hosted. Pada run sebelumnya, job berhenti setelah 25 detik dengan log `You're running a Linux VM where hardware acceleration is not available` dan `adb ... emu kill` gagal `Connection refused`; runner hosted tersebut tidak mengekspos `/dev/kvm`. Jalankan `./gradlew connectedDebugAndroidTest` secara lokal pada perangkat atau emulator yang mendukung akselerasi perangkat keras. Workflow CodeQL menganalisis Kotlin/Java pada push, pull request, serta jadwal mingguan. Semua GitHub Actions dikunci ke commit SHA, bukan tag yang dapat berubah. Dependabot dikonfigurasi untuk dependensi Gradle dan GitHub Actions. Workflow CI dan CodeQL tidak membutuhkan secret. Status workflow dapat dilihat di halaman [Actions](https://github.com/prasetyoaldo188-dev/MediaRo/actions).

Workflow `.github/workflows/android-release.yml` adalah jalur signed release. Workflow berjalan otomatis saat tag `v*` di-push (tag harus sama dengan `versionName`) atau manual melalui `workflow_dispatch` dengan konfirmasi `RELEASE`. Workflow memakai empat secret signing, menjalankan unit test dan lint, memverifikasi signature serta identitas APK, mengunggah artifact, dan menerbitkan GitHub Release berisi signed APK beserta SHA-256 saat tag. Prosedur lengkap ada di [docs/RELEASE-SIGNING.md](docs/RELEASE-SIGNING.md).

## Dokumentasi

- [docs/PHASE-1-FOUNDATION.md](docs/PHASE-1-FOUNDATION.md)
- [docs/PHASE-2-UI-UX-DESIGN-SYSTEM.md](docs/PHASE-2-UI-UX-DESIGN-SYSTEM.md)
- [docs/PHASE-3-LOCAL-STORAGE.md](docs/PHASE-3-LOCAL-STORAGE.md)
- [docs/PHASE-4-NETWORK-CONNECTIVITY.md](docs/PHASE-4-NETWORK-CONNECTIVITY.md)
- [docs/PHASE-5-URL-DETECTION.md](docs/PHASE-5-URL-DETECTION.md)
- [docs/PHASE-6-SCRAPER-ENGINE.md](docs/PHASE-6-SCRAPER-ENGINE.md)
- [docs/PHASE-7-MEDIA-EXTRACTOR.md](docs/PHASE-7-MEDIA-EXTRACTOR.md)
- [docs/PHASE-8-DOWNLOAD-MANAGER.md](docs/PHASE-8-DOWNLOAD-MANAGER.md)
- [docs/POST-PHASE-8-REMEDIATION.md](docs/POST-PHASE-8-REMEDIATION.md)
- [docs/PHASE-9-MEDIARO.md](docs/PHASE-9-MEDIARO.md)
- [docs/PHASE-9-QA-REPORT.md](docs/PHASE-9-QA-REPORT.md)
- [docs/PHASE-1-EMBEDDED-JSON-PARSER.md](docs/PHASE-1-EMBEDDED-JSON-PARSER.md)
- [docs/TIKTOK-EXTRACTION-AUDIT.md](docs/TIKTOK-EXTRACTION-AUDIT.md)
- [docs/SSSTIK-FEASIBILITY.md](docs/SSSTIK-FEASIBILITY.md)
- [docs/adr/0001-kotlin-only-core.md](docs/adr/0001-kotlin-only-core.md)
- [docs/adr/0002-no-third-party-extractor.md](docs/adr/0002-no-third-party-extractor.md)
- [docs/adr/0003-ssstik-provider-no-go.md](docs/adr/0003-ssstik-provider-no-go.md)
- [docs/adr/0004-ssstik-provider-adopted.md](docs/adr/0004-ssstik-provider-adopted.md)
- [docs/RELEASE-SIGNING.md](docs/RELEASE-SIGNING.md)

Dokumen Phase 1 sampai Phase 8 adalah arsip historis. Nama dan applicationId lama pada dokumen tersebut sengaja dipertahankan untuk merekam kondisi saat fase itu dikerjakan. Identitas yang berlaku saat ini adalah MediaRo `id.my.mediaro`.
