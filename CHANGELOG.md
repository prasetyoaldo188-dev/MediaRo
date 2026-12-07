# Changelog

Semua perubahan penting pada MediaRo dicatat di sini. Format mengikuti Keep a Changelog dan versi mengikuti Semantic Versioning.

## [0.3.1] - 2026-12-07

### Added

- Splash screen native dengan `androidx.core:core-splashscreen`, tema `Theme.MediaRo.Starting`, logo MediaRo adaptif terang/gelap, dan fade-in halus ke Beranda.
- Pemeriksa pembaruan in-app lewat GitHub Releases API (`/releases/latest`), membandingkan `tag_name` dengan `BuildConfig.VERSION_NAME`, lengkap dengan dialog "Update Sekarang" dan "Nanti".
- Animasi tekan spring pada tombol analisis tautan; tombol unduh utama sudah memakai spring sebelumnya.
- `VersionComparator` untuk perbandingan versi bertitik, beserta unit test.

### Changed

- Navigasi bawah tetap empat tab dengan label Mori: Beranda, Galeri, Riwayat, Pengaturan; transisi antar tab memakai `AnimatedContent`.
- Kartu platform diubah menjadi permukaan datar dengan border 1 dp, bukan gradient dan shadow.
- Semua komponen `*Card` di Beranda (platform, hero, shimmer, offline, no-HD, batch, hasil scraper, hasil deteksi URL, dan kandidat media) memakai border tipis 1 dp.
- Input tautan memakai border 1 dp tanpa shadow; daftar pengaturan tetap memakai border.
- Progres unduhan yang dikirim ke UI di-*sample* setiap 500 ms agar pembaruan Room tidak memicu ANR.
- Operasi MediaStore di `MediaLibraryRepository` dan parsing/ekstraksi tautan di `ScraperRepositoryImpl` dibungkus `Dispatchers.IO`.
- Pemeriksaan pembaruan dijalankan dari `MainActivity` setelah UI siap, dengan dialog di atas seluruh layar dan tanpa memblokir cold start.
- Versi naik ke `0.3.1` (`versionCode 4`); `AppIdentityTest` dan pemeriksaan identitas CI diselaraskan.
- Workflow CI memverifikasi versi baru. Pada push tag `v*`, `android-ci.yml` memanggil workflow signed release, mengganti nama APK menjadi `MediaRo-<tag>.apk`, dan menerbitkan GitHub Release dengan catatan dari `CHANGELOG.md`. Dispatch manual `android-release.yml` dengan konfirmasi `RELEASE` hanya menghasilkan artifact; tag harus sama dengan `versionName`.

### Notes

- Build, unit test, dan lint diverifikasi melalui GitHub Actions run `47747783682`; device test di Redmi 13 belum dijalankan.
- Rilis dipicu oleh tag `v*` atau dispatch manual, bukan setiap push branch, agar tidak menerbitkan APK tanpa persetujuan eksplisit.
- Aset rilis berasal dari workflow signed release yang dipanggil `android-ci.yml`, dengan keystore GitHub Secrets, verifikasi signature, identitas APK, dan SHA-256. APK debug hanya tersedia sebagai artifact CI, bukan aset rilis.

## [Unreleased] - Phase 12: Premium UX dan pemutar media

### Added

- Tahap 1 God-Tier: Beranda hero satu kartu dengan search bar mengambang, filter video 720p+, deduplikasi kualitas, bottom sheet kualitas, shimmer, dan pratinjau Media3 yang berhenti otomatis setelah 5 detik.
- Palet tema Ocean, Midnight, Sunset, dan Dynamic Color; Dynamic Color memakai fallback premium Ocean/Midnight pada perangkat di bawah API 31.
- `MediaRoMotion` untuk animasi tekan, shimmer, indikator loading, dan badge sukses; bottom bar dan tombol utama memakai haptic.
- Deteksi tautan papan klip saat aplikasi kembali fokus, dengan snackbar aksi "Periksa".
- Mode unduh massal hingga 12 tautan, ringkasan progres, dan unduhan semua kandidat terbaik.
- Pemilihan kualitas terbaik otomatis melalui `SmartQualitySelector` dan tombol unduh kualitas terbaik.
- Pemutar Media3 in-app untuk video/audio dengan kontrol kustom, slider, gestur kecerahan/volume, lompat 10 detik, dan lompat 5 detik lewat ketuk dua kali.
- Cache gambar Coil dengan `VideoFrameDecoder`, memory cache 22%, dan disk cache 256 MB.
- `CrashHandler` dan `CrashActivity` di proses `:crash` dengan restart, laporan, dan tutup.
- Wake lock sementara pada foreground service unduhan.
- R8, resource shrinking, dan signing config release dari environment variable.
- Unit test `SmartQualitySelectorTest`, `HeroMediaSelectorTest`, pengujian batch/hero `HomeViewModel`, serta pengujian preferensi palet/kualitas pintar.

