# Fix ANR 1 — 2026-12-15

## Fix 1 — Progress Flow Separation
- File baru: ProgressTracker.kt
- File diubah: DownloadEngine.kt, DownloadTaskRepositoryImpl.kt, DownloadsViewModel.kt, DownloadsScreen.kt
- Status per file:
  * ProgressTracker.kt: PASS
  * DownloadEngine.kt: PASS
  * DownloadTaskRepositoryImpl.kt: PASS
  * DownloadsViewModel.kt: PASS
  * DownloadsScreen.kt: PASS
- Snippet kunci:

ProgressTracker.kt:
```kotlin
object ProgressTracker {
    private val _progress = MutableStateFlow<Map<String, TaskProgress>>(emptyMap())
    val progress: StateFlow<Map<String, TaskProgress>> = _progress.asStateFlow()
    private val buffer = ConcurrentHashMap<String, TaskProgress>()

    @Synchronized
    fun update(taskId: String, downloadedBytes: Long, totalBytes: Long?) {
        buffer[taskId] = TaskProgress(downloadedBytes, totalBytes)
        _progress.value = buffer.toMap()
    }
```

DownloadEngine.kt:
```kotlin
val now = currentTimeMillis()
val percent = progressPercent(downloaded, totalBytes)
ProgressTracker.update(
    taskId = task.id,
    downloadedBytes = downloaded,
    totalBytes = totalBytes,
)

val backupNow = monotonicTimeMillis()
val shouldBackup = backupNow - lastBackupAt >= PROGRESS_BACKUP_INTERVAL_MILLIS ||
    (percent != null && percent - lastBackedUpPercent >= PROGRESS_BACKUP_STEP)
```

DownloadTaskRepositoryImpl.kt:
```kotlin
private val decryptedCache = ConcurrentHashMap<String, DownloadTask>()

override fun observeAll(): Flow<List<DownloadTask>> =
    dao.observeAll()
        .map { entities -> entities.map(::mapWithCache) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)

private fun mapWithCache(entity: DownloadTaskEntity): DownloadTask =
    decryptedCache.getOrPut(entity.id) { mapEntity(entity) }
```

DownloadsViewModel.kt:
```kotlin
val progress: StateFlow<Map<String, TaskProgress>> = ProgressTracker.progress
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
```

DownloadsScreen.kt:
```kotlin
val progressMap by viewModel.progress.collectAsStateWithLifecycle()

val taskProgress = progressMap[task.id]
val fraction = taskProgress?.fraction ?: task.progressFraction ?: 0f
val animatedProgress by animateFloatAsState(
    targetValue = fraction,
    animationSpec = tween(durationMillis = 200),
    label = "download-progress-${task.id}",
)
```

## Fix 2 — Requeue Bukan Pause
- File diubah: DownloadCoordinator.kt, DownloadJobService.kt, DownloadForegroundService.kt
- Status per file:
  * DownloadCoordinator.kt: PASS
  * DownloadJobService.kt: PASS
  * DownloadForegroundService.kt: PASS
- Snippet kunci:

DownloadCoordinator.kt:
```kotlin
suspend fun requeue(taskId: String, reason: String) {
    withTaskLock(taskId) {
        val task = repository.getById(taskId) ?: return@withTaskLock
        if (!task.status.canPause) return@withTaskLock
        jobs.remove(taskId)?.cancelAndJoin()
        val latest = repository.getById(taskId) ?: return@withTaskLock
        if (!latest.status.canPause) return@withTaskLock
        persistTrackedProgress(latest)
        val updated = repository.updateStatus(
            id = taskId,
            status = DownloadStatus.QUEUED,
            error = null,
            retryCount = latest.retryCount,
            updatedAtEpochMillis = currentTimeMillis(),
        )
```

DownloadJobService.kt:
```kotlin
override fun onStopJob(params: JobParameters): Boolean {
    val taskId = params.extras.getString(EXTRA_TASK_ID)
        ?.takeIf { it.isNotBlank() }
        ?: return false
    val application = application as? MediaRoApplication ?: return false
    serviceScope.launch(NonCancellable) {
        application.container.downloadCoordinator.requeue(taskId, reason = "onStopJob")
    }
    return true
}
```

DownloadForegroundService.kt:
```kotlin
override fun onTimeout(startId: Int, fgsType: Int) {
    val coordinator = (application as? MediaRoApplication)?.container?.downloadCoordinator
    val activeTaskIds = activeJobs.keys.toList()
    activeJobs.values.forEach { it.cancel() }
    activeJobs.clear()
    if (coordinator != null) {
        serviceScope.launch(NonCancellable) {
            activeTaskIds.forEach { taskId ->
                coordinator.requeue(taskId, reason = "onTimeout")
            }
        }
    }
```

## Build
- assembleDebug: SUCCESS
- Unit test: PASS (DownloadCoordinatorTest, DownloadEngineTest)

## Catatan Implementasi
- Snippet `requeue` disesuaikan dengan antarmuka aktual: `scheduler.schedule(task)` memakai `DownloadTask`, `jobs` menggantikan `jobRegistry`, dan `retryCount` disertakan pada `repository.updateStatus`.
- `DownloadEngineTest.kt` ditambah injeksi `monotonicTimeMillis = { 1_000L }` pada helper engine agar jam monotonik dapat diuji di JVM.
- ProgressTracker dibersihkan saat task mulai, selesai, gagal, di-reset, dibatalkan, dan dihapus. Cache URL diinvalidasi sebelum dan sesudah mutasi repository.

## PERLU DATA
- Tidak ada.
