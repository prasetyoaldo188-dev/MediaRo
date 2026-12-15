# Prompt Fix ANR 1 — 2026-12-15

## 1. Konteks
- Baca `prompt/laporan/ANR-1-review.md` sebagai dasar fix.
- Root cause ANR (definitif): progress update menginvalidasi seluruh tabel `download_tasks`, memicu re-decrypt semua URL, re-emit seluruh list, recompose seluruh layar setiap 500ms.
- Root cause Dijeda (definitif): `DownloadJobService.onStopJob` dan `DownloadForegroundService.onTimeout` memanggil `coordinator.pause`. Tidak ada auto-pause lain.
- Branch aktif: `feature/ui-redesign`.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- DILARANG menambah dependency baru.
- DILARANG commit.
- DILARANG mengubah nama tabel atau kolom yang sudah ada kecuali diperlukan.
- Kalau butuh data tidak tersedia, tulis `PERLU DATA: <nama>` di laporan.
- Tulis laporan ke `prompt/laporan/ANR-1-fix.md`.

## 3. Fix 1 — Pisahkan Progress dari Room Metadata

### Target
UI tidak lagi membaca progress dari `observeAll()`. Room hanya menyimpan progress saat:
- status berubah (start, pause, complete, fail)
- backup periodik setiap 30 detik
- onStop/onDestroy service

UI baca progress dari in-memory StateFlow.

### File 1: Buat `app/src/main/java/id/my/mediaro/data/download/ProgressTracker.kt`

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
    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()

    private val buffer = ConcurrentHashMap<String, TaskProgress>()

    fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
        // Throttle emission to 100ms via simple coalesce: emit every call, StateFlow dedups
        _progress.value = buffer.toMap()
    }

    fun clear(taskId: String) {
        buffer.remove(taskId)
        _progress.value = buffer.toMap()
    }

    fun clearAll() {
        buffer.clear()
        _progress.value = emptyMap()
    }
}
```

### File 2: `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

- Di loop unduhan (`DownloadEngine.kt:812-852`), HAPUS pemanggilan `repository.updateProgress(...)`. Ganti dengan `ProgressTracker.update(task.id, downloaded, totalBytes)`.
- HAPUS `shouldPersistProgress` step 1% (`PROGRESS_PERSIST_STEP`). Persistensi Room hanya saat:
  * status akan berubah (sebelum pause, complete, fail)
  * backup periodik: setiap 30 detik atau setiap 10% (mana yang lebih dulu) — supaya kalau app di-kill, progress masih bisa di-resume
- Tambahkan konstanta baru:
```kotlin
private const val PROGRESS_BACKUP_INTERVAL_MILLIS = 30_000L
private const val PROGRESS_BACKUP_STEP = 10
```
- Notifikasi progress tetap pakai throttle sendiri (`shouldNotifyProgress`), tidak perlu diubah.

Snippet yang harus ada:
```kotlin
// Di dalam while (input.read(buffer) != -1) { ... }
ProgressTracker.update(
    taskId = task.id,
    downloadedBytes = downloaded,
    totalBytes = totalBytes,
)

val now = SystemClock.elapsedRealtime()
val percent = progressPercent(downloaded, totalBytes)
val shouldBackup = now - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS ||
    (percent != null && percent - lastBackedUpPercent >= PROGRESS_BACKUP_STEP)
if (shouldBackup) {
    repository.updateProgress(
        id = task.id,
        downloadedBytes = downloaded,
        totalBytes = totalBytes,
    )
    lastBackupAt = now
    if (percent != null) lastBackedUpPercent = percent
}
```

### File 3: `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`

- Tambahkan cache in-memory untuk URL yang sudah didekripsi. Cache diisi sekali per task ID, tidak dihapus selama app hidup.
```kotlin
private val decryptedCache = ConcurrentHashMap<String, DownloadTask>()

private fun mapWithCache(entity: DownloadTaskEntity): DownloadTask {
    return decryptedCache.getOrPut(entity.id) {
        // existing mapping/decryption logic di baris 304-328
        mapEntity(entity)
    }
}

private fun mapEntity(entity: DownloadTaskEntity): DownloadTask {
    // existing code di baris 304-328
}
```
- Di `observeAll()` (`DownloadTaskRepositoryImpl.kt:34-38`), ganti pemanggilan mapper ke `mapWithCache(entity)`.
- Saat task di-update via `updateProgress`, `updateStatus`, atau `updateSource`, hapus entri cache untuk task itu: `decryptedCache.remove(id)`.

### File 4: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsViewModel.kt`

- Tambahkan flow progress terpisah:
```kotlin
val progress: StateFlow<Map<String, TaskProgress>> = ProgressTracker.progress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
```
- `tasks: StateFlow<List<DownloadTask>>` tetap ada, tapi sekarang hanya emit saat metadata berubah (start, complete, fail, pause). Tidak lagi setiap progress tick.
- Hapus `sample(PROGRESS_SAMPLE_MILLIS)` dari `repository.observeAll()` karena sudah tidak diperlukan. Kalau mau tetap aman, biarkan `sample(1000)`.

### File 5: `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`

