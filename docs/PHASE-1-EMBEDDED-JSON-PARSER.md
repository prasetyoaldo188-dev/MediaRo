# Phase 1 — Embedded JSON Parser & Large Script Regression

Tanggal implementasi: 2026-12-05
Revisi terbatas: 2026-12-05 (tanpa partisi dua daftar, batas pemeriksaan generik, target di akhir dokumen, definisi counter, budget habis, diagnostik)
Branch kerja: `fix/tiktok-embedded-json-parser`
Target: `app/src/main/java/id/my/mediaro/data/media/EmbeddedJsonMediaParser.kt`
Referensi audit: `docs/TIKTOK-EXTRACTION-AUDIT.md` (AUD-01, P0)

---

## A. Executive Summary

`EmbeddedJsonMediaParser` diperbaiki agar mampu membaca dan memprioritaskan script JSON besar, khususnya script rehydration TikTok (`__UNIVERSAL_DATA_FOR_REHYDRATION__`) yang pada audit berukuran 309.088 karakter. Perbaikan utama:

1. Script dengan ID yang dikenal diproses lebih dahulu, bukan bergantung pada urutan dokumen.
2. Batas lama 128.000 karakter diganti dengan kebijakan berlapis: batas per-script target, batas per-script generik, batas kumulatif generik, batas total, batas jumlah teks (`MAX_SCRIPTS`), dan batas jumlah elemen `<script>` generik yang diperiksa (`MAX_EXAMINED_SCRIPTS`).
3. Perilaku `break` saat satu script terlalu besar diganti menjadi `continue` untuk script non-target, sehingga satu script besar tidak lagi menghentikan pemeriksaan script berikutnya.
4. Tahap prioritas berhenti segera ketika budget total habis, tanpa mengumpulkan diagnostik tambahan yang tidak berguna.
5. `SCRIPT_LIMIT_REACHED` dicatat maksimal satu kali dan tidak menghasilkan daftar diagnostik berlebihan.
6. Ditambahkan regression test deterministik untuk payload >128K, script besar sebelum target, target melebihi batas, beberapa script JSON, JSON invalid, batas jumlah teks, batas pemeriksaan generik termasuk JSON-LD, target setelah 150 script generik, dan kondisi budget habis.

Perbaikan ini **hanya** memperbaiki pembacaan script JSON. Format media TikTok (AUD-02) dan varian `webapp.reflow.video.detail` (AUD-03) tetap di luar cakupan. Karena itu, keberhasilan ekstraksi dan unduhan media TikTok secara menyeluruh **tidak diklaim** pada tahap ini.

---

## B. Before

Perilaku `scriptTexts()` sebelum perubahan:

```kotlin
var remaining = MAX_SCRIPT_CHARACTERS // 128_000
for (script in document.select("script")) {
    if (texts.size >= MAX_SCRIPTS || remaining <= 0) break
    if (script.attr("type").equals("application/ld+json", ignoreCase = true)) continue
    val data = script.data()
    if (data.isBlank()) continue
    if (data.length > remaining) break
    remaining -= data.length
    texts += data
}
```

Akibatnya:

- Script rehydration 309.088 karakter > sisa budget, sehingga `break` menghentikan seluruh loop.
- Script target tidak pernah masuk `texts`.
- `parseJsonScripts()` tidak pernah melihat `__DEFAULT_SCOPE__`.
- `TikTokMediaExtractor` mengembalikan daftar kosong dan engine melaporkan `NO_MEDIA_FOUND`.

---

## C. Root Cause

Dua cacat desain saling memperkuat:

1. **Batas kumulatif terlalu kecil.** `MAX_SCRIPT_CHARACTERS = 128_000` berada jauh di bawah ukuran payload rehydration yang terbukti pada audit (201.109–309.088 karakter).
2. **Kebijakan budget salah untuk script besar.** Ketika satu script lebih besar dari sisa budget, kode melakukan `break`, bukan melewati script tersebut. Satu script besar yang tidak relevan dapat menghentikan pemeriksaan script target setelahnya.

Selain itu, pemilihan script hanya berbasis urutan dokumen dan `MAX_SCRIPTS = 20`. Audit mencatat halaman live memiliki 75 `<script>` dengan rehydration pada indeks 11 (UA aplikasi), sehingga perubahan urutan halaman berpotensi membuat target terlewat meskipun ukurannya kecil.

