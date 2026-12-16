# Prompt Fix ANR 2 — 2026-12-16

## 1. Konteks
- Baca `prompt/laporan/ANR-2-review.md` sebagai dasar fix.
- Root cause ANR (definitif): `ProgressTracker.update` per 64 KB chunk tanpa throttle. 22.3 MB = 357 emisi. Setiap emisi alokasi map baru + StateFlow emit → recompose seluruh `DownloadsScreen`.
- Root cause tombol lanjut (definitif): `requeue` guard `canPause` menolak task PAUSED; `resume` tidak cek hasil `updateStatus`; admission `startJob` tolak task bukan `QUEUED`.
- Branch aktif: `feature/ui-redesign`.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- DILARANG menambah dependency baru.
- DILARANG commit.
- Tulis laporan ke `prompt/laporan/ANR-2-fix.md`.

## 3. Fix 1 — Throttle ProgressTracker

### Target
`ProgressTracker.update` hanya emit ke StateFlow maksimal 10x per detik. Buffer internal tetap akurat per chunk.

### File 1: `app/src/main/java/id/my/mediaro/data/download/ProgressTracker.kt`

Ubah menjadi:

```kotlin
package id.my.mediaro.data.download

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class TaskProgress(
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
) {
    val fraction: Float
        get() {
            val total = totalBytes ?: return 0f
            if (total <= 0L) return 0f
            return (downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

object ProgressTracker {
    private const val EMIT_INTERVAL_MS = 100L

    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()

    private val buffer = ConcurrentHashMap<String, TaskProgress>()
    private val lastEmitAt = ConcurrentHashMap<String, Long>()

    fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
        val now = SystemClock.elapsedRealtime()
        val lastEmit = lastEmitAt[taskId] ?: 0L
        if (now - lastEmit >= EMIT_INTERVAL_MS || isNearComplete(downloadedBytes, totalBytes)) {
            emitNow(taskId, now)
        }
    }

    private fun isNearComplete(downloaded: Long, total: Long?): Boolean {
        val t = total ?: return false
        if (t <= 0L) return false
        return downloaded >= t - 65_536L  // selalu emit di chunk terakhir
    }

    private fun emitNow(taskId: String, now: Long) {
        lastEmitAt[taskId] = now
        _progress.value = buffer.toMap()
    }

    fun flush(taskId: String) {
        emitNow(taskId, SystemClock.elapsedRealtime())
    }

    fun clear(taskId: String) {
        buffer.remove(taskId)
        lastEmitAt.remove(taskId)
        _progress.value = buffer.toMap()
    }

    fun clearAll() {
        buffer.clear()
        lastEmitAt.clear()
        _progress.value = emptyMap()
    }
}
```

Import `android.os.SystemClock`.

### File 2: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

Di loop baca (sekitar `DownloadEngine.kt:819`), pastikan pemanggilan `ProgressTracker.update` tetap per chunk (buffer internal melacak akurat), tapi throttle sekarang ada di `ProgressTracker.update` sendiri. Tidak perlu ubah pemanggilan.

Saat task selesai di `finishDownload` (sekitar `DownloadEngine.kt:247`), sebelum `ProgressTracker.clear(taskId)`, panggil `ProgressTracker.flush(taskId)` supaya UI dapat progress 100% terakhir.

### File 3: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsViewModel.kt`

Ubah flow progress agar di-sample:

```kotlin
val progress: StateFlow<Map<String, TaskProgress>> = ProgressTracker.progress
    .sample(100L)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
```

Import `kotlinx.coroutines.flow.sample` dan `kotlinx.coroutines.flow.flow`.

Tambahkan `@OptIn(kotlinx.coroutines.FlowPreview::class)` di atas properti kalau compiler complain.

### File 4: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`

Tidak perlu ubah besar. Pastikan pembacaan progress per item tetap:

```kotlin
val taskProgress = progressMap[task.id]
val fraction = taskProgress?.fraction ?: task.progressFraction ?: 0f
```

`animateFloatAsState` duration 200ms sudah ok karena emit sekarang maksimal 10x per detik.

### Kriteria PASS Fix 1
- `ProgressTracker.update` punya `EMIT_INTERVAL_MS` dan `lastEmitAt`.
- `ProgressTracker.flush` ada.
- `finishDownload` panggil `flush` sebelum `clear`.
- `DownloadsViewModel.progress` punya `.sample(100L)`.
- Snippet per file ditunjukkan di laporan.

## 4. Fix 2 — Requeue Untuk PAUSED + Resume Validasi

### Target
- `requeue` bisa handle task PAUSED (dari pause manual atau callback sistem sebelumnya).
- `resume` periksa hasil `updateStatus` sebelum schedule.
- `ProgressTracker` dibersihkan saat pause (progress tetap valid sampai user resume, tapi UI tidak stuck di 96% kalau status PAUSED).

### File 1: `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`

**Ubah `requeue` (sekitar `DownloadCoordinator.kt:163-187`):**

Ganti guard `canPause` menjadi `canPause || status == PAUSED`:

```kotlin
suspend fun requeue(taskId: String, reason: String) {
    withTaskLock(taskId) {
        val task = repository.getById(taskId) ?: return@withTaskLock
        if (!task.status.canPause && task.status != DownloadStatus.PAUSED) {
            return@withTaskLock
        }
        jobs.remove(taskId)?.cancelAndJoin()
        val latest = repository.getById(taskId) ?: return@withTaskLock
        if (!latest.status.canPause && latest.status != DownloadStatus.PAUSED) {
            return@withTaskLock
        }
        persistTrackedProgress(latest)
        val updated = repository.updateStatus(
            id = taskId,
            status = DownloadStatus.QUEUED,
            error = null,
            retryCount = latest.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (updated) {
            ProgressTracker.flush(taskId)
            scheduler.schedule(latest.copy(status = DownloadStatus.QUEUED))
        } else {
            DiagnosticLogger.log("REQUEUE", "taskId=$taskId reason=$reason updateStatus=false")
        }
    }
}
```

