# Signed Release APK

Dokumen ini menjelaskan cara menyiapkan secrets, membuat signed release APK, memverifikasi hasilnya, dan menerbitkan release. Push tag `v*` menjalankan `android-ci.yml`, yang memanggil `android-release.yml` sebagai reusable workflow lalu menerbitkan release. Build signed manual tersedia melalui `workflow_dispatch` dengan konfirmasi `RELEASE`.

Workflow: `.github/workflows/android-ci.yml` dan `.github/workflows/android-release.yml`

## Prinsip

- Push tag `v*` memicu `android-ci.yml`; job signed release memanggil `android-release.yml`, lalu job publish menerbitkan release.
- Build signed manual berjalan melalui `workflow_dispatch` `android-release.yml` dengan input `RELEASE`.
- Tag rilis harus sama dengan `versionName` di `app/build.gradle.kts` (contoh tag `v0.3.1` untuk `versionName = "0.3.1"`).
- Build, unit test, dan lint dijalankan sebelum signing.
- Push tag `v*` menerbitkan GitHub Release berisi `MediaRo-<tag>.apk` dan file SHA-256. Dispatch manual hanya mengunggah artifact.
- Keystore hanya ditulis ke `$RUNNER_TEMP` selama job berjalan, lalu dihapus pada langkah `always()`.
- Keystore tidak diunggah sebagai artifact dan tidak disimpan di repository.
- Password, key password, dan isi keystore tidak pernah dicetak ke log.
- Artifact yang diunggah hanya signed APK dan file SHA-256.

## Secrets yang diperlukan

Tambahkan empat repository secret berikut melalui **Settings → Secrets and variables → Actions → New repository secret**. Jangan mengirim nilai secret melalui chat atau commit.

| Secret | Isi |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Isi file keystore yang di-encode Base64, satu baris tanpa spasi tambahan |
| `ANDROID_KEYSTORE_PASSWORD` | Password keystore |
| `ANDROID_KEY_ALIAS` | Alias key di dalam keystore |
| `ANDROID_KEY_PASSWORD` | Password key untuk alias tersebut |

Untuk keystore bertipe PKCS12, password key biasanya sama dengan password keystore. Jika berbeda, isi sesuai keystore resmi.

## Jika sudah memiliki keystore resmi

Gunakan keystore yang sudah ada. Jangan membuat key baru untuk applicationId `id.my.mediaro` yang sudah dipakai. Key baru akan menghasilkan fingerprint berbeda dan mencegah pembaruan aplikasi yang sudah terpasang.

Periksa alias dan password tanpa menampilkan isi secret:

```bash
keytool -list -keystore /path/keystore-release.jks -alias <alias>
```

## Jika belum memiliki keystore

Buat satu kali, lalu backup. Perintah berikut hanya contoh; gunakan password kuat dari password manager dan isi identitas yang benar.

```bash
keytool -genkeypair -v \
  -keystore keystore-release.p12 \
  -storetype PKCS12 \
  -alias mediaro \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Jangan menaruh file keystore atau password di repository. `.gitignore` sudah menolak `*.jks`, `*.keystore`, `*.p12`, `*.pem`, dan `keystore.properties`, tetapi tetap periksa sebelum commit.

Backup yang aman:

1. Simpan file keystore dan password di password manager.
2. Simpan minimal dua salinan terenkripsi di lokasi terpisah, misalnya penyimpanan offline dan cloud pribadi terenkripsi.
3. Catat alias, password keystore, dan password key.
4. Jangan membuat ulang keystore jika yang lama masih dapat dipulihkan.
5. Jika kehilangan keystore tanpa Play App Signing, aplikasi tidak dapat diperbarui dengan applicationId yang sama.

## Menyiapkan secret Base64

Linux:

```bash
base64 -w0 keystore-release.p12 > keystore-release.p12.b64
```

macOS:

```bash
base64 -i keystore-release.p12 | tr -d '\n' > keystore-release.p12.b64
```

Tambahkan melalui UI GitHub, atau dengan `gh` tanpa menempelkan secret ke chat:

```bash
gh secret set ANDROID_KEYSTORE_BASE64 --repo prasetyoaldo188-dev/MediaRo < keystore-release.p12.b64
gh secret set ANDROID_KEYSTORE_PASSWORD --repo prasetyoaldo188-dev/MediaRo
gh secret set ANDROID_KEY_ALIAS --repo prasetyoaldo188-dev/MediaRo
gh secret set ANDROID_KEY_PASSWORD --repo prasetyoaldo188-dev/MediaRo
```

Perintah tanpa `< file` akan meminta input secara interaktif. Setelah secret ditambahkan, hapus file `.b64` lokal jika tidak diperlukan.

## Menjalankan workflow

### Opsi A: tag rilis (menerbitkan GitHub Release)

Pastikan versi di `app/build.gradle.kts`, `AppIdentityTest`, dan changelog sudah benar, lalu push tag:

```bash
git tag v0.3.1
git push origin v0.3.1
```

Workflow berjalan otomatis, memverifikasi tag sama dengan `versionName`, membangun dan menandatangani APK, lalu menerbitkan GitHub Release dengan signed APK dan file SHA-256.

### Opsi B: manual (hanya artifact, tanpa release publik)

1. Buka **Actions → Android Signed Release → Run workflow**.
2. Pilih branch `main`.
3. Isi `confirm_release` dengan `RELEASE`.
4. Jalankan.

Atau melalui CLI:

```bash
gh workflow run android-release.yml \
  --repo prasetyoaldo188-dev/MediaRo \
  --ref main \
  -f confirm_release=RELEASE
