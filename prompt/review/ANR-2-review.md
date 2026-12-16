# Prompt Review ANR 2 — 2026-12-16

## 1. Konteks
- Proyek: MediaRo (Android native, Kotlin, Jetpack Compose).
- Root proyek: folder `MediaRo/`.
- Branch aktif: `feature/ui-redesign`.
- Fase terakhir: Fix ANR-1 (progress tracker, cache URL, requeue).
- Uji perangkat (2026-12-15, screenshot):
  - Unduhan `tiktok-uba4afed4-1080p.mp4` (22.3 MB) berjalan normal sampai 96% (21.5 MB / 22.3 MB).
  - Pada 96%, muncul dialog ANR "MediaRo tidak menanggapi".
  - Setelah user menekan "Tunggu", status berubah menjadi "Dijeda", dan tombol lanjut tidak bisa diklik.
  - ANR terjadi di akhir unduhan (bukan di 1% seperti sebelumnya).

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG mengubah kode di fase review.
- DILARANG menjalankan `./gradlew assembleDebug`.
- DILARANG commit.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- Kalau butuh data tidak tersedia, tulis `PERLU DATA: <nama>` di laporan.
- Tulis laporan ke `prompt/laporan/ANR-2-review.md`.
- Setelah menulis laporan, berhenti dan kirim isi file ke user.

## 3. Investigasi Wajib

Baca file berikut dan jawab semua pertanyaan.

### Bagian A — Fase Finalisasi File di DownloadEngine.kt

File: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

1. Cari kode yang dijalankan setelah loop `while (input.read(buffer) != -1)` selesai (setelah semua byte tertulis). Sebutkan baris.
2. Apakah ada pemanggilan `FileDescriptor.sync()`, `FileOutputStream.flush()` atau `close()` yang dilakukan di luar `withContext(Dispatchers.IO)`?
3. Apakah ada operasi `renameTo` atau pemindahan file `.part` ke final? Apakah operasi ini dibungkus `withContext(Dispatchers.IO)`?
4. Apakah ada pemanggilan `MediaStore` atau `ContentResolver.insert` di jalur finalisasi? Apakah dibungkus `withContext(Dispatchers.IO)`?
5. Apakah ada pemanggilan `MediaScannerConnection.scanFile`? Apakah dijalankan di main thread?
6. Apakah semua operasi di atas (fsync, rename, MediaStore) dijalankan dalam blok `withContext(NonCancellable + ioDispatcher)`?

### Bagian B — Status "Dijeda" dan Tombol Lanjut

File: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`
File: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsViewModel.kt`
File: `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`

7. Di `DownloadsScreen`, bagaimana status "Dijeda" dipetakan? Apakah dari `DownloadStatus.PAUSED`?
8. Di `DownloadsViewModel`, apakah ada fungsi `pause` atau `requeue` yang dipanggil saat ANR? Sebutkan baris.
9. Di `DownloadCoordinator`, saat `requeue` dipanggil, status apa yang di-set? Apakah `QUEUED`? Sebutkan baris.
10. Apakah ada kemungkinan `requeue` gagal (misalnya karena `canPause` false, task null, atau exception) sehingga status tetap `PAUSED`?
11. Apakah tombol lanjut di UI (`DownloadsScreen`) memeriksa status `QUEUED` atau `PAUSED`? Sebutkan kode dan baris.
12. Mengapa tombol lanjut tidak bisa diklik setelah ANR? Apakah ada state `isProcessing` atau `isPaused` yang tidak di-reset?

### Bagian C — ProgressTracker dan State UI

File: `app/src/main/java/id/my/mediaro/data/download/ProgressTracker.kt`
File: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`

13. Di `DownloadsScreen`, apakah progress per item diambil dari `ProgressTracker` (in-memory) atau dari `task.downloadedBytes`?
14. Setelah ANR, apakah `ProgressTracker` masih menyimpan progress untuk task tersebut? Jika ya, apakah UI masih menampilkan progress 96% meskipun statusnya `PAUSED`?
15. Apakah ada mekanisme untuk membersihkan `ProgressTracker` saat task di-requeue atau pause?

## 4. Output Wajib

Tulis ke `prompt/laporan/ANR-2-review.md`:

```markdown
# Review ANR 2 — 2026-12-16

## Bagian A — Finalisasi File
- Jawaban 1-6: ...
- Temuan: ...

## Bagian B — Status Dijeda & Tombol Lanjut
- Jawaban 7-12: ...
- Temuan: ...

## Bagian C — ProgressTracker & State UI
- Jawaban 13-15: ...
- Temuan: ...

## Root Cause ANR di 96% (definitif, bukan dugaan)
...

## Root Cause Tombol Lanjut Tidak Bisa Diklik (definitif, bukan dugaan)
...

## File yang Harus Diubah untuk Fix
- <file>: <perubahan yang perlu>

## PERLU DATA
- <kalau ada>
```

Setelah menulis file, berhenti. Kirim isi file ke user.