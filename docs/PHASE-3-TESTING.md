# Phase 3 - Checklist Uji Perangkat (CI Verification, Room v5, Edge Cases)

Dokumen ini adalah prosedur verifikasi manual di perangkat Android fisik untuk perubahan Phase 3:
BrowserHeaderInterceptor, fallback URL, Room v5, dan perbaikan duplikasi task.

Jangan menandai **PASS** tanpa bukti nyata (tangkapan layar, logcat, atau catatan langkah yang benar-benar dijalankan). Status awal semua skenario adalah **BELUM DIJALANKAN**.

## Status verifikasi

| Item | Status | Bukti |
|---|---|---|
| Android CI commit `8bfd74c` | LULUS | GitHub Actions run `47589855548` (Build and test) + `47589859943` (CodeQL) |
| CodeQL commit `8bfd74c` | LULUS | GitHub Actions run `47589859943` |
| Schema Room v5 (`5.json`) | Ditambahkan dari artifact CI | `app/schemas/.../5.json` (identityHash `0c86ddc9960f975b59fbe46a87e74a30`) |
| Merge fallback saat task duplikat | Unit test ditambahkan | `DownloadTaskRepositoryTest` |
| Uji perangkat fisik | BELUM DIJALANKAN | Isi tabel hasil di bawah |

## Perangkat target

- Perangkat: Redmi 13 (wajib perangkat fisik, bukan emulator)
- Android: sesuai perangkat
- Application ID: `id.my.mediaro`
- APK uji: artifact `mediaro-debug-apk` dari run CI branch `feature/ssstik-provider-integration` (build setelah Phase 3)
- Tanggal uji: belum diisi
- Penguji: belum diisi

## Persiapan

1. Unduh artifact `mediaro-debug-apk` dari GitHub Actions (tab **Actions** -> run terbaru -> **Artifacts**).
2. Verifikasi identitas APK:
   ```bash
   aapt dump badging app-debug.apk | grep "package: name='id.my.mediaro'"
   # Harus menampilkan versionCode='2' dan versionName='0.2.0'
   ```
3. Pasang di perangkat:
   ```bash
   adb install -r app-debug.apk
   ```
4. Aktifkan logcat untuk aplikasi:
   ```bash
   adb logcat -c
   adb logcat | grep -iE "mediaro|DownloadEngine|Room|SQLite"
   ```
5. Siapkan minimal satu tautan video TikTok publik yang valid dan masih dapat diakses tanpa login.

---

## A. Unduhan video TikTok (verifikasi BrowserHeaderInterceptor menembus 403)

Tujuan: memastikan header `User-Agent`/`Accept`/`Accept-Language`/`Referer` ditambahkan untuk host media TikTok sehingga CDN tidak menolak dengan 401/403 pada media publik.

Langkah:

1. Buka aplikasi, pilih platform **TikTok**.
2. Tempel tautan video TikTok publik, lalu tekan analisis.
3. Pilih kandidat video, lalu mulai unduhan.
4. Amati layar **Unduhan** dan notifikasi:
   - Status harus bergerak `QUEUED` -> `DOWNLOADING` -> `COMPLETED`.
   - Progres byte harus bertambah, bukan langsung berhenti.
5. Buka file hasil dari layar **Files** dan pastikan video dapat diputar.
6. Cek logcat: tidak boleh ada kegagalan `ACCESS_RESTRICTED` berulang pada media publik. Jika ada fallback, catat URL primer dan URL alternatif yang dicoba.

Kriteria lulus:

- Unduhan selesai (`COMPLETED`) dan file dapat dibuka/diputar.
- Ukuran file > 0 dan sesuai format video.
- Tidak ada status `NEEDS_USER_ACTION` untuk media publik yang seharusnya dapat diunduh.

Jika gagal (tetap 401/403):

- Catat status HTTP akhir, host media, dan apakah semua fallback ikut ditolak.
- **Jangan** menyimpulkan interceptor berhasil hanya karena request terkirim. Ambil logcat dan tangkapan layar status `NEEDS_USER_ACTION`.
- Periksa apakah tombol **Salin tautan** dan **Buka di browser** muncul (lihat skenario B).

Hasil: **BELUM DIJALANKAN**

| Aspek | Hasil | Bukti |
|---|---|---|
| Status akhir | | |
| Ukuran file | | |
| File dapat diputar | | |
| Catatan fallback/403 | | |

---

## B. Tombol "Buka di browser" dan "Salin tautan"

Tujuan: memastikan aksi pemulihan pengguna berfungsi saat tautan utama dan fallback ditolak (status `NEEDS_USER_ACTION`).

Cara memunculkan state ini (pilih salah satu):

- Gunakan tautan media yang sudah kedaluwarsa atau ditolak (401/403) sampai engine menyerah.
- Atau simulasikan dengan media yang URL-nya sudah tidak valid.

Langkah:

1. Pada task berstatus `NEEDS_USER_ACTION` di layar **Unduhan**, pastikan tombol **Salin tautan** dan **Buka di browser** terlihat.
2. Tekan **Salin tautan**, lalu tempel di kolom lain (mis. aplikasi catatan atau kolom pencarian browser).
   - Harus tersalin URL sumber yang benar (bukan teks kosong, bukan stack trace).
3. Tekan **Buka di browser**.
   - Browser default harus terbuka menuju URL tersebut.
   - Jika perangkat tidak memiliki browser, harus muncul pesan `Tidak ada browser yang dapat membuka tautan ini.` dan aplikasi tidak crash.
