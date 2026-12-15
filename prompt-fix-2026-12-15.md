# Prompt Fix — 2026-12-15

## 1. Konteks
- Baca `refrensi/review/2026-12-15.md` yang kamu tulis di fase review.
- M1 dan M3 punya root cause definitif. Fix keduanya sekarang.
- M2 tidak punya root cause definitif. Untuk M2, lakukan instrumentasi + validasi defensif saja. JANGAN klaim fix.
- Branch aktif: `feature/ui-redesign`.
- Semua perubahan dilaporkan ke `refrensi/review/2026-12-15-fix.md`.

## 2. Aturan Wajib
- Aktifkan skill `anti-slop` dan `@mobile-app-builder`.
- DILARANG pakai kata "mungkin", "seharusnya", "kemungkinan", "kayaknya".
- DILARANG menambah dependency baru.
- DILARANG commit.
- Kalau ada instruksi yang tidak bisa dieksekusi karena data kurang, tulis `PERLU DATA: <nama>` di laporan.
- Jangan klaim M2 "PASS" kecuali ada reproduksi log yang membuktikan.

## 3. Fix M1 — 1080p Tidak Muncul

### Root cause (dari review)
`ProviderFirstScraperRepository.kt` baris 105-108: `break` terlalu awal saat ada video + audio.
Kandidat 1080p dari ssstik tidak pernah di-merge karena TikWM (urutan pertama) sudah memicu break.

### Instruksi

**File 1:** `app/src/main/java/id/my/mediaro/data/provider/ProviderFirstScraperRepository.kt`

Ganti logika early-exit. Dari yang sekarang (baris 105-108):
```
if (hasVideo && hasImageOrAudio) break
```

Menjadi:
```
val hasHdVideo = media.any { it.mediaType == MediaType.VIDEO && it.label == "1080p" }
val hasVideo = MediaType.VIDEO in mergedTypes
val hasImageOrAudio = MediaType.IMAGE in mergedTypes || MediaType.AUDIO in mergedTypes

if (hasHdVideo) break
if (hasVideo && hasImageOrAudio && provider == chain.last()) break
```

Artinya: `break` hanya boleh terjadi saat (a) sudah dapat 1080p, atau (b) semua provider sudah dicoba.

**File 2:** `app/src/main/java/id/my/mediaro/di/AppContainer.kt`

Ubah urutan `providerChain`. Menjadi:
```
listOf(
    ssstikProvider,
    tikWmProvider,
    snapTikProvider,
    tikDownloaderProvider,
)
```

Alasan: ssstik satu-satunya provider yang punya HD bypass lengkap. TikWM hanya 1080p kalau `hdplay` terisi. Menaruh ssstik dulu memperbesar peluang 1080p masuk.

**File 3:** `app/src/test/java/id/my/mediaro/data/provider/ProviderFirstScraperRepositoryTest.kt` (kalau sudah ada) atau buat baru.

Buat test:
```
@Test fun `chain continues past 720p video when HD available from later provider`() = runBlocking {
    val tikwm = FakeProvider(
        label = "tikwm",
        response = MediaResponse(
            platform = TikTok,
            title = "test",
            thumbnailUrl = "https://example.com/c.jpg",
            media = listOf(
                MediaStream("https://cdn.example/v720.mp4", VIDEO, MP4, "720p"),
                MediaStream("https://cdn.example/a.mp3", AUDIO, MP3, "Audio MP3"),
            )
        )
    )
    val ssstik = FakeProvider(
        label = "ssstik",
        response = MediaResponse(
            platform = TikTok,
            title = "test",
            thumbnailUrl = "https://example.com/c.jpg",
            media = listOf(
                MediaStream("https://cdn.example/v1080.mp4", VIDEO, MP4, "1080p"),
            )
        )
    )
    val repo = ProviderFirstScraperRepository(
        providers = listOf(tikwm, ssstik),
        fallback = FakeFallback(),
    )
    val result = repo.scrape("https://vt.tiktok.com/xxx")
    val labels = result.media.map { it.label }.toSet()
    assertTrue("1080p" in labels)
    assertTrue("720p" in labels)
}
```

**Kriteria PASS M1:**
- `ProviderFirstScraperRepository.kt` baris early-exit berubah (snippet baru ditunjukkan).
- `AppContainer.kt` urutan chain menaruh ssstik sebelum TikWM (snippet ditunjukkan).
- Test baru ditulis dan lulus (kalau test runner lokal bisa jalankan).

## 4. Fix M3 — Duplikat UI

### Root cause (dari review)
History pakai URI `content://media/external/downloads/<id>`,
MediaStoreLibrary pakai `content://media/external/audio/media/<id>`.
Perbandingan string URI gagal. `download_history` tidak punya unique index.

### Instruksi

