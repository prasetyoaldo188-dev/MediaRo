# Fix ANR 3 - 2026-12-16

## Fix 1 - Backup Hanya Interval
- File diubah: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`
- Konstanta baru / dihapus: `PROGRESS_BACKUP_STEP` dihapus. `PROGRESS_BACKUP_INTERVAL_MILLIS = 30_000L` dipertahankan.
- Variabel dihapus: `lastBackedUpPercent` (deklarasi dan update di blok backup).
- Kondisi shouldBackup baru: `backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS`.
- Update akhir 100% di luar loop tetap ada (`repository.updateProgress` sebelum finalisasi storage).
- Status: PASS
- Snippet:
```kotlin
val backupNow = monotonicTimeMillis()
val shouldBackup = backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS
if (shouldBackup) {
    try {
        outputStream.flush()
    } catch (error: IOException) {
        throw storageFailure(error, "File unduhan tidak dapat ditulis.")
    }
    repository.updateProgress(
        id = task.id,
        downloadedBytes = downloaded,
        totalBytes = totalBytes,
        etag = etag,
        lastModified = lastModified,
        contentType = contentType,
        updatedAtEpochMillis = now,
    )
    lastBackupAt = backupNow
}
```

## Fix 2 - Cache URL Terdekripsi
- File diubah: `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`
- Cache baru: `decryptedUrlCache: ConcurrentHashMap<String, String>` dengan key `"$version|$iv|$ciphertext"`.
- Fungsi baru: `decryptUrlCached(ciphertext, iv, version)` memakai `getOrPut` pada `decryptedUrlCache`.
- Semua jalur decrypt URL memakai `decryptUrlCached` melalui `mapEntity` / `toDomain(::decryptUrlCached)`: `observeAll`, `getById`, `recoverInterrupted`, `getCancelledWithArtifacts`, `mergeFallbackUrls`.
- `decryptedCache` diganti nama menjadi `taskCache`.
- `updateProgress`: tidak menghapus `decryptedUrlCache`. `taskCache.remove(id)` dipanggil satu kali sebelum update DAO, tanpa removal kedua setelah update.
- `updateStatus`, `updateDestination`, `complete`, `clearSourceUrl`, `updateSource`, `delete`: hanya `taskCache.remove(id)`, tidak menghapus `decryptedUrlCache`.
- `updateSource` dan `complete`: ciphertext baru menghasilkan key cache berbeda sehingga otomatis cache miss.
- `clearAll`: membersihkan `taskCache` dan `decryptedUrlCache`.
- Status: PASS
- Snippet:
```kotlin
private val taskCache = ConcurrentHashMap<String, DownloadTask>()
private val decryptedUrlCache = ConcurrentHashMap<String, String>()

private fun decryptUrlCached(ciphertext: String, iv: String, version: Int): String {
    val key = "$version|$iv|$ciphertext"
    return decryptedUrlCache.getOrPut(key) {
        urlCipher.decrypt(ciphertext, iv, version)
    }
}

override suspend fun updateProgress(
    id: String,
    downloadedBytes: Long,
    totalBytes: Long?,
    etag: String?,
    lastModified: String?,
    contentType: String?,
    updatedAtEpochMillis: Long,
): Boolean {
    require(id.isNotBlank()) { "ID unduhan tidak boleh kosong." }
    require(downloadedBytes >= 0) { "Ukuran terunduh tidak boleh negatif." }
    require(totalBytes == null || totalBytes >= 0) { "Ukuran total tidak boleh negatif." }
    taskCache.remove(id)
    return dao.updateProgress(
        id = id,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        etag = etag,
        lastModified = lastModified,
        contentType = contentType,
        updatedAtEpochMillis = updatedAtEpochMillis,
    ) > 0
}
```

## Opsional - Recomposition
- Dilewati.
- Alasan: keluhan lag tersisa belum ada dan perubahan ini opsional, akan diukur setelah uji perangkat.

## Build
- assembleDebug: SUCCESS (`./gradlew assembleDebug`)
- Unit test: PASS (`DownloadEngineTest`, `DownloadCoordinatorTest` lewat `./gradlew testDebugUnitTest`)

## PERLU DATA
- Hasil uji perangkat untuk file 22 MB @ 2,75 MB/s: jumlah backup Room selama unduhan, respons UI, dan apakah recomposition root masih terasa lag.
