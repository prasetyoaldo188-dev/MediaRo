# Review ANR 1 — 2026-12-15

## Bagian A — Progress Callback
- Jawaban 1: Tidak ada pemanggilan `Handler(Looper.getMainLooper()).post`, `runOnUiThread`, `withContext(Dispatchers.Main)`, atau `viewModelScope.launch` di dalam loop `while` baca data. Loop ada di `DownloadEngine.kt:785-860`; seluruh `execute` dibungkus `withContext(ioDispatcher)` di `DownloadEngine.kt:76` dengan default `Dispatchers.IO` di `DownloadEngine.kt:65`.
- Jawaban 2: Tidak ada callback langsung ke UI di loop. Pengecekan `shouldPersistProgress` berjalan per chunk baca di `DownloadEngine.kt:812-820`, tetapi penulisan progress di-throttle.
- Jawaban 3: Progress dikirim ke UI melalui Room Flow, bukan callback langsung. `repository.updateProgress(...)` dipanggil di `DownloadEngine.kt:827-835`. UI menerima data dari `DownloadTaskDao.observeAll()` (`DownloadTaskDao.kt:17-18`) → `DownloadTaskRepositoryImpl.observeAll()` (`DownloadTaskRepositoryImpl.kt:34-38`) → `DownloadsViewModel.tasks` (`DownloadsViewModel.kt:26-33`) → `DownloadsScreen` (`DownloadsScreen.kt:111`).
- Jawaban 4: Frekuensi update progress:
  - Penulisan Room: setiap 500 ms atau setiap kenaikan 1 poin persen, dicek per chunk di `DownloadEngine.kt:812-820`, aturan di `DownloadEngine.kt:1334-1343`, konstanta `PROGRESS_PERSIST_INTERVAL_MILLIS = 500L` dan `PROGRESS_PERSIST_STEP = 1` di `DownloadEngine.kt:1435-1436`.
  - Notifikasi: minimal 1000 ms dan hanya saat persen berubah, di dalam blok persistensi `DownloadEngine.kt:837-851`, fungsi `shouldNotifyProgress` di `DownloadEngine.kt:1457-1464`, konstanta di `DownloadEngine.kt:1448`.
  - Emisi StateFlow UI: `sample(500L)` di `DownloadsViewModel.kt:28` dan konstanta `PROGRESS_SAMPLE_MILLIS = 500L` di `DownloadsViewModel.kt:65`.
- Temuan: Loop unduhan berjalan di `Dispatchers.IO`. Tidak ada posting progress ke main thread dari engine. Update progress tetap memicu Room invalidation dan emisi seluruh daftar task ke UI setiap 500 ms.

## Bagian B — Room Update per Progress
- Jawaban 5: Di loop unduhan, engine memanggil `repository.updateProgress(...)` di `DownloadEngine.kt:827-835`. Engine tidak memanggil DAO langsung. Repository memanggil `dao.updateProgress(...)` di `DownloadTaskRepositoryImpl.kt:128-136`. Pemanggilan update progress lain di luar loop ada di `DownloadEngine.kt:410-418`, `DownloadEngine.kt:898-906`, `DownloadEngine.kt:991-999`, dan `DownloadEngine.kt:1308-1316`.
- Jawaban 6: Dipanggil per chunk untuk pengecekan (`DownloadEngine.kt:812-820`), tetapi eksekusi Room hanya saat 500 ms berlalu atau progress naik minimal 1 poin persen (`DownloadEngine.kt:1334-1343`, `DownloadEngine.kt:1435-1436`). Bukan per byte dan bukan per chunk tanpa throttle.
- Jawaban 7: `updateProgress` di DAO adalah `suspend`: `abstract suspend fun updateProgress(...)` di `DownloadTaskDao.kt:83-91` (query di `DownloadTaskDao.kt:73-82`).
- Jawaban 8: `DownloadTaskRepositoryImpl.updateProgress` adalah `override suspend fun` di `DownloadTaskRepositoryImpl.kt:116-124` dan langsung memanggil `dao.updateProgress(...)` di `DownloadTaskRepositoryImpl.kt:128-136`. Tidak ada `runBlocking` dan tidak ada `withContext(Dispatchers.IO)` tambahan di method itu. Pemanggil dari engine sudah berada di `Dispatchers.IO` (`DownloadEngine.kt:65`, `DownloadEngine.kt:76`); `AppContainer` membuat `DownloadEngine` tanpa override dispatcher (`AppContainer.kt:177-185`).
- Jawaban 9: Ya, secara tidak langsung melalui Room invalidation. `observeAll()` adalah query `SELECT * FROM download_tasks` (`DownloadTaskDao.kt:17-18`). Setiap `UPDATE download_tasks` dari `updateProgress` menginvalidasi query tersebut. Repository memetakan semua entity dan mendekripsi URL setiap emisi (`DownloadTaskRepositoryImpl.kt:34-38`, `DownloadTaskRepositoryImpl.kt:304-328`). ViewModel meng-collect seluruh daftar lalu melakukan `distinctUntilChanged()`, `sample(500)`, dan `stateIn` (`DownloadsViewModel.kt:26-33`).
- Temuan: Progress disimpan di tabel yang sama dengan metadata task. Setiap update progress menginvalidasi `observeAll()` sehingga seluruh daftar task di-query ulang, dipetakan, didekripsi, dan dikirim ke UI. Ini adalah biaya berulang yang aktif pertama kali pada progress 1%.