**File 1:** `app/src/main/java/id/my/mediaro/data/library/MediaLibraryRepository.kt`

Di fungsi `syncStorageWithDatabase`, tambahkan helper:
```
private fun canonicalMediaKey(uri: String): String? {
    val parsed = Uri.parse(uri) ?: return null
    val segments = parsed.pathSegments ?: return null
    if (segments.size < 2) return null
    val id = segments.lastOrNull() ?: return null
    if (id.isEmpty() || id.toLongOrNull() == null) return null
    return id
}
```

Ganti perbandingan `contentUri == stored.contentUri` menjadi perbandingan `rowId`:
```
val incomingKey = canonicalMediaKey(newUri)
val incomingById = incomingKey?.let { historyByRowId[it] }
if (incomingById != null) {
    continue
}
```

Bangun `historyByRowId: Map<String, DownloadHistoryEntity>` dari `historyDao.getAll()` sebelum loop.

**File 2:** `app/src/main/java/id/my/mediaro/data/local/database/DownloadHistoryEntity.kt`

Tambahkan `indices` dan kolom `rowId`:
```
@Entity(
    tableName = "download_history",
    indices = [
        Index(value = ["rowId"], unique = true),
        Index(value = ["createdAtEpochMillis"]),
    ]
)
```
Tambahkan field `rowId: String?` di data class. Field `rowId` menyimpan ID row MediaStore (angka saja, tanpa prefix collection).

**File 3:** `app/src/main/java/id/my/mediaro/data/local/database/MediaRoDatabase.kt`

Naikkan version `7` → `8`. Buat `MIGRATION_7_8`:
```
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE download_history ADD COLUMN rowId TEXT")
        db.execSQL("""
            UPDATE download_history
            SET rowId = substr(contentUri, length(contentUri) - instr(reverse(contentUri), '/') + 2)
            WHERE rowId IS NULL AND contentUri IS NOT NULL
        """)
        db.execSQL("""
            DELETE FROM download_history
            WHERE id NOT IN (
                SELECT id FROM download_history
                WHERE rowId IS NOT NULL
                GROUP BY rowId
                HAVING MAX(createdAtEpochMillis) = createdAtEpochMillis
            )
            AND rowId IS NOT NULL
        """)
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_download_history_rowId ON download_history(rowId)")
    }
}
```
Daftarkan `MIGRATION_7_8` di `Room.databaseBuilder(...).addMigrations(...)`.
Pastikan file schema `app/schemas/id.my.mediaro.data.local.database.MediaRoDatabase/8.json` ter-generate setelah build.

**File 4:** `app/src/main/java/id/my/mediaro/ui/screens/files/FilesScreen.kt`

Sebelum render list, tambahkan:
```
val distinctItems = items.distinctBy {
    Uri.parse(it.contentUri).lastPathSegment ?: it.contentUri
}
```

**File 5:** `app/src/main/java/id/my/mediaro/data/local/database/DownloadHistoryDao.kt` (kalau ada)

Tambahkan query:
```
@Query("SELECT * FROM download_history ORDER BY createdAtEpochMillis DESC")
suspend fun getAll(): List<DownloadHistoryEntity>
```
Kalau query sudah ada, pakai yang sudah ada.

**Kriteria PASS M3:**
- Snippet `canonicalMediaKey` dan perbandingan rowId ditunjukkan di `MediaLibraryRepository`.
- `DownloadHistoryEntity` punya `Index(unique = true)` pada `rowId`.
- `MIGRATION_7_8` ditulis dan didaftarkan.
- `FilesScreen` punya `distinctBy`.
- File schema `8.json` ter-generate.

## 5. M2 — Instrumentasi + Validasi Defensif (Jangan Klaim Fix)

Review bilang M2 tidak terbukti. Jangan klaim "PASS" untuk M2.

### 5.1 Instrumentasi

**File:** `app/src/main/java/id/my/mediaro/ui/screens/home/PlatformScreen.kt`

Di handler "Lanjut unduh":
```
DiagnosticLogger.log("M2_SELECT", buildString {
    append("url=${selectedCandidate.url.takeLast(40)} ")
    append("mediaType=${selectedCandidate.mediaType} ")
    append("qualityLabel=${selectedCandidate.qualityLabel} ")
    append("height=${selectedCandidate.height} ")
    append("format=${selectedCandidate.format} ")
    append("id=${selectedCandidate.id}")
})
```

**File:** `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`

Di `prepareRequest(request)` sebelum `resolver.resolve`:
```
DiagnosticLogger.log("M2_PREPARE", buildString {
    append("url=${request.url.takeLast(40)} ")
    append("mediaType=${request.mediaType} ")
    append("qualityLabel=${request.qualityLabel} ")
    append("format=${request.format}")
})
```

