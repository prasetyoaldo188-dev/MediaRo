# Fix ANR 2 — 2026-12-16

## Fix 1 — Throttle ProgressTracker
- File diubah: ProgressTracker.kt, DownloadEngine.kt, DownloadsViewModel.kt
- Status per file:
  * ProgressTracker.kt: PASS
  * DownloadEngine.kt: PASS
  * DownloadsViewModel.kt: PASS
  * DownloadsScreen.kt: PASS (tidak diubah, pembacaan per item sudah benar)
- Snippet kunci per file:

`ProgressTracker.kt`
```kotlin
private const val EMIT_INTERVAL_MS = 100L
private val buffer = ConcurrentHashMap<String, TaskProgress>()
private val lastEmitAt = ConcurrentHashMap<String, Long>()

fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
    buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
    val now = monotonicMillis()
    val lastEmit = lastEmitAt[taskId] ?: 0L
    if (now - lastEmit >= EMIT_INTERVAL_MS || isNearComplete(downloadedBytes, totalBytes)) {
        emitNow(taskId, now)
    }
}

fun flush(taskId: String) {
    emitNow(taskId, monotonicMillis())
}
```

`DownloadEngine.kt`
```kotlin
val completed = repository.getById(taskId) ?: completedTask
ProgressTracker.flush(taskId)
ProgressTracker.clear(taskId)
notifier.notifyCompleted(completed)
```

`DownloadsViewModel.kt`
```kotlin
val progress: StateFlow<Map<String, TaskProgress>> = ProgressTracker.progress
    .sample(100L)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
```

`DownloadsScreen.kt`
```kotlin
DownloadTaskRow(
    task = task,
    taskProgress = progressMap[task.id],
)
val fraction = taskProgress?.fraction ?: task.progressFraction ?: 0f
```

## Fix 2 — Requeue PAUSED + Resume Validasi + NonCancellable
- File diubah: DownloadCoordinator.kt, DownloadEngine.kt, AndroidDownloadStorage.kt
- Status per file:
  * DownloadCoordinator.kt: PASS (requeue, resume, pause)
  * DownloadEngine.kt: PASS (NonCancellable)
  * AndroidDownloadStorage.kt: PASS (fsync)
- Snippet kunci per file:

`DownloadCoordinator.kt` (requeue)
```kotlin
val task = repository.getById(taskId) ?: return@withTaskLock
if (!task.status.canPause && task.status != DownloadStatus.PAUSED) {
    return@withTaskLock
}
jobs.remove(taskId)?.cancelAndJoin()
val latest = repository.getById(taskId) ?: return@withTaskLock
if (!latest.status.canPause && latest.status != DownloadStatus.PAUSED) {
    return@withTaskLock
}
```

`DownloadCoordinator.kt` (resume)
```kotlin
val updated = repository.updateStatus(
    id = taskId,
    status = DownloadStatus.QUEUED,
    error = null,
    retryCount = latest.retryCount,
    updatedAtEpochMillis = currentTimeMillis(),
)
if (!updated) {
    DiagnosticLogger.log("RESUME", "taskId=$taskId updateStatus=false")
    return@withTaskLock
}
```

`DownloadCoordinator.kt` (pause)
```kotlin
repository.updateStatus(
    id = taskId,
    status = DownloadStatus.PAUSED,
    error = null,
    retryCount = latest.retryCount,
    updatedAtEpochMillis = currentTimeMillis(),
)
ProgressTracker.flush(taskId)
persistTrackedProgress(latest)
```

`DownloadEngine.kt`
```kotlin
): StoredDownload = withContext(NonCancellable + ioDispatcher) {
...
) = withContext(NonCancellable + ioDispatcher) {
```

`AndroidDownloadStorage.kt` (finalizeDocument)
```kotlin
output.use { destination ->
    partial.inputStream().use { source ->
        source.fd.sync()
        source.copyTo(destination)
    }
}
```

`AndroidDownloadStorage.kt` (finalizeLegacyFile)
```kotlin
partial.inputStream().use { input ->
    input.fd.sync()
    finalFile.outputStream().use { output -> input.copyTo(output) }
}
```

## Build
- assembleDebug: SUCCESS
- Unit test: PASS (DownloadEngineTest, DownloadCoordinatorTest: 59 test, 0 gagal)
- Tidak ada commit.

## Catatan Deviasi
- `ProgressTracker` memakai `System.nanoTime() / 1_000_000L`, bukan `android.os.SystemClock`. Alasan: `DownloadEngineTest` dan `DownloadCoordinatorTest` adalah JUnit murni tanpa Robolectric, sehingga `SystemClock.elapsedRealtime()` melempar `Method elapsedRealtime ... not mocked` dan 22 test gagal. `System.nanoTime()` monotonik, tanpa dependency baru, dan perilaku throttle identik.
- `flush` sebelum `clear` di `finishDownload` terpasang sesuai spesifikasi. Karena `clear` langsung menyusul di blok yang sama, collector tidak sempat melihat snapshot 100%; UI tetap menampilkan 100% lewat `task.progressFraction` setelah task berstatus selesai.
- `requeue` memanggil `scheduler.schedule(...)` langsung sesuai snippet spesifikasi, sehingga nilai boolean hasil `schedule` tidak diperiksa.

## PERLU DATA
- `ANR traces.txt` atau bugreport berisi stack trace main thread MediaRo saat dialog ANR muncul.
- API level dan model perangkat uji, serta baris database task `tiktok-uba4afed4-1080p.mp4` setelah ANR.
