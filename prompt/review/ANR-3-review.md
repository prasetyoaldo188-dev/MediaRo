# Prompt Review ANR 3 — 2026-12-16

## 1. Konteks
- Baca `prompt/laporan/ANR-1-fix.md` dan `prompt/laporan/ANR-2-fix.md` sebagai dasar.
- Uji perangkat (2026-12-16):
  - ANR muncul **setiap kenaikan 10%** progress (5%, 10%, 20%, dst).
  - User tekan "Tunggu", lalu pause, lalu resume. Setelah itu ANR lagi di 10% berikutnya.
  - Kecepatan: 22 Mbps. Video 22.3 MB = ~8 detik = tiap 10% = ~0.8 detik.
  - Hipotesis: `PROGRESS_BACKUP_STEP = 10` di `DownloadEngine.kt` (dari Fix ANR-1) memicu Room invalidation seluruh tabel tiap 10%, menyebabkan seluruh list di-emit ulang dan UI recompose seluruh layar.
- Branch aktif: `feature/ui-redesign`.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG mengubah kode di fase review.
- DILARANG menjalankan `./gradlew assembleDebug`.
- DILARANG commit.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- Tulis laporan ke `prompt/laporan/ANR-3-review.md`.
- Setelah menulis laporan, berhenti dan kirim isi file ke user.

## 3. Investigasi Wajib

Baca file berikut dan jawab tepat.

### Bagian A — Backup Room per 10%

File: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

1. Konstanta `PROGRESS_BACKUP_STEP` dan `PROGRESS_BACKUP_INTERVAL_MILLIS` — berapa nilainya sekarang? Sebut baris.
2. Di loop baca (`DownloadEngine.kt:790-867`), di baris mana `repository.updateProgress` dipanggil untuk backup?
3. Hitung: untuk file 22.3 MB @ 2.75 MB/s, berapa kali `repository.updateProgress` akan dipanggil dalam 8 detik? Berapa kali per 10%?

### Bagian B — Room Invalidation Dampak

File: `app/src/main/java/id/my/mediaro/data/local/database/DownloadTaskDao.kt`
File: `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`

4. `observeAll()` di `DownloadTaskDao` — query Room apa? Sebut baris.
5. Setiap `updateProgress` menginvalidasi `observeAll()`? Room otomatis melakukannya kalau tabel yang sama di-update. Konfirmasi baris.
6. Di `DownloadTaskRepositoryImpl.observeAll()` — apakah ada cache yang mencegah re-decrypt semua URL? Sebut baris dan cara kerjanya.
7. Setelah cache URL ada, apakah `observeAll()` masih emit seluruh list (metadata + progress) atau bisa di-`distinctUntilChanged`?

### Bagian C — UI Recomposition

File: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`

8. Saat `observeAll()` emit seluruh list baru, apakah `DownloadsScreen` recompose seluruh layar atau hanya item yang berubah?
9. `LazyColumn` item `key` pakai apa? Sebut baris.
10. `Modifier.animateItem()` di item unduhan — apakah ini memicu animasi placement saat metadata task berubah (progress update)?
11. `animateFloatAsState` untuk progress bar — saat Room emit list baru (progress sama), apakah animasi restart?
12. Apakah ada `LaunchedEffect` atau `SideEffect` di `DownloadTaskRow` yang terpicu setiap recompose?

### Bagian D — Sumber Beban Lain di Main Thread

File: `app/src/main/java/id/my/mediaro/data/download/DownloadNotificationManager.kt` (kalau ada)
File: `app/src/main/java/id/my/mediaro/data/download/DiagnosticLogger.kt` (kalau ada)

13. `notifyProgress` dipanggil di thread apa? Frekuensi berapa?
14. `DiagnosticLogger.log` — di thread apa dipanggil? Apakah tulis file sinkron (blocking I/O)?
15. Apakah `DiagnosticLogger.log` dipanggil di dalam jalur progress (per chunk atau per backup 10%)?

## 4. Output Wajib

Tulis ke `prompt/laporan/ANR-3-review.md`:

```markdown
# Review ANR 3 — 2026-12-16

## Bagian A — Backup Room per 10%
- Jawaban 1-3: ...
- Temuan: ...

## Bagian B — Room Invalidation Dampak
- Jawaban 4-7: ...
- Temuan: ...

## Bagian C — UI Recomposition
- Jawaban 8-12: ...
- Temuan: ...

## Bagian D — Sumber Beban Lain di Main Thread
- Jawaban 13-15: ...
- Temuan: ...

## Root Cause ANR Setiap 10% (definitif, bukan dugaan)
...

## File yang Harus Diubah untuk Fix
- <file>: <perubahan yang perlu>
```

Setelah menulis file, berhenti. Kirim isi file ke user.