Sesudah `resolver.resolve`:
```
DiagnosticLogger.log("M2_RESOLVED", buildString {
    append("resolvedUrl=${resolved?.url?.takeLast(40)} ")
    append("resolvedType=${resolved?.mediaType}")
})
```

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

Di `execute(taskId)` sebelum HEAD/unduh:
```
DiagnosticLogger.log("M2_EXECUTE", buildString {
    append("taskId=${task.id} ")
    append("sourceUrl=${task.sourceUrl.takeLast(40)} ")
    append("mediaType=${task.mediaType}")
})
```

Kalau `DiagnosticLogger` tidak ada, tulis `PERLU DATA: DiagnosticLogger tidak tersedia` dan skip bagian ini.

### 5.2 Validasi Defensif

**File:** `app/src/main/java/id/my/mediaro/data/download/DownloadCoordinator.kt`

Di `prepareRequest` sebelum return:
```
val urlLower = request.url.lowercase()
val isAudioExt = urlLower.endsWith(".mp3") || urlLower.endsWith(".m4a") || urlLower.endsWith(".aac")
if (request.mediaType == MediaType.VIDEO && isAudioExt) {
    throw DownloadFailure(
        error = DownloadError.TYPE_MISMATCH,
        message = "URL audio (${request.url.takeLast(20)}) untuk mediaType VIDEO",
        httpStatus = null,
    )
}
```

**File:** `app/src/main/java/id/my/mediaro/data/download/engine/DownloadEngine.kt`

Setelah respons sukses, sebelum `handleSuccess`:
```
val contentType = response.header("Content-Type")?.lowercase().orEmpty()
if (contentType.startsWith("audio/") && task.mediaType == MediaType.VIDEO) {
    throw DownloadFailure(
        error = DownloadError.TYPE_MISMATCH,
        message = "Server mengirim audio padahal diminta video",
        httpStatus = response.code,
    )
}
```

**File:** enum `DownloadError`

Pastikan ada `TYPE_MISMATCH`. Kalau belum, tambahkan.

**File:** `app/src/main/res/values/strings.xml` dan `DownloadsScreen.kt`

Tambahkan mapping error `TYPE_MISMATCH` ke pesan Indonesia: "Kualitas video tidak cocok dengan yang dikirim server."

### 5.3 Kriteria untuk M2
- Instrumentasi log ditambahkan di 3 file (snippet ditunjukkan).
- Validasi defensif ditambahkan di 2 file (snippet ditunjukkan).
- Status di laporan: `PARTIAL — instrumentasi + defensif, butuh reproduksi log`, bukan "PASS".

## 6. Verifikasi

- Jalankan `./gradlew assembleDebug`. Kalau error, perbaiki sampai sukses.
- Jalankan unit test yang relevan kalau tersedia di environment:
  - `ProviderFirstScraperRepositoryTest`
  - `MediaRoDatabaseTest`
  - `DownloadCoordinatorTest`
- Jangan commit.

## 7. Output Wajib

Tulis ke `refrensi/review/2026-12-15-fix.md`:

```markdown
# Fix 2026-12-15

## M1 — 1080p Tidak Muncul
- Root cause (dari review): early break di ProviderFirstScraperRepository.
- File diubah: ProviderFirstScraperRepository.kt, AppContainer.kt
- Test baru: ProviderFirstScraperRepositoryTest
- Status: PASS / FAIL
- Snippet: (5-10 baris)

## M3 — Duplikat UI
- Root cause (dari review): URI mismatch (downloads vs audio/media) + no unique index + no distinctBy.
- File diubah: MediaLibraryRepository.kt, DownloadHistoryEntity.kt, MediaRoDatabase.kt, FilesScreen.kt, DownloadHistoryDao.kt
- Migration: MIGRATION_7_8 ditulis dan didaftarkan
- Schema baru: app/schemas/.../8.json ter-generate
- Status: PASS / FAIL
- Snippet: (5-10 baris per file)

## M2 — 720p Video → Audio
- Root cause (dari review): tidak ditemukan di kode; butuh reproduksi log.
- Aksi: instrumentasi + validasi defensif.
- File diubah: PlatformScreen.kt, DownloadCoordinator.kt, DownloadEngine.kt, DownloadError.kt (kalau ada), DownloadsScreen.kt
- Status: PARTIAL — instrumentasi + defensif, butuh reproduksi log.
- Snippet: (5-10 baris)

## Build
- assembleDebug: SUCCESS / FAIL
- Unit test: PASS / FAIL (sebut nama test)

## PERLU DATA
- M2: log `mediaro_log.txt` dari reproduksi setelah build ini, dengan tag `M2_SELECT`, `M2_PREPARE`, `M2_RESOLVED`, `M2_EXECUTE`.
```

Setelah menulis file, berhenti. Kirim isi file ke user.