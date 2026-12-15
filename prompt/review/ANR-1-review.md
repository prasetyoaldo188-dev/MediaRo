# Prompt Review ANR 1 — 2026-12-15

## 1. Konteks
- Proyek: MediaRo (Android native, Kotlin, Jetpack Compose).
- Root proyek: folder `MediaRo/`.
- Branch aktif: `feature/ui-redesign`.
- Fase terakhir selesai: M1 fix (1080p muncul), M3 fix (duplikat), M2 instrumentasi.
- Uji perangkat terakhir (2026-12-15, screenshot):
  - Dua unduhan berjalan: `tiktok-uba4afed4-720p.mp4` (2.0 MB) dan `tiktok-uba4afed4-1080p.mp4` (22.3 MB).
  - 720p berstatus `Dijeda · 1% · 39 KB / 2.0 MB`.
  - 1080p berstatus `Mengunduh media · 1% · 255 KB / 22.3 MB`.
  - Dialog ANR `MediaRo tidak menanggapi` muncul.
  - ANR muncul saat progress masih 1%, bukan di 100%.
  - Kecepatan koneksi HP: 22 Mbps. File 22.3 MB idealnya selesai < 15 detik.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG mengubah kode apa pun di fase ini.
- DILARANG menjalankan `./gradlew assembleDebug`.
- DILARANG commit.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- Kalau butuh data yang tidak tersedia, tulis `PERLU DATA: <nama>` di laporan.
- Tulis laporan ke `prompt/laporan/ANR-1-review.md`.
- Setelah menulis laporan, berhenti dan kirim isi file ke user.

## 3. Gejala & Fakta

### ANR
- Dialog `MediaRo tidak menanggapi` muncul saat 1080p di progress 1% (255 KB dari 22.3 MB).
- Proses unduhan di background masih jalan, tapi UI tidak merespons sentuhan.

### Status Dijeda
- 720p berstatus `Dijeda` di 1% (39 KB dari 2.0 MB).
- User tidak yakin apakah dia yang menjeda atau sistem yang menjeda otomatis.

### Kecepatan
- 1080p hanya 255 KB dalam waktu yang cukup lama (sampai ANR muncul).
- 22 Mbps = ~2.75 MB/s. 50 KB/s = 55x lebih lambat.
- Ada bottleneck di jalur progress, bukan di network.

## 4. Investigasi Wajib

Baca file berikut dan jawab semua pertanyaan.

### Bagian A — Progress Callback ke UI

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

1. Di loop `while (input.read(buffer) != -1)`, apakah ada pemanggilan ke `Handler(Looper.getMainLooper()).post`, `runOnUiThread`, `withContext(Dispatchers.Main)`, atau `viewModelScope.launch`? Sebut nomor baris.
2. Kalau ada, seberapa sering dipanggil? Per chunk (per 64 KB) atau sudah di-throttle?
3. Kalau tidak ada di loop, di mana progress dikirim ke UI? Sebut nama fungsi dan nomor baris.
4. Sebutkan frekuensi pemanggilan progress ke UI (per byte, per chunk, per 500ms, per 1%).

### Bagian B — Room Update per Progress

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`
**File:** `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`
**File:** `app/src/main/java/id/my/mediaro/data/local/database/DownloadTaskDao.kt`

5. Di loop unduhan, apakah ada pemanggilan `repository.updateProgress(...)` atau `dao.updateProgress(...)`? Sebut nomor baris.
6. Apakah dipanggil per chunk, per 500ms, per 1%, atau frekuensi lain?
7. Apakah fungsi `updateProgress` di DAO adalah `suspend` atau blocking?
8. Apakah `updateProgress` di repository dibungkus `runBlocking` atau langsung `withContext(Dispatchers.IO)`?
9. Apakah di `updateProgress` ada trigger yang menyebabkan seluruh daftar task di-query ulang (`observeAll`) dan diproses?

### Bagian C — Finalization / MediaStore

**File:** `app/src/main/java/id/my/mediaro/data/download/storage/AndroidDownloadStorage.kt`

10. Cari semua pemanggilan `MediaStore.Downloads.EXTERNAL_CONTENT_URI`, `ContentResolver.insert`, `MediaScannerConnection.scanFile`.
11. Apakah semuanya di dalam `withContext(Dispatchers.IO)`? Sebut nomor baris.
12. Apakah ada `runBlocking` di file ini? Sebut nomor baris.

### Bagian D — runBlocking & Main Thread di Seluruh Jalur Download

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`
**File:** `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`
**File:** `app/src/main/java/id/my/mediaro/data/download/storage/AndroidDownloadStorage.kt`
**File:** `app/src/main/java/id/my/mediaro/data/download/http/OkHttpDownloadTransport.kt`

13. Cari semua kata `runBlocking`. Sebut file dan nomor baris. Jelaskan konteksnya.
14. Cari semua `Dispatchers.Main` atau `MainScope`. Sebut file dan nomor baris.
15. Cari semua `Looper.getMainLooper()` atau `Handler(`. Sebut file dan nomor baris.

### Bagian E — UI Collection & Recomposition

**File:** `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`
**File:** `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsViewModel.kt`

16. Bagaimana UI meng-collect state task? `collectAsStateWithLifecycle` atau `collectAsState`?
17. Apakah ada `sample(500)` atau throttle di ViewModel sebelum UI collect?
18. Apakah setiap update progress memicu recomposition seluruh layar atau hanya item yang berubah?
19. Apakah `LazyColumn`/`Column` di UI memakai `key` stabil? Sebut nomor baris.
20. Apakah ada `animateItem()` di item unduhan? Kalau ya, apakah ini memicu recomposition saat progress berubah?

### Bagian F — Status Dijeda Otomatis

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`
**File:** `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`

21. Cari semua pemanggilan yang mengubah status menjadi `PAUSED`.
22. Dalam kondisi apa status `PAUSED` di-set? Sebutkan kondisi pemicu dan nomor baris.
23. Apakah ada logika auto-pause saat ada error jaringan (403/429/timeout)?
24. Apakah ada logika auto-pause saat ada dua task berjalan bersamaan?
25. Apakah ada logika auto-pause saat `re-scrape` (auto-refresh URL) berjalan?

## 5. Output Wajib

Tulis ke `prompt/laporan/ANR-1-review.md`:

```markdown
# Review ANR 1 — 2026-12-15

## Bagian A — Progress Callback
- Jawaban 1-4: ...
- Temuan: ...

## Bagian B — Room Update per Progress
- Jawaban 5-9: ...
- Temuan: ...

## Bagian C — Finalization / MediaStore
- Jawaban 10-12: ...
- Temuan: ...

## Bagian D — runBlocking & Main Thread
- Jawaban 13-15: ...
- Temuan: ...

## Bagian E — UI Collection & Recomposition
- Jawaban 16-20: ...
- Temuan: ...

## Bagian F — Status Dijeda Otomatis
- Jawaban 21-25: ...
- Temuan: ...

## Root Cause ANR (definitif, bukan dugaan)
...

## Root Cause Dijeda Otomatis (definitif, bukan dugaan)
...

## File yang Harus Diubah untuk Fix
- <file>: <perubahan yang perlu>

## PERLU DATA
- <kalau ada data yang tidak tersedia dari kode>
```

Setelah menulis file, berhenti. Kirim isi file ke user.