---

## D. Implementation

### D.1 Prioritas berdasarkan ID (fitur generik)

`EmbeddedJsonMediaParser` sekarang menerima daftar ID script yang diprioritaskan:

```kotlin
class EmbeddedJsonMediaParser(
    private val prioritizedScriptIds: Set<String> = DEFAULT_PRIORITIZED_SCRIPT_IDS,
)
```

Default-nya adalah `__UNIVERSAL_DATA_FOR_REHYDRATION__`. Mekanisme ini generik: parser tidak berisi logika scraping TikTok, hanya sebuah set ID yang dapat diganti atau diperluas oleh consumer lain.

Elemen `<script>` tidak lagi dipartisi menjadi dua daftar `prioritized` dan `generic`. Parser melakukan dua pemindaian langsung atas koleksi `<script>` dari Jsoup, tanpa menyimpan daftar target atau daftar generik:

1. **Pemindaian prioritas:** atribut `id` setiap `<script>` diperiksa. Hanya elemen yang ID-nya ada di `prioritizedScriptIds` yang isinya dibaca dan diproses pada tahap ini. Pemindaian ini sengaja menelusuri seluruh dokumen agar target di akhir halaman tidak terlewat.
2. **Pemindaian generik:** atribut `id` diperiksa lagi; elemen target dilewati. Elemen generik diproses sesuai urutan dokumen sampai `MAX_EXAMINED_SCRIPTS` elemen generik diperiksa.

Dua tahap tetap diperlukan karena target memiliki prioritas budget dan batas ukuran yang berbeda. Karena tidak ada partisi, batas `MAX_EXAMINED_SCRIPTS` langsung berlaku saat pemindaian generik dan tidak menunggu seluruh elemen dikumpulkan lebih dulu. Pemindaian atribut `id` untuk mencari target tidak dibatasi oleh `MAX_EXAMINED_SCRIPTS`; yang dibatasi adalah jumlah elemen generik yang masuk tahap pemeriksaan isi. Script target tidak diproses ulang pada tahap generik.

### D.2 Kebijakan ukuran dan budget

| Batas | Nilai | Alasan |
|---|---:|---|
| `MAX_TOTAL_SCRIPT_CHARACTERS` | 2.000.000 karakter | Sedikit di bawah `SafeHttpFetcher.MAX_BODY_BYTES` (2 MiB = 2.097.152 byte). Untuk UTF-8, jumlah karakter body tidak melebihi jumlah byte, sehingga batas ini mencegah pemrosesan di luar ukuran body yang sudah diterima. |
| `MAX_TARGET_SCRIPT_CHARACTERS` | 1.500.000 karakter | Sekitar 4,85× payload rehydration terbesar pada audit (309.088 karakter), tetapi masih di bawah batas body. Memberi ruang pertumbuhan tanpa menghapus batas. |
| `MAX_GENERIC_SCRIPT_CHARACTERS` | 512.000 karakter | 4× budget kumulatif lama. Cukup untuk script JSON generik, tetapi mencegah satu script non-target raksasa memonopoli budget. |
| `MAX_GENERIC_TOTAL_CHARACTERS` | 512.000 karakter | Membatasi total script generik yang diparse sehingga memori JSON tidak membengkak pada halaman dengan banyak script. |
| `MAX_SCRIPTS` | 20 | Dipertahankan dari perilaku lama. Target diprioritaskan lebih dulu sehingga batas urutan tidak menyembunyikan target. |
| `MAX_EXAMINED_SCRIPTS` | 100 | Batas jumlah elemen `<script>` generik yang diperiksa pada tahap generik. Elemen yang dihitung termasuk JSON-LD dan script kosong karena keduanya menempati slot pemeriksaan, tetapi JSON-LD tidak membaca `data()` dan tidak memakai budget karakter. Tidak berlaku untuk pencarian target maupun isi elemen target; isi target dibatasi oleh budget total, `MAX_TARGET_SCRIPT_CHARACTERS`, dan `MAX_SCRIPTS`. |