4. Ulangi saat mode gelap dan terang, serta ukuran font besar, untuk memastikan tombol tidak terpotong.

Kriteria lulus:

- Clipboard berisi URL yang benar.
- Browser terbuka ke URL yang benar.
- Tidak ada crash saat tidak ada browser.
- Tombol tidak tertutup keyboard atau terpotong pada font scaling.

Hasil: **BELUM DIJALANKAN**

| Aksi | Hasil | Bukti |
|---|---|---|
| Salin tautan | | |
| Buka di browser | | |
| Tanpa browser default | | |
| Font scaling / dark mode | | |

---

## C. Resume unduhan setelah aplikasi ditutup paksa (migrasi Room v5 aman)

Tujuan: memastikan migrasi `4 -> 5` berjalan, task aktif dipulihkan setelah process death, dan tidak muncul task duplikat.

### C1. Uji upgrade dari database v4 (migrasi)

1. Pasang build lama yang masih memakai Room v4 (artifact debug sebelum Phase 3).
2. Jalankan satu unduhan hingga selesai, dan biarkan satu task dalam keadaan antre/berjalan.
3. Pasang build Phase 3 tanpa menghapus data:
   ```bash
   adb install -r app-debug.apk
   ```
4. Buka aplikasi.
   - Aplikasi tidak boleh crash saat membuka database.
   - Riwayat unduhan lama harus tetap ada.
   - Task aktif harus kembali ke antrean/berjalan.
5. Periksa logcat: tidak boleh ada `IllegalStateException` / `Migration didn't properly handle`.

### C2. Uji process death dan resume

1. Mulai unduhan video yang cukup besar (agar masih berjalan).
2. Paksa tutup aplikasi:
   ```bash
   adb shell am force-stop id.my.mediaro
   ```
3. Buka aplikasi lagi.
4. Verifikasi:
   - Task yang sama muncul kembali (jumlah task tidak bertambah).
   - Progres melanjutkan dari byte terakhir (bukan mulai dari nol), atau dijadwalkan ulang dengan status yang jelas.
   - Tidak ada file parsial ganda di `Download/MediaRo/`.
5. Selesaikan unduhan dan buka file hasilnya.

### C3. Uji install bersih (fresh install)

1. Hapus data/aplikasi lalu pasang ulang APK Phase 3.
2. Jalankan satu unduhan.
   - Database v5 harus dibuat tanpa migrasi dan tanpa crash.

Kriteria lulus:

- Upgrade v4 -> v5 tidak crash dan data lama utuh.
- Process death tidak membuat task duplikat.
- Resume melanjutkan progres atau menandai state dengan benar.
- Fresh install berjalan normal.

Hasil: **BELUM DIJALANKAN**

| Skenario | Hasil | Bukti |
|---|---|---|
| Upgrade v4 -> v5 | | |
| Riwayat lama utuh | | |
| Process death resume | | |
| Tidak ada task duplikat | | |
| Fresh install | | |

---

## D. Verifikasi duplikasi fallback (edge case Phase 3)

Tujuan: memastikan permintaan ulang untuk URL yang sama tidak mengabaikan fallback baru, tetapi menggabungkannya ke task lama.

Ini diverifikasi otomatis oleh unit test (bukan manual):

- `DownloadTaskRepositoryTest.duplicateCreateMergesNewFallbackUrlsIntoExistingTask`
- `DownloadTaskRepositoryTest.duplicateWithoutFallbacksKeepsExistingFallbacks`
- `DownloadTaskRepositoryTest.duplicateMergeExcludesSourceUrlAndRespectsLimit`

Langkah CI/lokal:

```bash
./gradlew --no-daemon testDebugUnitTest --tests "id.my.mediaro.data.repository.DownloadTaskRepositoryTest"
```

Hasil: **BELUM DIJALANKAN** (Android SDK tidak tersedia di lingkungan Termux saat perubahan ini dibuat; verifikasi menunggu CI atau mesin dengan SDK).

Catatan manual (opsional): saat menekan unduh dua kali untuk media yang sama dengan set fallback berbeda, hanya boleh ada satu task di layar **Unduhan**, dan logcat tidak boleh menunjukkan task kedua dibuat.

---

## E. Ringkasan hasil

| Skenario | Status |
|---|---|
| A. Unduhan TikTok + interceptor | BELUM DIJALANKAN |
| B. Salin tautan / buka browser | BELUM DIJALANKAN |
| C. Resume + migrasi Room v5 | BELUM DIJALANKAN |
| D. Merge fallback duplikat | BELUM DIJALANKAN |

## Format laporan bug

Saat ada kegagalan, isi:

- Skenario dan langkah yang dijalankan.
- Status HTTP dan host media (tanpa menyalin token/cookie).
- Status task di aplikasi (`NEEDS_USER_ACTION`, `FAILED`, dsb.).
- Potongan logcat yang relevan (hapus token/cookie/URL bertanda tangan bila ada).
- Tangkapan layar layar **Unduhan** dan pesan error.
- Versi APK (versionCode/versionName) dan build CI run ID.

## Keterbatasan

- Uji perangkat fisik belum dijalankan pada dokumen ini.
- Bukti CI hanya menunjukkan kompilasi, unit test, lint, dan build APK berhasil; CI tidak menjalankan instrumented migration test di perangkat.
- Header browser hanya ditambahkan untuk host media TikTok/Instagram; host lain memakai header default.