## Bagian C — Finalization / MediaStore
- Jawaban 10: Pemanggilan di `AndroidDownloadStorage.kt`:
  - `MediaStore.Downloads.EXTERNAL_CONTENT_URI` di `AndroidDownloadStorage.kt:244` (`findExisting`) dan `AndroidDownloadStorage.kt:474` (`prepareMediaStore`).
  - `ContentResolver.insert` tidak dipanggil langsung di `AndroidDownloadStorage.kt`. File memanggil `mediaStore.insert(collectionUri, values)` di `AndroidDownloadStorage.kt:491`. Implementasi `resolver.insert(...)` ada di `MediaStoreGateway.kt:55` dan `MediaStoreGateway.kt:58`.
  - `MediaScannerConnection.scanFile` di `AndroidDownloadStorage.kt:693` (`requestLegacyScan`), dipanggil dari `finalizeLegacyFile` di `AndroidDownloadStorage.kt:681`.
- Jawaban 11: Semua berada di dalam `withContext(ioDispatcher)`:
  - `AndroidDownloadStorage.kt:244` berada di `findExisting` yang dibungkus `withContext` di `AndroidDownloadStorage.kt:205-206`.
  - `AndroidDownloadStorage.kt:474` dan `AndroidDownloadStorage.kt:491` berada di `prepareMediaStore`, dipanggil dari `prepare` yang dibungkus `withContext` di `AndroidDownloadStorage.kt:89-101`.
  - `AndroidDownloadStorage.kt:693` dipanggil lewat `finalizeLegacyFile` (`AndroidDownloadStorage.kt:681`) dari `finalize` yang dibungkus `withContext` di `AndroidDownloadStorage.kt:149-162`.
  - `resolver.insert` di `MediaStoreGateway.kt:55` dan `MediaStoreGateway.kt:58` dipanggil sinkron di bawah rantai `prepare` yang sama.
- Jawaban 12: Tidak ada `runBlocking` di `AndroidDownloadStorage.kt`. Sinkronisasi file memakai `Mutex` di `AndroidDownloadStorage.kt:60` dan `withLock` di `AndroidDownloadStorage.kt:93`; semua method suspend storage memakai `withContext(ioDispatcher)`.
- Temuan: Jalur MediaStore dan finalisasi tidak memanggil main thread dan tidak memakai `runBlocking`. Operasi MediaStore berjalan di `Dispatchers.IO`. ANR terjadi pada 1%, sebelum finalisasi dijalankan.

