# MediaRo - Downloader & Player

MediaRo adalah aplikasi Android untuk mengunduh media (TikTok) dan memutar video/audio dengan pengalaman XPlayer-style. Pemeriksaan tautan, pengambilan media, dan pemrosesan file dilakukan di perangkat.

## Fitur Utama

- **Desain Navy & Orange** — antarmuka Jetpack Compose dengan glassmorphism, aksen oranye, serta mode terang, gelap, dan sistem.
- **Pemilihan kualitas** — HD tanpa watermark, SD tanpa watermark, dan Audio MP3, dengan bawaan Terbaik atau Hemat data.
- **Pemutar XPlayer-style** — gesture kecerahan di sisi kiri, volume di sisi kanan, ketuk dua kali untuk lompat, Picture-in-Picture, dan pemutaran latar belakang lewat Media3.
- **File Saya** — daftar unduhan dengan pencarian, filter, pengurutan, pratinjau, berbagi, ekspor, dan hapus.
- **Anti-double download** — permintaan yang sama memakai tugas yang sudah ada, dan tombol unduhan langsung terkunci saat ditekan.
- **Unduhan latar belakang** — notifikasi progres, resume, serta pemulihan unduhan yang terputus.
- **Lokasi simpan fleksibel** — Galeri, folder aplikasi, atau folder pilihan pengguna melalui Storage Access Framework.
- **Dukungan Android 8.0 hingga 14** — `minSdk 26`, `targetSdk 34`, dengan penanganan izin penyimpanan dan notifikasi per versi.

## Teknologi

- Kotlin dan Jetpack Compose
- Media3 ExoPlayer
- Coil 3
- OkHttp dan jsoup
- Room, DataStore, JobScheduler, dan WorkManager

## Cara Build

### Termux

Prasyarat: JDK 17, Android SDK, dan Gradle wrapper.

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

- `.github/workflows/android_build.yml` menjalankan `./gradlew assembleDebug` pada setiap push ke `main` atau lewat `workflow_dispatch`, lalu mengunggah artifact **MediaRo-Debug-APK**.
- `.github/workflows/android-release.yml` membuat APK release bertanda tangan dengan empat secret keystore dan memverifikasi identitas APK sebelum diunggah.

Kedua workflow memakai JDK 17, `platforms;android-37.1`, dan `build-tools;37.0.0`.

## Struktur Singkat

```text
MediaRo/
├── .github/workflows/
│   ├── android_build.yml
│   └── android-release.yml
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

Proyek ini dibuat untuk penggunaan pribadi. Patuhi hak cipta dan ketentuan layanan platform sumber media.