Catatan: jumlah karakter String Kotlin tidak identik dengan jumlah byte HTTP. Karena body sudah didekode menjadi String dan batas body adalah 2 MiB, total karakter script tidak dapat melebihi ukuran body. Batas 2.000.000 karakter tetap dipertahankan sebagai batas eksplisit yang mudah diaudit, bukan sebagai pengganti batas byte HTTP.

Empat besaran berikut sengaja dipisahkan:

- **Pencarian target:** pemeriksaan atribut `id` pada seluruh `<script>`. Tidak dibatasi `MAX_EXAMINED_SCRIPTS` karena target bisa berada di akhir dokumen.
- **Elemen diperiksa:** `examinedScripts` (total target + generik) dan `examinedGenericScripts` (khusus generik). Keduanya menghitung elemen yang masuk tahap pemeriksaan, termasuk JSON-LD dan script kosong.
- **Konten script dibaca:** hanya elemen yang bukan JSON-LD dan tidak dilewati oleh batas yang memanggil `data()`. Jumlah ini tidak diekspos sebagai field terpisah.
- **Teks diterima:** `texts.size`, dibatasi `MAX_SCRIPTS = 20`, hanya berisi script non-blank yang lolos batas karakter dan budget.

### D.3 Perilaku budget baru

- **Script target** diproses lebih dulu pada pemindaian prioritas.
- **Script target melebihi 1.500.000 karakter:** dilewati, dicatat sebagai `TARGET_TOO_LARGE`, dan tidak diparse sebagian. Script target valid berikutnya tetap dapat diproses.
- **Script target yang tidak muat di sisa budget total:** dicatat `BUDGET_EXHAUSTED`, pemindaian prioritas berhenti, dan tahap generik masih dapat memakai sisa budget.
- **Budget total habis setelah script target diterima:** pemindaian langsung berhenti, termasuk tahap generik, karena tidak ada budget tersisa.
- **Script non-target melebihi 512.000 karakter:** dilewati dan pemeriksaan **dilanjutkan** (`continue`), bukan dihentikan, sehingga script generik berikutnya tetap dapat diproses jika budget mengizinkan.
- **Script non-target yang tidak muat di sisa budget atau batas kumulatif generik:** dilewati, dicatat `BUDGET_EXHAUSTED`, lalu tahap generik dihentikan.
- **Budget total habis pada tahap generik:** loop generik berhenti; total script generik dan sisa budget tidak lagi dikonsumsi.
- **Batas jumlah teks (`MAX_SCRIPTS`) atau jumlah elemen generik diperiksa (`MAX_EXAMINED_SCRIPTS`) tercapai:** `SCRIPT_LIMIT_REACHED` dicatat maksimal satu kali, lalu pemrosesan dihentikan.
- **Budget generik tidak lagi cukup:** script yang tidak muat dicatat `BUDGET_EXHAUSTED`, lalu tahap generik dihentikan.
- **Script kosong dan `application/ld+json`:** sama-sama menempati slot pemeriksaan generik. JSON-LD dilewati tanpa membaca `data()` dan tanpa memakai budget karakter; script kosong tidak menambah teks.
- **JSON rusak:** tetap ditangkap oleh `parseJson()` dan tidak menghentikan script lain.

### D.4 Diagnostik non-sensitif

`collectScriptTexts()` mengembalikan `ScriptCollectionResult` yang berisi `texts`, `skipped`, `examinedScripts`, dan `examinedGenericScripts`. `examinedScripts` adalah jumlah elemen target dan generik yang masuk tahap pemeriksaan, termasuk JSON-LD dan script kosong; `examinedGenericScripts` adalah bagian generik dari jumlah itu. Field ini bukan jumlah panggilan `data()` dan bukan jumlah teks yang diterima. Setiap entri `SkippedScript` hanya mencatat ID script prioritas yang dikenal (jika ada), alasan, dan jumlah karakter. ID script generik tidak disimpan (bernilai `null`). Tidak ada isi payload, URL, token, atau signature yang dicatat.

Alasan yang tersedia:

- `TARGET_TOO_LARGE`
- `GENERIC_TOO_LARGE`
- `BUDGET_EXHAUSTED`
- `SCRIPT_LIMIT_REACHED`

### D.5 Keamanan dan efisiensi