- Baca progress dari `viewModel.progress`, bukan dari `task.downloadedBytes` / `task.totalBytes`.
- Untuk setiap row, ambil progress per task:
```kotlin
val progressMap by viewModel.progress.collectAsStateWithLifecycle()
// di dalam LazyColumn item:
val taskProgress = progressMap[task.id]
val fraction = taskProgress?.fraction ?: task.progressFraction ?: 0f
```
- Kurangi durasi animasi progress dari 450ms ke 200ms, atau ganti dengan `animateFloatAsState(targetValue = fraction, animationSpec = tween(200))`.

### Kriteria PASS Fix 1
- `ProgressTracker.kt` ada dan dipakai di `DownloadEngine`.
- `repository.updateProgress` di loop dihapus, diganti `ProgressTracker.update`.
- `decryptedCache` ada di `DownloadTaskRepositoryImpl`.
- `DownloadsViewModel.progress` ada, `DownloadsScreen` membaca dari situ.
- Snippet untuk setiap file ditunjukkan di laporan.

## 4. Fix 2 — Requeue Bukan Pause

### Target
Ketika sistem menghentikan service (Doze, timeout, memory pressure), task kembali ke QUEUED dan dijadwalkan ulang, bukan di-PAUSE.

### File 1: `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`

- Tambahkan method baru:
```kotlin
suspend fun requeue(taskId: String, reason: String) {
    val task = repository.getById(taskId) ?: return
    if (!task.status.canPause) return
    jobRegistry[taskId]?.cancel()
    jobRegistry.remove(taskId)
    val updated = repository.updateStatus(
        id = taskId,
        status = DownloadStatus.QUEUED,
        errorMessage = null,
        updatedAtEpochMillis = currentTimeMillis(),
    )
    if (updated) {
        scheduler.schedule(taskId)
    }
    DiagnosticLogger.log("REQUEUE", "taskId=$taskId reason=$reason")
}
```
- Method `pause()` tetap ada untuk pause manual dari UI atau notifikasi.

### File 2: `app/src/main/java/id/my/mediaro/data/download/scheduler/DownloadJobService.kt`

Di `onStopJob` (`DownloadJobService.kt:34-45`), ganti `coordinator.pause(taskId)` menjadi:
```kotlin
override fun onStopJob(params: JobParameters): Boolean {
    val taskId = params.extras.getString(KEY_TASK_ID) ?: return false
    serviceScope.launch {
        coordinator.requeue(taskId, reason = "onStopJob")
    }
    return true  // minta JobScheduler reschedule
}
```
`return true` penting: JobScheduler akan reschedule job di kemudian hari sesuai backoff policy.

### File 3: `app/src/main/java/id/my/mediaro/data/download/scheduler/DownloadForegroundService.kt`

Di `onTimeout` (`DownloadForegroundService.kt:89-103`), ganti `coordinator.pause(it)` menjadi:
```kotlin
override fun onTimeout(startId: Int, fgsType: Int) {
    serviceScope.launch {
        activeTaskIds.forEach { taskId ->
            coordinator.requeue(taskId, reason = "onTimeout")
        }
    }
    stopSelf()
}
```

### Kriteria PASS Fix 2
- `DownloadCoordinator.requeue` ada dengan snippet.
- `DownloadJobService.onStopJob` memanggil `requeue` bukan `pause`, return `true`.
- `DownloadForegroundService.onTimeout` memanggil `requeue` bukan `pause`.
- Snippet untuk ketiga file ditunjukkan.

## 5. Verifikasi

- Jalankan `./gradlew assembleDebug`. Kalau error, perbaiki sampai sukses.
- Jalankan unit test yang relevan:
  - `DownloadCoordinatorTest`
  - `DownloadEngineTest`
- Jangan commit.

## 6. Output Wajib

Tulis ke `prompt/laporan/ANR-1-fix.md`:

```markdown
# Fix ANR 1 — 2026-12-15

## Fix 1 — Progress Flow Separation
- File baru: ProgressTracker.kt
- File diubah: DownloadEngine.kt, DownloadTaskRepositoryImpl.kt, DownloadsViewModel.kt, DownloadsScreen.kt
- Status per file:
  * ProgressTracker.kt: PASS / FAIL
  * DownloadEngine.kt: PASS / FAIL
  * DownloadTaskRepositoryImpl.kt: PASS / FAIL
  * DownloadsViewModel.kt: PASS / FAIL
  * DownloadsScreen.kt: PASS / FAIL
- Snippet kunci: (5-10 baris per file)

## Fix 2 — Requeue Bukan Pause
- File diubah: DownloadCoordinator.kt, DownloadJobService.kt, DownloadForegroundService.kt
- Status per file:
  * DownloadCoordinator.kt: PASS / FAIL
  * DownloadJobService.kt: PASS / FAIL
  * DownloadForegroundService.kt: PASS / FAIL
- Snippet kunci: (5-10 baris per file)

## Build
- assembleDebug: SUCCESS / FAIL
- Unit test: PASS / FAIL (sebut nama test)

## PERLU DATA
- <kalau ada>
```

Setelah menulis file, berhenti. Kirim isi file ke user.