## Bagian D — runBlocking & Main Thread
- Jawaban 13: Tidak ada `runBlocking` di `DownloadEngine.kt`, `DownloadCoordinator.kt`, `AndroidDownloadStorage.kt`, maupun `OkHttpDownloadTransport.kt`.
- Jawaban 14: Tidak ada `Dispatchers.Main` atau `MainScope` di keempat file tersebut:
  - `DownloadEngine.kt` memakai `Dispatchers.IO` di `DownloadEngine.kt:65` dan `withContext(ioDispatcher)` di `DownloadEngine.kt:76`, `DownloadEngine.kt:168`, `DownloadEngine.kt:191`, `DownloadEngine.kt:982`, `DownloadEngine.kt:1227`, serta `NonCancellable + ioDispatcher` di `DownloadEngine.kt:939`, `DownloadEngine.kt:1253`, `DownloadEngine.kt:1267`, `DownloadEngine.kt:1281`.
  - `DownloadCoordinator.kt` memakai `Dispatchers.IO` di `DownloadCoordinator.kt:50-51`, `withContext(ioDispatcher)` di `DownloadCoordinator.kt:77`, dan `NonCancellable + cleanupDispatcher` di `DownloadCoordinator.kt:180`, `DownloadCoordinator.kt:209`, `DownloadCoordinator.kt:259`, `DownloadCoordinator.kt:285`, `DownloadCoordinator.kt:296`, `DownloadCoordinator.kt:302`, `DownloadCoordinator.kt:310`.
  - `AndroidDownloadStorage.kt` memakai `Dispatchers.IO` di `AndroidDownloadStorage.kt:30` dan `withContext(ioDispatcher)` di method storage (`AndroidDownloadStorage.kt:80`, `AndroidDownloadStorage.kt:92`, `AndroidDownloadStorage.kt:104`, `AndroidDownloadStorage.kt:120`, `AndroidDownloadStorage.kt:138`, `AndroidDownloadStorage.kt:153`, `AndroidDownloadStorage.kt:167`, `AndroidDownloadStorage.kt:206`, `AndroidDownloadStorage.kt:280`).
  - `OkHttpDownloadTransport.kt` tidak mereferensikan dispatcher; memakai callback OkHttp di `OkHttpDownloadTransport.kt:32-51`.
- Jawaban 15: Tidak ada `Looper.getMainLooper()` atau `Handler(` di keempat file tersebut. Pemakaian di luar jalur download hanya ada di `MediaRoMotion.kt:90` untuk `ContentObserver` pengaturan animasi.
- Temuan: Tidak ada `runBlocking`, `Dispatchers.Main`, `MainScope`, `Handler`, atau `Looper.getMainLooper()` di seluruh jalur download yang diperiksa. Jalur download berjalan di IO.

## Bagian E — UI Collection & Recomposition
- Jawaban 16: UI memakai `collectAsStateWithLifecycle()` di `DownloadsScreen.kt:111` untuk `viewModel.tasks` dan `DownloadsScreen.kt:112` untuk `viewModel.actionFailed`. Import di `DownloadsScreen.kt:67`.
- Jawaban 17: Ada throttle di ViewModel: `repository.observeAll().distinctUntilChanged().sample(PROGRESS_SAMPLE_MILLIS).stateIn(...)` di `DownloadsViewModel.kt:26-33`, dengan `PROGRESS_SAMPLE_MILLIS = 500L` di `DownloadsViewModel.kt:65`.
- Jawaban 18: Setiap emisi daftar task memicu pembacaan seluruh `tasks` di `DownloadsScreen.kt:111`, meneruskan seluruh list ke `DownloadsScreenContent` di `DownloadsScreen.kt:114-126`, memfilter seluruh list di `DownloadsScreen.kt:157`, menghitung header dari seluruh list di `DownloadsScreen.kt:225-232`, dan membangun ulang lambda item `LazyColumn` di `DownloadsScreen.kt:293-304`. Tidak ada StateFlow progress per item. `key` item stabil membuat Compose bisa mempertahankan identitas item, tetapi pembacaan state tetap di level seluruh daftar.
- Jawaban 19: `LazyColumn` ada di `DownloadsScreen.kt:283`; item memakai `key = { it.id }` di `DownloadsScreen.kt:293`. `Column` non-lazy di `DownloadsScreen.kt:210` dan `DownloadsScreen.kt:215` tidak memakai key.
- Jawaban 20: `Modifier.animateItem()` dipakai di `DownloadsScreen.kt:296` pada setiap `DownloadTaskRow`. `animateItem()` adalah animasi placement/appearance item `LazyColumn`; progress tidak mengubah `task.id` atau urutan item. Animasi progress berasal dari `animateFloatAsState` dengan `tween(durationMillis = 450, easing = LinearEasing)` di `DownloadsScreen.kt:338-342`, dengan target progress yang dikuantisasi 1% di `DownloadsScreen.kt:335-337` dan dipakai `LinearProgressIndicator` di `DownloadsScreen.kt:430-431`. Recomposition row terjadi karena parameter `task` berasal dari emisi daftar baru.
- Temuan: UI memakai `collectAsStateWithLifecycle` dan ViewModel memakai `sample(500)`. Tidak ada isolasi progress per item. Setiap emisi 500 ms membawa seluruh daftar, memicu recomposition konten layar, dan setiap row aktif menjalankan animasi progress 450 ms. `animateItem()` bukan sumber animasi progress; sumbernya `animateFloatAsState`.