**Perbaiki `resume` (sekitar `DownloadCoordinator.kt:229-240`):**

```kotlin
suspend fun resume(taskId: String) {
    withTaskLock(taskId) {
        val task = repository.getById(taskId) ?: return@withTaskLock
        if (!task.status.canResume) return@withTaskLock
        val updated = repository.updateStatus(
            id = taskId,
            status = DownloadStatus.QUEUED,
            error = null,
            updatedAtEpochMillis = currentTimeMillis(),
        )
        if (!updated) {
            DiagnosticLogger.log("RESUME", "taskId=$taskId updateStatus=false")
            return@withTaskLock
        }
        notifyProgress(taskId)
        scheduleSafely(task, "resume")
    }
}
```

Kalau struktur `resume` beda, sesuaikan tapi aturannya:
- `repository.updateStatus` harus dicek hasilnya (boolean).
- Kalau `false`, jangan panggil `notifyProgress` dan `scheduleSafely`.

**Di `pause` (sekitar `DownloadCoordinator.kt:143-160`):**

Pastikan setelah `updateStatus(PAUSED)`, panggil `ProgressTracker.flush(taskId)` sebelum `persistTrackedProgress(taskId)`. Progress 96% tetap tampil, tapi kalau user resume, `resume` akan clear tracker setelah mulai.

**Di `complete` (di `DownloadTaskRepositoryImpl` atau `DownloadCoordinator`):**

Setelah `repository.complete(...)`, pastikan `ProgressTracker.clear(taskId)` dipanggil (biasanya sudah di `DownloadEngine.finishDownload`). Tidak perlu ubah kalau sudah.

### File 2: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

Bungkus finalisasi dengan `NonCancellable`:

Di `finalizeStorage` (sekitar `DownloadEngine.kt:168-190`):
```kotlin
private suspend fun finalizeStorage(...): DownloadArtifact =
    withContext(NonCancellable + ioDispatcher) {
        // existing code
    }
```

Di `finishDownload` (sekitar `DownloadEngine.kt:192-249`):
```kotlin
private suspend fun finishDownload(taskId: String, artifact: DownloadArtifact) =
    withContext(NonCancellable + ioDispatcher) {
        // existing code
    }
```

Import `kotlinx.coroutines.NonCancellable`.

### File 3: `app/src/main/java/id/my/mediaro/data/download/storage/AndroidDownloadStorage.kt`

Di `finalizeDocument` (sekitar `AndroidDownloadStorage.kt:419-423`) dan `finalizeLegacyFile` (sekitar `AndroidDownloadStorage.kt:667-670`):

Sebelum `source.copyTo(destination)` atau `input.copyTo(output)`, panggil `FileDescriptor.sync()` kalau memungkinkan:

```kotlin
// finalizeDocument - source adalah FileInputStream
source.fd.sync()
source.copyTo(destination)
```

```kotlin
// finalizeLegacyFile - input adalah FileInputStream
input.fd.sync()
input.copyTo(output)
```

Kalau `source`/`input` bukan `FileInputStream`, skip. Jalur MediaStore (`prepareMediaStore` + `finalizeMediaStore`) tidak perlu fsync karena MediaStore handle sendiri.

### Kriteria PASS Fix 2
- `requeue` guard handle PAUSED (snippet).
- `resume` cek hasil `updateStatus` (snippet).
- `pause` flush tracker sebelum persist (snippet).
- `finalizeStorage` dan `finishDownload` wrap `NonCancellable + ioDispatcher` (snippet).
- `finalizeDocument` dan `finalizeLegacyFile` panggil `fd.sync()` (snippet).

## 5. Verifikasi

- Jalankan `./gradlew assembleDebug`. Kalau error, perbaiki sampai sukses.
- Jalankan unit test:
  - `DownloadEngineTest`
  - `DownloadCoordinatorTest`
- Jangan commit.

## 6. Output Wajib

Tulis ke `prompt/laporan/ANR-2-fix.md`:

```markdown
# Fix ANR 2 — 2026-12-16

## Fix 1 — Throttle ProgressTracker
- File diubah: ProgressTracker.kt, DownloadEngine.kt, DownloadsViewModel.kt
- Status per file:
  * ProgressTracker.kt: PASS / FAIL
  * DownloadEngine.kt: PASS / FAIL
  * DownloadsViewModel.kt: PASS / FAIL
- Snippet kunci per file: (5-10 baris)

## Fix 2 — Requeue PAUSED + Resume Validasi + NonCancellable
- File diubah: DownloadCoordinator.kt, DownloadEngine.kt, AndroidDownloadStorage.kt
- Status per file:
  * DownloadCoordinator.kt: PASS / FAIL (requeue, resume, pause)
  * DownloadEngine.kt: PASS / FAIL (NonCancellable)
  * AndroidDownloadStorage.kt: PASS / FAIL (fsync)
- Snippet kunci per file: (5-10 baris)

## Build
- assembleDebug: SUCCESS / FAIL
- Unit test: PASS / FAIL (sebut nama test)

## PERLU DATA
- <kalau ada>
```

Setelah menulis file, berhenti. Kirim isi file ke user.