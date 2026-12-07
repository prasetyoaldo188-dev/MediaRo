# Phase 12: Premium UX dan Pemutar Media

Status: **IMPLEMENTED secara kode, belum diverifikasi build/CI/device.**

Branch: `feature/premium-mediastore-overhaul`
Version: `0.3.0` (`versionCode 3`)

## Tujuan

Meningkatkan MediaRo dari alur unduh dasar menjadi pengalaman yang lebih cepat, jelas, dan nyaman tanpa mengorbankan batas keamanan: tema, motion, clipboard, batch, kualitas pintar, pemutar in-app, cache gambar, pemulihan crash, dan kesiapan rilis R8.

## Perubahan utama

### Tahap 1 God-Tier: tema, Beranda, dan pratinjau

- Dynamic Color hanya dipakai di API 31+; perangkat lama memakai fallback premium Ocean (terang) atau Midnight (gelap).
- Beranda memakai header gradien, search bar mengambang, satu kartu hero media, shimmer saat memuat, serta empty/error/offline state.
- Kandidat video di bawah 720p dibuang dari pilihan hero; duplikat resolusi dinormalisasi oleh `HeroMediaSelector`.
- Pemilihan kualitas memakai `ModalBottomSheet`; audio-only dan gambar ditangani sebagai jenis kualitas terpisah.
- Pratinjau video memakai Media3 ExoPlayer dan berhenti otomatis setelah 5 detik. Tombol unduh tetap menjadi aksi utama.
- Mode massal tetap tersedia lewat menu tambahan agar alur utama tetap satu tautan.

### Tema dan motion

- `ThemePalette` baru: `DYNAMIC`, `OCEAN`, `MIDNIGHT`, `SUNSET`.
- `MediaRoTheme(themeMode, themePalette, content)` memilih skema warna dan extended colors.
- Preferensi palet dan `smartQuality` disimpan di Preferences DataStore.
- `MediaRoMotion` menyediakan press scale, shimmer, loading ring, dan success badge.
- Bottom bar memakai glass surface, indikator terpilih, haptic, dan animasi tekan.
- Tombol utama memberi haptic dan press scale.

### Clipboard dan batch

- `ClipboardUrlDetector` memeriksa clipboard secara lokal, tanpa jaringan.
- `MainActivity` mendeteksi URL clipboard saat aplikasi kembali fokus dan menampilkan snackbar aksi "Periksa".
- `HomeViewModel` mendukung `scrapeBatch` hingga 12 URL unik, progres, cancel, dan reset.
- `HomeScreen` menyediakan mode massal, hasil per item, unduh semua kandidat terbaik, serta kartu offline dengan retry.

### Kualitas pintar dan pemutar

- `SmartQualitySelector` memilih video di atas gambar/audio, resolusi tertinggi, lalu bitrate/ukuran.
- Kandidat manifest, preview, dan DRM ditolak oleh `DownloadEligibility`.
- Tombol "Unduh kualitas terbaik" hanya muncul untuk kandidat eligible.
- `MediaRoPlayerScreen` memakai Media3 ExoPlayer dengan kontrol kustom, slider, gestur kecerahan/volume, lompat 10 detik, ketuk dua kali 5 detik, serta overlay error dan retry.
- File video/audio dibuka in-app; format lain memakai chooser eksternal.

### Ketahanan dan rilis

- `CrashHandler` menulis laporan terbatas dan membuka `CrashActivity` di proses `:crash`.
- `MediaRoApplication` tidak menginisialisasi container di proses crash pada API 28+.
- Coil memakai `VideoFrameDecoder`, memory cache 22%, dan disk cache 256 MB.
- Foreground service unduhan memakai wake lock dengan timeout suppression dan pelepasan di `onDestroy`.
- Release memakai R8, resource shrinking, dan signing config dari environment variable.
- CI dan `AppIdentityTest` diselaraskan ke `0.3.0` / `3`.

## Pengujian yang ditambahkan

- `SmartQualitySelectorTest`: prioritas media, penolakan manifest/preview/DRM, pemilihan per tipe, ringkasan kualitas.
- `HeroMediaSelectorTest`: filter video di bawah 720p, deduplikasi resolusi, audio-only, gambar, dan hasil gagal.
- `HomeViewModelTest`: batch unik, progres, batas 12 URL, publikasi hero, dan pembersihan hero saat reset.
- `ThemePreferencesDataSourceTest`: default palet/kualitas pintar, round-trip palet, dan penonaktifan kualitas pintar.

## Verifikasi

| Tahap | Status |
|---|---|
| Build lokal | Gagal sebelum kompilasi: `SDK location not found. Define a valid SDK location...` (Android SDK tidak tersedia di Termux/aarch64). |
| Static check | `git diff --check` bersih; `strings.xml` valid; semua referensi `R.string`/`R.drawable` yang dipakai file Kotlin utama ditemukan. |
| Unit test | Belum dijalankan; Gradle berhenti pada resolusi SDK sebelum task test. |
| Lint | Belum dijalankan. |
| CI | Belum dijalankan; perubahan belum di-commit/push. |
| Live test | Belum. |
| Device test (Redmi 13) | Belum. |

Jangan menaikkan status fitur ke `CI_VERIFIED`, `LIVE_TESTED`, atau `DEVICE_TESTED` sebelum bukti nyata tersedia.

## Keterbatasan

- Paging 3 dan Lottie belum ditambahkan. Daftar Unduhan/File masih memakai `Column` + `verticalScroll`.
- Permission rationale khusus belum dibuat; permintaan izin masih memakai alur launcher yang ada.
- Release workflow masih memakai signing eksternal setelah `assembleRelease`; belum mengunggah ke GitHub Releases secara otomatis.
- `docs/DEVICE-VISUAL-TESTING.md` belum diperbarui dengan hasil tangkapan layar Phase 12.
- Beberapa file baru belum melalui review kompilasi nyata.

## Langkah berikutnya

1. Commit dan push branch fitur agar GitHub Actions menjalankan unit test, compile instrumented test, lint, dan build debug APK.
2. Perbaiki error kompilasi/lint yang muncul dari CI.
3. Jalankan live test scraper dan unduhan, lalu device test di Redmi 13.
4. Perbarui dokumen visual testing dengan hasil nyata.
5. Evaluasi Paging 3 dan Lottie setelah baseline CI hijau.