## Bagian F — Status Dijeda Otomatis
- Jawaban 21: Di `DownloadEngine.kt` dan `DownloadTaskRepositoryImpl.kt` tidak ada pemanggilan yang mengubah status menjadi `PAUSED`. Satu-satunya penulisan `DownloadStatus.PAUSED` di seluruh aplikasi ada di `DownloadCoordinator.pause` pada `DownloadCoordinator.kt:150-156`, khususnya `status = DownloadStatus.PAUSED` di `DownloadCoordinator.kt:152`.
- Jawaban 22: `DownloadCoordinator.pause(taskId)` di `DownloadCoordinator.kt:143-160` menulis `PAUSED` dengan kondisi:
  - task ditemukan (`DownloadCoordinator.kt:145`);
  - `task.status.canPause` bernilai benar (`DownloadCoordinator.kt:146`), yaitu status aktif;
  - job aktif dibatalkan dan ditunggu (`DownloadCoordinator.kt:147`);
  - task terbaru belum terminal (`DownloadCoordinator.kt:148-149`);
  - `repository.updateStatus(... PAUSED ...)` di `DownloadCoordinator.kt:150-156`;
  - scheduler dibatalkan di `DownloadCoordinator.kt:157`;
  - notifikasi progress dikirim di `DownloadCoordinator.kt:158`.
  Pemanggil `pause`:
  - manual dari UI: `DownloadsViewModel.pause` di `DownloadsViewModel.kt:38`, dipanggil dari callback layar `DownloadsScreen.kt:122` dan `DownloadsScreen.kt:298-301`;
  - manual dari aksi notifikasi: `DownloadActionReceiver.kt:23` untuk `ACTION_PAUSE` (dibuat di `DownloadNotificationManager.kt:97-103`, konstanta di `DownloadNotificationManager.kt:203`);
  - otomatis dari JobScheduler: `DownloadJobService.onStopJob` di `DownloadJobService.kt:34-45` memanggil `coordinator.pause(taskId)` di `DownloadJobService.kt:41`;
  - otomatis dari timeout foreground service: `DownloadForegroundService.onTimeout` di `DownloadForegroundService.kt:89-103` memanggil `coordinator.pause(it)` di `DownloadForegroundService.kt:97`.
- Jawaban 23: Tidak ada logika auto-pause saat error jaringan 403/429/timeout. Penanganan 403/429 ada di `DownloadEngine.kt:445-508` dan meneruskan retry, fallback, refresh source, atau failure (`ACCESS_RESTRICTED` di `DownloadEngine.kt:503-507`, `QUALITY_UNAVAILABLE` di `DownloadEngine.kt:495-502`). Retry memakai `RETRY_WAIT` dan `DOWNLOADING` di `DownloadEngine.kt:360-378`. Failure map tidak memakai `PAUSED` (`DownloadEngine.kt:1234-1241`). Timeout dipetakan di `DownloadEngine.kt:1391-1392`.
- Jawaban 24: Tidak ada logika auto-pause saat dua task berjalan bersamaan. Batas konkurensi memakai `Semaphore(MAX_CONCURRENT_DOWNLOADS)` di `DownloadCoordinator.kt:57`, `MAX_CONCURRENT_DOWNLOADS = 2` di `DownloadCoordinator.kt:481`, dan `withPermit` di `DownloadCoordinator.kt:118-126`. Task yang menunggu tidak diubah menjadi `PAUSED`.
- Jawaban 25: Tidak ada logika auto-pause saat re-scrape atau auto-refresh URL. `refreshSourceAfterAccessRestriction` ada di `DownloadEngine.kt:1028-1090`, dipanggil dari cabang 403/429 di `DownloadEngine.kt:475`, lalu `updateSource` di `DownloadEngine.kt:1079-1085`, `resetForFallback` di `DownloadEngine.kt:1088`, dan `resetDestination` di `DownloadEngine.kt:982-1000`. Tidak ada penulisan `PAUSED` di jalur ini.
- Temuan: Status `Dijeda` hanya dapat ditulis oleh `DownloadCoordinator.pause`. Tidak ada auto-pause di engine atau repository untuk error jaringan, dua task bersamaan, atau re-scrape. Pemanggil otomatis yang ada di kode hanya `DownloadJobService.onStopJob` (`DownloadJobService.kt:41`) dan `DownloadForegroundService.onTimeout` (`DownloadForegroundService.kt:97`). `pause` mempertahankan `downloadedBytes`, sehingga status `PAUSED` pada progress 1% tampil sebagai `Dijeda · 1%`.