- Tidak ada network request baru.
- Tidak ada dependency baru.
- Tidak ada logging payload atau URL.
- Tidak menggunakan regex besar.
- Script yang sama tidak diproses dua kali pada dua tahap.
- Parsing JSON tetap dibungkus `try/catch` dan tidak menyebabkan crash untuk JSON invalid.
- Batas resource tidak dihapus; justru dibuat lebih eksplisit dan berlapis.

---

## E. Files Changed

| File | Status | Keterangan |
|---|---|---|
| `app/src/main/java/id/my/mediaro/data/media/EmbeddedJsonMediaParser.kt` | Modified | Prioritas ID tanpa partisi dua daftar, batas pemeriksaan generik, kebijakan budget, diagnostik skip. |
| `app/src/test/java/id/my/mediaro/data/media/EmbeddedJsonMediaParserTest.kt` | Added | 15 regression test deterministik. |
| `app/src/test/resources/media/embedded-json-invalid-script.html` | Added | Fixture JSON invalid sebelum/sesudah target. |
| `app/src/test/resources/media/embedded-json-multiple-scripts.html` | Added | Fixture beberapa script JSON + target. |
| `docs/PHASE-1-EMBEDDED-JSON-PARSER.md` | Added | Laporan implementasi ini. |
| `docs/TIKTOK-EXTRACTION-AUDIT.md` | Untouched | File audit pengguna tetap ada dan tidak diubah. |

Payload besar (>128K dan >1,5M) dibangkitkan secara deterministik di dalam test, bukan disimpan sebagai fixture raksasa. Ini menjaga repository tetap ramping dan menghindari commit data padding besar. Fixture kecil disimpan untuk skenario struktur invalid dan multiple-script.

---

## F. Regression Tests

File: `app/src/test/java/id/my/mediaro/data/media/EmbeddedJsonMediaParserTest.kt`

| Test | Skenario | Ekspektasi |
|---|---|---|
| `parsesRehydrationScriptLargerThanLegacyBudget` | Payload rehydration sintetis >128.000 karakter (padding 140.000) | Script ditemukan, JSON diparse, `__DEFAULT_SCOPE__` dan `webapp.video-detail` tersedia, engine menghasilkan kandidat `playAddr`. |
| `largeNonTargetScriptBeforeTargetDoesNotHideIt` | Script non-target 200K sebelum script target | Target diproses lebih dulu; script non-target tidak menghentikan pencarian. |
| `oversizedTargetScriptIsSkippedWithoutPartialParsing` | Target 1,6M karakter, lalu target valid kecil | Target raksasa dilewati dengan alasan `TARGET_TOO_LARGE`; target valid berikutnya tetap diparse; tidak ada parsing parsial. |
| `multipleGenericScriptsDoNotHideOrDuplicateLargeTarget` | Tiga script generik + target besar | Semua script diparse; target tidak terduplikasi. |
| `multipleScriptsFixtureRemainsCompatible` | Fixture `embedded-json-multiple-scripts.html` | Tiga script generik + target tetap terbaca. |
| `invalidJsonScriptsDoNotBlockValidTarget` | Fixture JSON invalid sebelum/sesudah target | Parser tidak crash; target valid tetap diparse. |
| `scriptCountLimitIsEnforcedWithoutHidingPrioritizedTarget` | 30 script generik + target di akhir | `MAX_SCRIPTS` ditegakkan; target tampil pertama karena prioritas ID; 19 generik diperiksa. |
| `genericTextLimitIsEnforcedConsistently` | 25 script generik kecil tanpa target | Tepat 20 teks diterima; 20 elemen generik diperiksa; satu `SCRIPT_LIMIT_REACHED`. |
| `oversizedGenericScriptIsSkippedWithoutStoppingLaterScripts` | Script generik 600K, lalu script kecil, lalu target | Script raksasa dilewati dengan `GENERIC_TOO_LARGE`; script kecil dan target tetap diproses; dua elemen generik diperiksa. |
| `targetAfter150GenericScriptsIsFoundBeyondGenericExaminationLimit` | 150 script generik kecil, target di elemen terakhir | Target ditemukan karena pencarian `id` tidak dibatasi; target tampil pertama; 19 generik diperiksa sebelum batas 20 teks. |
| `genericExaminationLimitIsEnforcedWithSingleDiagnostic` | 150 script kosong | `examinedGenericScripts == MAX_EXAMINED_SCRIPTS`; tidak ada teks; satu `SCRIPT_LIMIT_REACHED`. |
| `jsonLdScriptsConsumeExaminationSlotsButNotCharacters` | 99 script JSON-LD, lalu satu script generik valid | Script generik tetap diterima; `examinedGenericScripts == 100`; tidak ada diagnostik skip. |
| `jsonLdScriptsDoNotMakeGenericExaminationLimitAmbiguous` | 100 script JSON-LD, lalu satu script generik valid | Script generik tidak dibaca karena slot pemeriksaan habis; satu `SCRIPT_LIMIT_REACHED`; batas tidak ambigu. |
| `priorityBudgetExhaustionStopsFurtherDiagnostics` | Dua target tepat 1.000.000 karakter, lalu target kecil | Dua target besar diterima (total 2.000.000); budget langsung habis; target kecil tidak diproses; tidak ada diagnostik tambahan. |
| `genericCumulativeBudgetIsEnforced` | Dua script generik 300K | Script pertama diterima; script kedua dicatat `BUDGET_EXHAUSTED`; total generik tidak melewati 512K. |