```

Workflow akan:

1. Memeriksa konfirmasi input `RELEASE` (hanya untuk dispatch manual).
2. Memverifikasi tag sama dengan `versionName` (hanya untuk push tag).
3. Menjalankan unit test dan lint.
4. Membangun release APK tanpa signing dari Gradle.
5. Memeriksa kelengkapan empat secret sebelum menyentuh material signing.
6. Menulis keystore sementara dari secret.
7. Memvalidasi keystore dan alias.
8. Menandatangani APK dengan `apksigner` memakai password dari environment, bukan argumen command line.
9. Memverifikasi signature dengan `apksigner verify`.
10. Memverifikasi applicationId `id.my.mediaro`, versionName, versionCode, label, launcher activity, dan memastikan APK bukan debuggable.
11. Menyimpan artifact `mediaro-release-signed` berisi `MediaRo-<versionName>-<versionCode>-release.apk` dan `.sha256`.
12. Mengunggah artifact `mediaro-release-signed` (tanpa menerbitkan release).
13. Menghapus keystore sementara.

Job publish di `android-ci.yml` kemudian mengunduh artifact, mengganti nama APK menjadi `MediaRo-<tag>.apk`, membuat SHA-256 baru, dan menerbitkan GitHub Release dengan catatan dari `CHANGELOG.md`.

## Memverifikasi artifact

Unduh artifact dari halaman run, lalu:

```bash
sha256sum -c MediaRo-0.3.1-4-release.apk.sha256

apksigner verify --verbose --print-certs MediaRo-0.3.1-4-release.apk

aapt dump badging MediaRo-0.3.1-4-release.apk \
  | grep "package: name='id.my.mediaro'"
```

Nilai versionName dan versionCode mengikuti `app/build.gradle.kts` pada commit yang dibangun. Untuk rilis saat ini keduanya adalah `0.3.1` dan `4`.

## Menerbitkan release

Push tag `v*` yang cocok dengan `versionName` sudah menerbitkan GitHub Release secara otomatis melalui `android-ci.yml`. Jika memakai dispatch manual, artifact tidak dipublikasikan; untuk menerbitkan release, push tag yang sesuai atau buat release manual:

```bash
gh release create v0.3.1 \
  --repo prasetyoaldo188-dev/MediaRo \
  --title "MediaRo v0.3.1" \
  --notes-file CHANGELOG.md \
  MediaRo-v0.3.1.apk \
  MediaRo-v0.3.1.apk.sha256
```

Sesuaikan tag, judul, dan catatan dengan perubahan yang benar. Naikkan `versionCode` sebelum membangun rilis berikutnya.

## Perilaku gagal

| Kondisi | Hasil |
| --- | --- |
| `confirm_release` bukan `RELEASE` | Gagal sebelum checkout |
| Satu atau lebih secret belum diatur | Build release tetap berjalan, lalu gagal sebelum signing dengan nama secret yang hilang; tidak ada artifact |
| Base64 keystore rusak atau kosong | Gagal saat decode |
| Password keystore salah | Gagal saat validasi `keytool` |
| Alias tidak ditemukan | Gagal saat validasi `keytool` |
| Password key salah | Gagal saat `apksigner sign` |
| Signature tidak valid | Gagal saat `apksigner verify` |
| Application ID, versi, label, atau launcher tidak cocok | Gagal saat verifikasi identitas |
| APK debuggable | Gagal saat verifikasi identitas |
| Upload artifact gagal | Job gagal; keystore tetap dihapus |

Jika secrets belum tersedia, workflow boleh ditambahkan ke repository, tetapi tidak ada signed release yang dihasilkan dan tidak ada klaim bahwa signed release berhasil.