## Root Cause ANR (definitif, bukan dugaan)
- Loop unduhan tidak memanggil main thread (`DownloadEngine.kt:65`, `DownloadEngine.kt:76`, `DownloadEngine.kt:785-860`). Tidak ada `runBlocking`, `Dispatchers.Main`, `Handler`, atau `Looper.getMainLooper()` di jalur download (`DownloadEngine.kt`, `DownloadCoordinator.kt`, `AndroidDownloadStorage.kt`, `OkHttpDownloadTransport.kt`).
- Titik yang aktif pertama kali pada progress 1% adalah penulisan progress ke Room: `shouldPersistProgress` mengizinkan persistensi saat progress naik 1 poin persen (`DownloadEngine.kt:1340-1342`, `DownloadEngine.kt:1436`) atau saat 500 ms berlalu (`DownloadEngine.kt:1435`), lalu memanggil `repository.updateProgress` di `DownloadEngine.kt:827-835`.
- `download_tasks` di-unobserve seluruhnya oleh `observeAll()` (`DownloadTaskDao.kt:17-18`). Update progress menginvalidasi query itu, repository memetakan dan mendekripsi semua task pada setiap emisi (`DownloadTaskRepositoryImpl.kt:34-38`, `DownloadTaskRepositoryImpl.kt:304-328`), ViewModel mengeluarkan seluruh daftar setiap 500 ms (`DownloadsViewModel.kt:26-33`, `DownloadsViewModel.kt:65`), dan layar meng-collect seluruh daftar (`DownloadsScreen.kt:111`), memfilter/menghitung seluruh daftar (`DownloadsScreen.kt:157`, `DownloadsScreen.kt:225-232`), serta merekomposisi item dengan animasi progress 450 ms (`DownloadsScreen.kt:335-342`).
- Kesimpulan definitif: jalur progress ke UI melalui Room whole-table invalidation, whole-list StateFlow, dan whole-screen recomposition adalah pemicu beban UI yang aktif pada 1%. Stack trace main thread yang memblokir proses selama batas ANR tidak tersedia di source.
- PERLU DATA: `ANR traces.txt` berisi main-thread stack, logcat saat ANR, API level perangkat, jumlah baris `download_tasks`, dan apakah ada aksi pause atau interaksi UI pada saat yang sama.

## Root Cause Dijeda Otomatis (definitif, bukan dugaan)
- Status `Dijeda` pada UI hanya dipetakan dari `DownloadStatus.PAUSED` di `DownloadsScreen.kt:626` dengan string `download_status_paused` di `strings.xml:311`.
- Satu-satunya kode yang menulis `DownloadStatus.PAUSED` adalah `DownloadCoordinator.pause` di `DownloadCoordinator.kt:150-156`. Tidak ada penulisan `PAUSED` di `DownloadEngine.kt` atau `DownloadTaskRepositoryImpl.kt`.
- Tidak ada auto-pause untuk 403/429/timeout, dua task bersamaan, atau re-scrape di engine maupun repository.
- Pemanggil otomatis yang ada di kode adalah `DownloadJobService.onStopJob` di `DownloadJobService.kt:34-45` (memanggil `pause` di `DownloadJobService.kt:41`) dan `DownloadForegroundService.onTimeout` di `DownloadForegroundService.kt:89-103` (memanggil `pause` di `DownloadForegroundService.kt:97`). Kedua callback sistem ini mengubah task aktif menjadi `PAUSED` tanpa membedakan apakah penghentian berasal dari sistem, waktu, atau interaksi pengguna.
- Kesimpulan definitif: jika pengguna tidak menekan pause dari UI (`DownloadsViewModel.kt:38`) atau aksi notifikasi (`DownloadActionReceiver.kt:23`), status `Dijeda` berasal dari `DownloadJobService.onStopJob` atau `DownloadForegroundService.onTimeout`. `pause` menyimpan `downloadedBytes` saat ini, sehingga 720p tampil `Dijeda · 1%`.
- PERLU DATA: logcat atau `DiagnosticLogger` yang menunjukkan pemanggil `DownloadCoordinator.pause` (UI, `DownloadActionReceiver`, `DownloadJobService.onStopJob`, atau `DownloadForegroundService.onTimeout`), status JobScheduler, dan status foreground service pada waktu kejadian.

