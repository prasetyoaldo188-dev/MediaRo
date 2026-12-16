# Prompt Fix ANR 3 — 2026-12-16

## 1. Konteks
- Baca `prompt/laporan/ANR-3-review.md` sebagai dasar fix.
- Root cause ANR (definitif):
  - `PROGRESS_BACKUP_STEP = 10` (DownloadEngine.kt:1435) memicu `repository.updateProgress` tiap 10%.
  - Setiap `updateProgress` memanggil `decryptedCache.remove(id)` dua kali (DownloadTaskRepositoryImpl.kt:136 dan 145), memaksa re-decrypt URL via Android Keystore.
  - Room `observeAll()` invalidate seluruh tabel `download_tasks`, repository emit list baru, UI recompose root setiap 10%.
  - Untuk file 22 MB @ 2.75 MB/s, 1 backup per 0.8 detik = 10x recompose dalam 8 detik.
- Branch aktif: `feature/ui-redesign`.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- DILARANG menambah dependency baru.
- DILARANG commit.
- Tulis laporan ke `prompt/laporan/ANR-3-fix.md`.

## 3. Fix 1 — Backup Room Hanya Interval Waktu

### Target
`repository.updateProgress` dipanggil hanya:
- Setiap 30 detik (backup periodik untuk resume setelah app di-kill).
- Saat status berubah (pause, complete, fail).
- Saat update akhir 100%.

Progress real-time di UI dibaca dari `ProgressTracker` (in-memory, sudah throttled 100ms dari ANR-2).

### File 1: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

**Ubah konstanta (sekitar baris 1435):**

Hapus `PROGRESS_BACKUP_STEP` atau ubah ke angka yang sangat besar agar tidak pernah tercapai dari step persen:

```kotlin
private const val PROGRESS_BACKUP_INTERVAL_MILLIS = 30_000L
// Hapus PROGRESS_BACKUP_STEP — backup hanya berbasis waktu
```

**Ubah kondisi `shouldBackup` (sekitar baris 827-835):**

Ganti:
```kotlin
val shouldBackup = backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS ||
    (percent != null && percent - lastBackedUpPercent >= PROGRESS_BACKUP_STEP)
```

Menjadi:
```kotlin
val shouldBackup = backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS
```

Hapus juga variabel `lastBackedUpPercent` (tidak dipakai lagi) dan inisialisasinya di sekitar baris 772.

Biarkan update akhir di sekitar baris 906 (`repository.updateProgress` setelah loop selesai) — itu penting untuk backup final saat complete.

### Kriteria PASS Fix 1
- `PROGRESS_BACKUP_STEP` dihapus atau tidak dipakai.
- Kondisi `shouldBackup` hanya cek `backupNow - lastBackupAt >= 30_000L`.
- `lastBackedUpPercent` dihapus.
- Update akhir setelah loop (baris ~906) tetap ada.
- Snippet per bagian ditunjukkan di laporan.

## 4. Fix 2 — Cache URL Terdekripsi Tidak Dihapus Saat Progress Update

### Target
Cache URL terdekripsi dipisah dari cache `DownloadTask` lengkap. Cache URL tidak dihapus saat `updateProgress` atau `updateStatus` (ciphertext URL tidak berubah). Hanya dihapus saat `updateSource` (URL berubah).

### File 1: `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`

**Pisahkan dua cache:**

1. Cache URL terdekripsi dengan kunci ciphertext (string):

```kotlin
private val decryptedUrlCache = ConcurrentHashMap<String, String>()

private fun decryptUrlCached(ciphertext: String, iv: String, version: Int): String {
    val key = "$version|$iv|$ciphertext"
    return decryptedUrlCache.getOrPut(key) {
        urlCipher.decrypt(ciphertext, iv, version)
    }
}
```

2. Cache `DownloadTask` lengkap (existing `decryptedCache`) hanya untuk metadata yang jarang berubah. Ganti nama menjadi `taskCache` untuk kejelasan.

**Di `mapEntity` / `toDomain` (sekitar baris 304-345):**

Ganti pemanggilan `urlCipher.decrypt(...)` dengan `decryptUrlCached(...)`:

```kotlin
// Sebelum:
val sourceUrl = urlCipher.decrypt(entity.encryptedSourceUrl, entity.urlIv, entity.encryptionVersion)

// Sesudah:
val sourceUrl = decryptUrlCached(
    entity.encryptedSourceUrl,
    entity.urlIv,
    entity.encryptionVersion,
)
```