Fixture lama seperti `tiktok-universal.html`, `youtube-player.html`, `instagram-embedded.html`, `x-embedded.html`, `reddit-packaged.html`, dan test engine lama tetap dipertahankan tanpa perubahan.

### Hasil aktual

| Perintah | Hasil |
|---|---|
| `./gradlew --no-daemon --offline :app:testDebugUnitTest --tests 'id.my.mediaro.data.media.EmbeddedJsonMediaParserTest'` | **BLOCKED** — `SDK location not found. Define a valid SDK location with an ANDROID_HOME environment variable or by setting the sdk.dir path...` |
| `./gradlew --no-daemon --offline :app:testDebugUnitTest` (seluruh suite) | **BLOCKED** — alasan yang sama. |
| `./gradlew --no-daemon --offline :app:lintDebug` | **BLOCKED**: `SDK location not found...` |
| `git diff --check` | **PASS** — tidak ada whitespace error. |
| Pemeriksaan sintaks parser dengan Kotlin compiler dari distribusi Gradle + stub `org.json` | **PASS (bukan unit test)** — file parser berhasil dikompilasi; ini hanya validasi sintaks/visibilitas, bukan bukti perilaku runtime. |

Tidak ada klaim bahwa unit test lulus. Tidak ada klaim bahwa ekstraksi atau unduhan TikTok berhasil.

---

## G. Resource Safety

Ringkasan kebijakan:

- Body HTTP tetap dibatasi `SafeHttpFetcher.MAX_BODY_BYTES = 2 MiB`.
- Total karakter script yang diproses dibatasi 2.000.000.
- Satu script target dibatasi 1.500.000 karakter.
- Satu script generik dibatasi 512.000 karakter.
- Total script generik dibatasi 512.000 karakter.
- Jumlah teks script yang dikumpulkan dibatasi 20.
- Jumlah elemen `<script>` generik yang diperiksa dibatasi 100 (`MAX_EXAMINED_SCRIPTS`), terpisah dari `MAX_SCRIPTS`. JSON-LD dan script kosong menempati slot ini.
- Pencarian target berdasarkan atribut `id` menelusuri seluruh dokumen dan tidak dibatasi 100; ini disengaja agar target di akhir halaman tetap ditemukan. Yang dibatasi adalah pemeriksaan isi script generik, bukan pencarian ID target.
- Target diproses lebih dulu sehingga tidak kehabisan budget karena script generik.
- Script non-target yang terlalu besar tidak menghentikan pemeriksaan.
- Budget total yang habis langsung menghentikan tahap prioritas tanpa diagnostik tambahan.
- `SCRIPT_LIMIT_REACHED` dicatat maksimal satu kali.
- Batas jumlah objek JSON (`MAX_JSON_OBJECTS = 500`) dan kedalaman (`MAX_JSON_DEPTH = 8`) tetap dipertahankan.

Dengan kombinasi ini, halaman 2 MiB tidak dapat memicu pemrosesan script tanpa batas, tetapi payload rehydration yang terbukti pada audit tetap dapat dibaca.

---

## H. Compatibility

Consumer `EmbeddedJsonMediaParser` yang diperiksa:

| Consumer | Pemakaian | Dampak |
|---|---|---|
| `TikTokMediaExtractor` | `parseJsonScripts`, `findObjectWithKey` | Target rehydration kini tersedia. Tidak ada perubahan file TikTok. |
| `YouTubeMediaExtractor` | `parseJsonScripts`, `scriptTexts`, `extractObjectAfter`, `findObjectWithKey` | Tidak bergantung pada urutan; semua script tetap dipindai. |
| `InstagramMediaExtractor` | `parseJsonScripts`, `walk` | Tidak bergantung pada urutan. |
| `XMediaExtractor` | `parseJsonScripts`, `walk` | Tidak bergantung pada urutan. |
| `RedditMediaExtractor` | `parseJsonValue`, `parseJsonScripts`, `findObjectWithKey`, `walk` | Tidak bergantung pada urutan. |
| `PlatformMediaExtractorRegistry` | Konstruksi `EmbeddedJsonMediaParser()` | Constructor default tetap kompatibel. |
| `ScraperRepositoryImpl` | Konstruksi `EmbeddedJsonMediaParser()` | Constructor default tetap kompatibel. |
| `AppContainer` | Konstruksi `EmbeddedJsonMediaParser()` | Constructor default tetap kompatibel. |

API publik lama dipertahankan:

- `scriptTexts(document): List<String>`
- `parseJsonScripts(document): List<Any>`
- `parseJsonValue(value)`
- `extractObjectAfter(text, marker)`
- `walk`, `collectObjectsWithKey`, `findObjectWithKey`, helper `string`/`int`/`long`/`stringList`

Perubahan perilaku yang disengaja: script terprioritasi muncul lebih dulu di `scriptTexts()`. Tidak ditemukan consumer yang bergantung pada urutan dokumen mentah. Tidak ada perubahan pada provider lain, UI, download engine, atau release signing.

---

## I. Remaining Issues

Masih terbuka dan sengaja tidak diperbaiki pada Tahap 1:

- **AUD-02:** format video TikTok masih dapat menjadi `UNKNOWN` karena URL CDN tanpa ekstensi dan `video.format`/`mime_type` belum diteruskan.
- **AUD-03:** `webapp.reflow.video.detail` belum didukung.
- **AUD-04:** metadata `itemStruct.desc`/author belum dipakai sebagai fallback metadata halaman.
- **AUD-05:** status kosong masih disamakan dengan `NO_MEDIA_FOUND`.
- **AUD-06:** cakupan test live/device tetap terbatas.
- **AUD-07:** observability URL final di UI.
- **AUD-08:** batas jumlah script kini lebih aman terhadap urutan karena prioritas ID, tetapi pemetaan varian halaman tetap perlu diuji pada fixture live tambahan.
- **SEC-01:** validasi DNS tetap berada di fase unduhan dan tidak diubah.

Regression test baru belum dapat dijalankan di lingkungan ini karena Android SDK tidak tersedia. Hal ini harus diverifikasi pada CI/perangkat dengan SDK sebelum dianggap selesai.

---

## J. Limited Revision — Audit Results

Revisi terbatas ini menutup enam celah yang tersisa dari implementasi awal:

1. **Tidak ada lagi partisi penuh ke dua daftar.** Daftar `prioritized` dan `generic` dihapus. Parser memindai koleksi `<script>` secara langsung: pemindaian pertama hanya memproses elemen dengan ID prioritas, pemindaian kedua memproses elemen generik sambil menerapkan `MAX_EXAMINED_SCRIPTS` sejak elemen pertama. Tidak ada pengumpulan seluruh elemen ke daftar target dan daftar generik sebelum batas berlaku.
2. **Target di akhir dokumen tetap ditemukan.** Pencarian target memeriksa atribut `id` pada seluruh dokumen dan sengaja tidak dibatasi 100. Regression test `targetAfter150GenericScriptsIsFoundBeyondGenericExaminationLimit` menempatkan target setelah 150 script generik dan memverifikasi target tampil pertama.
3. **Batas pemrosesan generik jelas dan terpisah dari batas teks.** `examinedGenericScripts` tidak pernah melewati `MAX_EXAMINED_SCRIPTS = 100`. Regression test `genericExaminationLimitIsEnforcedWithSingleDiagnostic` memakai 150 script kosong sehingga batas 20 teks tidak tercapai lebih dulu, membuktikan batas pemeriksaan generik benar-benar ditegakkan.
4. **Definisi penghitung konsisten.** `examinedScripts` dan `examinedGenericScripts` menghitung elemen yang masuk tahap pemeriksaan, termasuk JSON-LD dan script kosong. JSON-LD tidak memanggil `data()` dan tidak memakai budget karakter, tetapi tetap menempati slot pemeriksaan generik. Ini diuji oleh `jsonLdScriptsConsumeExaminationSlotsButNotCharacters` dan `jsonLdScriptsDoNotMakeGenericExaminationLimitAmbiguous`.
5. **Tahap prioritas berhenti saat budget habis.** Setelah total 2.000.000 karakter terpakai, pemrosesan langsung berhenti tanpa diagnostik tambahan. Regression test `priorityBudgetExhaustionStopsFurtherDiagnostics` memverifikasi dua target 1.000.000 karakter diterima dan target kecil ketiga tidak diproses.
6. **`SCRIPT_LIMIT_REACHED` konsisten.** Entri ini muncul maksimal satu kali ketika `MAX_EXAMINED_SCRIPTS` atau `MAX_SCRIPTS` tercapai, dengan `scriptId = null` dan jumlah karakter 0. Banyak script kosong tidak menghasilkan diagnostik berulang. Budget yang tidak cukup tetap memakai `BUDGET_EXHAUSTED` untuk script yang tidak muat.

Audit dua fase:

- Pemrosesan tetap dua fase karena target memiliki batas ukuran dan prioritas budget yang berbeda dari script generik. Menggabungkannya menjadi satu fase akan mengorbankan jaminan bahwa target diproses lebih dulu.
- Tidak ada materialisasi dua daftar. Koleksi `<script>` dari Jsoup dipindai dua kali; pencarian atribut `id` untuk target tidak diklaim dibatasi oleh `MAX_EXAMINED_SCRIPTS`.
- `ScriptCollectionResult` tetap `internal`; penambahan field `examinedGenericScripts` tidak mengubah API publik.

Audit kompatibilitas consumer:

- `TikTokMediaExtractor`, `YouTubeMediaExtractor`, `InstagramMediaExtractor`, `XMediaExtractor`, dan `RedditMediaExtractor` tidak bergantung pada urutan `scriptTexts()`.
- Constructor default `EmbeddedJsonMediaParser()` tetap kompatibel.
- Tidak ada perubahan pada provider extractor, UI, download engine, atau release workflow.

Audit dokumentasi:

- Tabel batas, perilaku budget, diagnostik, daftar file, jumlah test, tabel test, dan resource safety telah diselaraskan dengan implementasi akhir.
- Jumlah regression test menjadi 15.
- `docs/TIKTOK-EXTRACTION-AUDIT.md` tetap tidak diubah.

Keterbatasan verifikasi:

- Unit test dan `lintDebug` masih **BLOCKED** karena Android SDK tidak tersedia di lingkungan ini.
- Pemeriksaan sintaks parser dengan Kotlin compiler + stub `org.json` **PASS**, tetapi itu bukan bukti perilaku runtime.
- Tidak ada klaim bahwa ekstraksi atau unduhan TikTok live berhasil.

---

## K. Next Phase

Rekomendasi untuk tahap berikutnya (AUD-02):

1. Teruskan `video.format` (`mp4`) dari payload TikTok ke `RawMediaCandidate.formatHint`.
2. Dukung pembacaan query `mime_type`/`mime` yang dikenal di `MediaFormatDetector` tanpa melonggarkan aturan `DownloadEligibility`.
3. Tambahkan test URL tanpa ekstensi + `mime_type=video_mp4` → `MediaFormat.MP4` dan `DownloadEligibility.isEligible == true`.
4. Setelah itu, tangani varian `webapp.reflow.video.detail` di `TikTokMediaExtractor` (bukan di shared parser).
5. Jalankan seluruh unit test dan lint pada lingkungan dengan Android SDK, lalu lakukan live device test dengan tautan yang sama seperti audit.

Tahap 1 ini tidak menyatakan bahwa ekstraksi media TikTok secara menyeluruh sudah selesai.