### Changed

- Versi naik ke `0.3.0` (`versionCode 3`); CI dan `AppIdentityTest` diselaraskan.
- Layar Pengaturan menampilkan palet warna, kualitas pintar, dan akses pengaturan baterai.
- Loading scraper memakai shimmer, bukan progress bar generik.

### Notes

- Build, unit test, lint, dan device test belum berhasil dijalankan setelah perubahan ini; Gradle lokal berhenti karena Android SDK tidak tersedia. Verifikasi berikutnya harus melalui GitHub Actions pada branch `feature/premium-mediastore-overhaul`.
- Paging 3 dan Lottie belum ditambahkan; daftar masih memakai `Column` scroll Compose yang ada. Rasional dan pekerjaan lanjutan dicatat di [docs/PHASE-12-PREMIUM-OVERHAUL.md](docs/PHASE-12-PREMIUM-OVERHAUL.md).

## [Unreleased] - Phase 11: Provider ssstik.io untuk TikTok

### Added

- `SsstikProvider` (`data/provider/SsstikProvider.kt`) yang mengambil token `s_tt`, POST ke `/abc?url=dl`, memparse HTML dengan Jsoup, dan mengembalikan URL video tanpa watermark serta audio.
- `CookieJar` in-memory agar sesi ssstik.io tetap valid selama proses; tidak ada token yang ditulis ke disk.
- `MediaCandidate.pageUrl` dan `DownloadRequest.platform`/`pageUrl` agar tautan halaman TikTok tersedia di lapisan unduhan.
- `DownloadCoordinator` memprioritaskan URL ssstik untuk kandidat TikTok dan menyimpan URL asli sebagai fallback.
- `DownloadDeduplicationKey` memakai `pageUrl` TikTok agar task yang sama tidak terduplikasi ketika URL provider berubah.
- Unit test `SsstikProviderTest` dengan MockWebServer HTTPS: token script, token input tersembunyi, cookie sesi, rate limit, token hilang, dan input non-TikTok.
- Disclaimer layanan pihak ketiga di layar Pengaturan.
- ADR 0004 yang menggantikan NO-GO ADR 0003.

### Notes

- Build dan unit test lokal tidak dapat dijalankan tanpa Android SDK. GitHub Actions run `47598857438` lulus: unit test, compile instrumented test, export/upload Room schema, lint, build debug APK, dan verifikasi identitas APK.
- Live HTTP 2026-12-06: halaman ssstik merespons `200`, POST mengembalikan `ssssuccess_videoandmp3`, dan URL video hasil provider merespons `206` dengan payload MP4 (`ftyp isom`, sekitar 2,08 MB). Device test belum dijalankan.
- Keterbatasan: `pageUrl` TikTok belum dipersistensi, sehingga retry setelah proses atau aplikasi berhenti memakai URL tersimpan yang dapat kedaluwarsa.
- Tidak ada bypass autentikasi, CAPTCHA, atau DRM. Hanya media publik.

## [Unreleased] - Phase 10: CDN request spoofing dan fallback URL

### Added

- `BrowserHeaderInterceptor` yang menambahkan `User-Agent`, `Accept`, `Accept-Language`, dan `Referer` hanya untuk host media TikTok/Instagram, terpasang pada `DownloadHttpClient` dan tidak menyentuh `Accept-Encoding: identity` atau `Range`.
- Fallback URL pada `MediaCandidate`, `DownloadRequest`, dan `DownloadTask`, dikelompokkan dari kandidat media yang sama (jenis, format, platform, judul, durasi), maksimal empat URL.
- `DownloadEngine` mencoba URL alternatif saat respons HTTP 401/403 sebelum menyerah, dengan validasi ulang HTTPS/DNS/redirect dan reset artefak parsial.
- Kolom terenkripsi `encryptedFallbackUrls`, `fallbackUrlsIv`, dan `fallbackEncryptionVersion`, serta Room `MIGRATION_4_5`.
- Aksi "Salin tautan" dan "Buka di browser" pada status `NEEDS_USER_ACTION`.