## File yang Harus Diubah untuk Fix
- `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`: ubah persistensi progress di `DownloadEngine.kt:812-852` dan `DownloadEngine.kt:1334-1343` agar hanya memakai throttle waktu; hapus cabang step 1% (`PROGRESS_PERSIST_STEP`, `DownloadEngine.kt:1436`) dan naikkan interval persistensi (`DownloadEngine.kt:1435`). Pisahkan pengiriman notifikasi (`DownloadEngine.kt:837-851`) dari kondisi persistensi agar throttle notifikasi tetap independen (`shouldNotifyProgress`, `DownloadEngine.kt:1457-1464`).
- `app/src/main/java/id/my/mediaro/data/local/database/DownloadTaskDao.kt`: pisahkan observasi progress dari observasi metadata task. `observeAll()` di `DownloadTaskDao.kt:17-18` saat ini menginvalidasi seluruh tabel pada setiap `updateProgress` (`DownloadTaskDao.kt:73-91`).
- `app/src/main/java/id/my/mediaro/data/repository/DownloadTaskRepositoryImpl.kt`: hentikan pemetaan dan dekripsi URL seluruh task pada setiap emisi progress (`DownloadTaskRepositoryImpl.kt:34-38`, `DownloadTaskRepositoryImpl.kt:304-328`). Sediakan flow metadata/progress terpisah atau cache hasil dekripsi per task.
- `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsViewModel.kt`: pisahkan progress per task dari `StateFlow<List<DownloadTask>>` di `DownloadsViewModel.kt:26-33`, atau ekspos `StateFlow<Map<String, Float>>` yang disample agar daftar task tidak diproses ulang setiap progress.
- `app/src/main/java/id/my/mediaro/ui/screens/downloads/DownloadsScreen.kt`: baca progress per item dari state per task, bukan dari seluruh daftar di `DownloadsScreen.kt:111-126`; kurangi atau ganti animasi progress 450 ms di `DownloadsScreen.kt:335-342`; `animateItem()` di `DownloadsScreen.kt:296` tidak diperlukan untuk perubahan progress.
- `app/src/main/java/id/my/mediaro/domain/model/DownloadTask.kt`: tambahkan `@Immutable` atau ganti `List<String>` dengan tipe koleksi stabil di `DownloadTask.kt:3-24` agar row yang tidak berubah dapat di-skip oleh Compose.
- `app/src/main/java/id/my/mediaro/data/download/scheduler/DownloadJobService.kt`: ubah `onStopJob` di `DownloadJobService.kt:34-45` agar melakukan requeue/reschedule task ke status `QUEUED`, bukan `coordinator.pause` di `DownloadJobService.kt:41`.
- `app/src/main/java/id/my/mediaro/data/download/scheduler/DownloadForegroundService.kt`: ubah `onTimeout` di `DownloadForegroundService.kt:89-103` agar melakukan requeue/reschedule task, bukan `coordinator.pause` di `DownloadForegroundService.kt:97`.
- `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`: tambahkan method requeue/reschedule yang menulis `QUEUED` dan menjadwalkan ulang tanpa melalui `pause()` di `DownloadCoordinator.kt:143-160`; tambahkan log sumber pemanggil `pause()` untuk diagnosis.

## PERLU DATA
- `ANR traces.txt` main-thread stack dan tombstone proses MediaRo saat dialog ANR muncul.
- Logcat saat ANR muncul, termasuk timestamp progress 1%, event pause, JobScheduler, dan foreground service.
- API level perangkat dan versi Android.
- Jumlah baris `download_tasks` pada database saat ANR muncul.
- Logcat atau `DiagnosticLogger` yang menunjukkan pemanggil `DownloadCoordinator.pause` untuk task 720p.
