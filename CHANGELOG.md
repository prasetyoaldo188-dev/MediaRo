# Changelog

Semua perubahan penting pada MediaRo dicatat di sini. Format mengikuti Keep a Changelog dan versi mengikuti Semantic Versioning.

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

- Build dan test lokal tidak dapat dijalankan di Termux tanpa Android SDK; verifikasi kompilasi, unit test, lint, dan instrumented migration test menunggu GitHub Actions.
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