### Changed

- Room naik ke versi 5; fallback URL dienkripsi AES-GCM dengan `UrlCipher` dan dihapus saat selesai/batal.
- Retry policy tetap tidak mengulang 401/403/404/410; fallback hanya terjadi di dalam eksekusi unduhan.
- README mendokumentasikan header CDN, fallback, dan database v5.

### Fixed

- Permintaan unduhan duplikat kini menggabungkan fallback URL baru ke task yang sudah ada, alih-alih mengabaikannya.
- Schema Room `5.json` ditambahkan dari artifact CI agar migration test perangkat memiliki schema tujuan yang benar.
- Pemeriksaan schema di workflow CI diperbarui dari `4.json` ke `5.json`.
- Checklist uji perangkat Phase 3 ditambahkan di `docs/PHASE-3-TESTING.md`.

### Notes

- Build dan test lokal tidak dapat dijalankan di Termux tanpa Android SDK. GitHub Actions run `47591540886` lulus: kompilasi, unit test, lint, export/upload Room schema, dan build debug APK.
- Header spoofing hanya untuk media publik. Tidak ada cookie, token, CAPTCHA, DRM, atau autentikasi yang dilewati.

## [0.2.0] - 2026-12-05 (Phase 9)

### Changed

- Rebranding penuh dari DOLO menjadi MediaRo.
- Application ID dan namespace berubah dari `id.prasetyoaldo.dolo` menjadi `id.my.mediaro`.
- Paket Kotlin dipindahkan ke `id.my.mediaro` dan kelas berprefiks `Dolo` diganti menjadi `MediaRo`.
- Root project Gradle menjadi `MediaRo`.
- Folder unduhan menjadi `Download/MediaRo/`.
- Kanal notifikasi, group notifikasi, extra intent, kunci Android Keystore, dan nama database diselaraskan dengan MediaRo.
- Schema Room dipindahkan ke direktori canonical `MediaRoDatabase` tanpa perubahan isi schema.
- Workflow CI memverifikasi identitas `id.my.mediaro`, versionCode `2`, dan versionName `0.2.0`.
- README, dokumentasi Phase 9, ADR, dan changelog ditambahkan.
- Remote repository diarahkan ke `https://github.com/prasetyoaldo188-dev/MediaRo.git`.

### Added

- `docs/PHASE-9-MEDIARO.md` untuk arsitektur, provider, lifecycle unduhan, storage, keamanan, testing, dan keterbatasan.
- `docs/adr/0001-kotlin-only-core.md` untuk keputusan Kotlin-only.
- `docs/adr/0002-no-third-party-extractor.md` untuk keputusan tanpa layanan ekstraksi pihak ketiga.
- `CHANGELOG.md`.

### Notes

- MediaRo adalah aplikasi baru di Android karena applicationId berubah. Instalasi DOLO tidak di-upgrade in-place dan data lama tidak dibaca otomatis.
- Tidak ada perubahan perilaku pada batas keamanan, state machine unduhan, atau kontrak provider.
- Build dan test lokal tidak dapat dijalankan di Termux tanpa Android SDK. Verifikasi build bergantung pada GitHub Actions.

## [0.1.0] - Phase 1 sampai Phase 8

### Added

- Fondasi aplikasi Android Kotlin dengan Jetpack Compose dan Material 3.
- Penyimpanan lokal Room dan Preferences DataStore.
- Pemantauan konektivitas dan fondasi HTTP khusus HTTPS.
- Deteksi URL, katalog platform, dan penerimaan tautan dari Android Sharesheet.
- Scraper metadata publik per platform dengan aturan satu website satu file.
- Ekstraksi referensi media publik.
- Download manager dengan antrean, progres, pause, resume, retry, cancel, delete, recovery, notifikasi, dan outbox pembersihan.
- Penyimpanan MediaStore dan Storage Access Framework.
- Enkripsi URL sumber dengan Android Keystore.
- CI Android, CodeQL, dan Dependabot.