Lakukan untuk semua pemanggilan decrypt di file ini (sourceUrl, fallbackUrls, dll).

**Di `updateProgress` (sekitar baris 128-146):**

Hapus kedua pemanggilan `decryptedCache.remove(id)` / `taskCache.remove(id)`. Tidak perlu — cache URL pakai kunci ciphertext yang tidak berubah saat progress update.

Update flow:
```kotlin
override suspend fun updateProgress(
    id: String,
    downloadedBytes: Long,
    totalBytes: Long?,
) {
    // Tidak perlu invalidate decryptedUrlCache
    // taskCache (jika masih dipakai untuk metadata) boleh di-update atau dihapus
    // tapi karena progress tidak mengubah URL/metadata, boleh tidak dihapus
    taskCache.remove(id)
    dao.updateProgress(id, downloadedBytes, totalBytes)
    // Hapus baris taskCache.remove(id) yang kedua (post-update)
}
```

`decryptedUrlCache` **tidak** dihapus di sini. `taskCache` boleh dihapus karena metadata task (misal `downloadedBytes`) akan berbeda — itu wajar.

**Di `updateSource` (saat URL berubah):**

Setelah update DB, hapus dari `decryptedUrlCache` entri yang cocok dengan ciphertext lama. Karena `decryptedUrlCache` berkunci ciphertext, saat entity baru punya ciphertext berbeda, cache miss otomatis → decrypt baru. Tidak perlu explicit remove. Cukup `taskCache.remove(id)`.

**Di `complete` (setelah unduhan selesai):**

Jika di `complete` source URL di-clear (review ANR-1 bilang sourceUrl jadi kosong saat complete), maka ciphertext berubah. Cache lama tidak akan match key baru → miss → decrypt baru (untuk empty URL, return empty string). Tidak perlu explicit clear.

### Kriteria PASS Fix 2
- `decryptedUrlCache: ConcurrentHashMap<String, String>` ada, key adalah gabungan version + iv + ciphertext.
- `decryptUrlCached` fungsi ada dan dipanggil di semua jalur decrypt URL.
- `updateProgress` tidak memanggil `decryptedUrlCache.remove(...)`.
- `updateProgress` tidak memanggil `taskCache.remove(...)` (kalau `taskCache` dipakai untuk metadata lengkap). Kalau `taskCache` masih dipakai, cukup satu kali removal saat metadata berubah.
- Snippet untuk setiap file ditunjukkan.

## 5. Opsional — Kurangi Recomposition Root

### Target
Kalau setelah Fix 1 + Fix 2 masih ada lag (bukan ANR, tapi recomposition berat), baru lakukan ini. Kalau tidak ada keluhan, skip.

### File: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`

- Bungkus perhitungan `filtered` dan `tasks.count` dengan `derivedStateOf` agar hanya recompute saat input benar-benar berubah.
- Pastikan `DownloadTaskRow` menerima parameter stabil (data class `@Immutable` atau `Immutable`).

Kalau Anda ragu, SKIP bagian ini dan catat di laporan sebagai "opsional, akan diukur setelah uji".

## 6. Verifikasi

- Jalankan `./gradlew assembleDebug`. Kalau error, perbaiki sampai sukses.
- Jalankan unit test: `DownloadEngineTest`, `DownloadCoordinatorTest`.
- Jangan commit.

## 7. Output Wajib

Tulis ke `prompt/laporan/ANR-3-fix.md`:

```markdown
# Fix ANR 3 — 2026-12-16

## Fix 1 — Backup Hanya Interval
- File diubah: DownloadEngine.kt
- Konstanta baru / dihapus: ...
- Kondisi shouldBackup baru: ...
- Status: PASS / FAIL
- Snippet: (5-10 baris)

## Fix 2 — Cache URL Terdekripsi
- File diubah: DownloadTaskRepositoryImpl.kt
- Cache baru: decryptedUrlCache
- updateProgress: tidak hapus decryptedUrlCache
- Status: PASS / FAIL
- Snippet: (5-10 baris)

## Opsional — Recomposition
- Dikerjakan / Dilewati
- Alasan: ...

## Build
- assembleDebug: SUCCESS / FAIL
- Unit test: PASS / FAIL (sebut nama test)

## PERLU DATA
- <kalau ada>
```

Setelah menulis file, berhenti. Kirim isi file ke user.