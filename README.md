# MediaRo - Downloader & Player

MediaRo adalah aplikasi Android modern untuk mengunduh media (TikTok) dan memutar video/audio dengan fitur XPlayer-style. Semua pemeriksaan tautan dan pemrosesan file dilakukan di perangkat.

## Fitur Utama

- **UI Glassmorphism Navy & Orange** — antarmuka Jetpack Compose dengan tema gelap/terang dan aksen oranye.
- **Pemilihan kualitas dinamis** — HD, SD (Tanpa Watermark), dan Audio MP3, dengan opsi kualitas default Terbaik atau Hemat data.
- **Pemutar video XPlayer-style** — gesture kecerahan di sisi kiri, volume di sisi kanan, ketuk dua kali untuk lompat, Picture-in-Picture, dan background playback lewat Media3.
- **File Saya** — daftar unduhan lokal dengan pencarian, filter, pengurutan, pratinjau, berbagi, ekspor, dan hapus.
- **Anti-double download** — tombol unduhan dikunci saat permintaan berjalan dan file yang sudah selesai dipakai ulang.
- **Unduhan latar belakang** — notifikasi progres, resume, dan pemulihan unduhan yang terputus.
- **Pilihan penyimpanan** — simpan ke Galeri atau folder aplikasi, diatur dari halaman Pengaturan.

## Teknologi

- Kotlin
- Jetpack Compose
- Media3 ExoPlayer
- Coil 3
- OkHttp
- jsoup
- Room, DataStore, dan WorkManager/JobScheduler untuk unduhan

## Cara Build

### Termux

Prasyarat: JDK 17, Android SDK, dan Gradle wrapper sudah tersedia.

```bash
git clone https://github.com/prasetyoaldo188-dev/MediaRo.git
cd MediaRo
./gradlew assembleDebug
```

APK debug berada di `app/build/outputs/apk/debug/app-debug.apk`.

### Android Studio

1. Buka folder proyek di Android Studio.
2. Tunggu Gradle sync selesai.
3. Pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

### GitHub Actions

Workflow `.github/workflows/android_build.yml` berjalan otomatis pada setiap push ke branch `main` dan dapat dijalankan manual melalui `workflow_dispatch`.

Workflow menggunakan JDK 17 Temurin, Gradle setup action, menjalankan `./gradlew assembleDebug`, lalu mengunggah APK sebagai artifact bernama **MediaRo-Debug-APK**.

## Struktur Singkat

```text
MediaRo/
├── .github/workflows/
│   ├── android_build.yml
│   ├── android-release.yml
│   └── codeql.yml
├── app/
│   └── src/main/
│       ├── java/id/my/mediaro/
│       └── res/
├── gradle/
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## Lisensi

Proyek ini dibuat untuk penggunaan pribadi. Pastikan Anda mematuhi hak cipta dan ketentuan layanan platform sumber media.
