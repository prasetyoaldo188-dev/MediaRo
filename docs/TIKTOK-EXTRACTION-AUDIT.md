# Audit Ekstraksi Media TikTok — MediaRo

Tanggal audit: 2026-12-05  
Mode: **AUDIT ONLY** (tidak ada perubahan source code aplikasi)  
Ruang lingkup utama: alur `vt.tiktok.com` → deteksi platform → fetch halaman → metadata → referensi media → handoff unduhan.

---

## 1. Executive Summary

**Status audit: COMPLETED (statis + live HTTP), dengan pengujian unit/device BLOCKED oleh lingkungan.**

MediaRo saat ini **gagal mengekstrak referensi media TikTok bukan karena URL resolver gagal**, tetapi karena parser JSON tertanam tidak pernah membaca payload utama TikTok.

Bukti utama:

1. Short link `https://vt.tiktok.com/ZSss4RDjS/` **berhasil** di-resolve oleh server TikTok melalui `301` ke URL video `https://www.tiktok.com/@<user>/video/<id>?...`.
2. Halaman video berhasil diambil (`200`, `text/html; charset=utf-8`, ±449 KB dengan User-Agent aplikasi). Halaman tersebut **memuat** `__UNIVERSAL_DATA_FOR_REHYDRATION__` berisi `__DEFAULT_SCOPE__` → `webapp.video-detail` → `itemInfo.itemStruct` → `video.playAddr`, `downloadAddr`, dan `bitrateInfo`.
3. `EmbeddedJsonMediaParser.scriptTexts()` memiliki batas kumulatif **128.000 karakter** dan melakukan `break` ketika sebuah `<script>` lebih besar dari sisa batas. Script rehydration TikTok pada audit ini berukuran **309.088 karakter** (UA aplikasi) dan **201.109 karakter** (UA browser mobile). Karena itu script tersebut **tidak pernah dimasukkan** ke daftar yang diparse.
4. Akibatnya `TikTokMediaExtractor` tidak menemukan `__DEFAULT_SCOPE__`, mengembalikan daftar kosong, dan `MediaExtractionEngine` melaporkan `NO_MEDIA_FOUND` — persis string UI **“Media belum ditemukan”** dan **“Hanya metadata. Tidak ada referensi media yang bisa diunduh.”** pada `strings.xml:154` dan `:159`.
5. Judul **“TikTok - Make Your Day”** juga terbukti: halaman SSR TikTok pada audit ini tidak mengirim `og:title`/`twitter:title`, sedangkan selector DOM di `TikTokScraper` (`[data-e2e=browse-video-desc]`) dirender oleh JavaScript dan tidak ada di HTML awal. Metadata jatuh ke `<title>` generik.

**Root cause yang terbukti:** batas 128K pada `EmbeddedJsonMediaParser` memotong payload rehydration TikTok sebelum dapat diparse.

**Blocker lapis kedua yang juga terbukti:** meskipun payload berhasil diparse, URL video TikTok tidak memiliki ekstensi file dan extractor tidak meneruskan `video.format` (`mp4`) maupun parameter query `mime_type=video_mp4`. `MediaFormatDetector` menghasilkan `UNKNOWN`, lalu `DownloadEligibility` menolak kandidat (`UNSUPPORTED_FORMAT`), sehingga tombol Unduh tidak muncul dan unduhan tidak akan lolos validasi signature.

**Catatan penting:** URL resolution sebenarnya **berhasil penuh** sampai URL video. Yang ditampilkan UI hanya `resolvedUrl.host` (`www.tiktok.com`), bukan URL final, sehingga terlihat seolah resolusi berhenti di domain. Ini masalah observability UI, bukan resolver.

Temuan: **1 P0, 2 P1, 3 P2, 3 P3**. Tidak ada source code aplikasi yang diubah. Satu-satunya file yang dibuat adalah laporan ini.

---

## 2. Repository State

| Item | Nilai |
|---|---|
| Direktori | `/data/data/com.termux/files/home/MediaRo` |
| Remote | `https://github.com/prasetyoaldo188-dev/MediaRo.git` |
| Branch | `main` |
| Commit | `32ef86eb1f95ca79e50af10b7597fdd4f37477bf` |
| Commit terakhir | `32ef86e 2026-12-05 14:45:56 +0700 Merge pull request #5 from prasetyoaldo188-dev/release/signed-apk-workflow` |
| Working tree | Bersih (`git status --porcelain` = 0 baris) |
| Ahead/behind | `0 / 0` terhadap `origin/main` |
| Backup `~/apk-dolo` | Tidak disentuh |

### 2.1 Skill / agent yang diperiksa

Daftar skill yang benar-benar terpasang di lingkungan OpenCode:

- `antislop`, `antislop-code`, `antislop-copywriting`, `antislop-human`, `antislop-layoutmobile`, `antislop-ui` (di `~/.config/opencode/skills` dan `~/.agents/skills`)
- `find-skills`, `hallmark` (di `~/.agents/skills`)
- `beatapi` (di `~/.claude/skills`)

Tidak ada skill khusus Android/Kotlin/reverse-engineering/QA yang terpasang. Skill `antislop-*` adalah aturan kualitas UI/teks, `hallmark` untuk desain halaman baru, `beatapi` untuk data sosial/web API; tidak ada yang relevan untuk audit implementasi scraper Android. Karena itu **tidak ada skill yang dipanggil** pada audit ini. Audit dilakukan langsung dengan pembacaan kode, penelusuran alur, grep, dan pengujian HTTP read-only.

Lingkungan juga mengekspos beberapa subagent (mis. Code Reviewer, Mobile App Builder, Test Automation Engineer), tetapi subagent bukan skill yang terpasang dan tidak dipakai untuk mengklaim hasil yang tidak diverifikasi.

### 2.2 Lingkungan pengujian

| Item | Nilai |
|---|---|
| OS | Termux/Linux Android (`aarch64`) |
| Gradle | 9.6.0 (wrapper tersedia) |
| JDK | 17.0.21.1 (Termux) |
| Android SDK | **Tidak tersedia** (`ANDROID_HOME`, `ANDROID_SDK_ROOT` kosong; tidak ada `local.properties`) |
| `adb` / perangkat | Tidak dipakai (sesuai aturan audit) |

---

## 3. Architecture Map

### 3.1 Alur aktual input → download handoff

```mermaid
flowchart TD
    A[HomeScreen: input URL] --> B[UrlCandidateExtractor / UrlParser]
    B --> C[PlatformCatalog: vt.tiktok.com -> TIKTOK, SHORT_LINK]
    C --> D[HomeViewModel.scrape]
    D --> E[ScraperRepositoryImpl.scrape]
    E --> F[UrlDetectionRepository.detectCandidate]
    F --> G[SafeHttpFetcher.fetch]
    G --> H[OkHttpScraperTransport GET<br/>UA MediaRo/0.2.0<br/>Accept text/html<br/>Accept-Language id-ID]
    H --> I{301/302?}
    I -- ya --> J[RedirectValidator<br/>host harus tetap katalog TIKTOK]
    J --> H
    I -- tidak --> K[200 text/html<br/>max 2 MB]
    K --> L[HtmlMetadataParser.parseDocument - Jsoup]
    L --> M[PlatformScraperRegistry.scraperFor TIKTOK]
    M --> N[HtmlMetadataParser.extract<br/>OG/Twitter/JSON-LD/title]
    N --> O[TikTokScraper.applyPlatform<br/>selector data-e2e]
    L --> P[MediaExtractionEngine.extract]
    P --> Q[DrmDetector]
    P --> R[HtmlMediaMetadataParser<br/>OG/Twitter/HTML/JSON-LD]
    P --> S[TikTokMediaExtractor]
    S --> T[EmbeddedJsonMediaParser.parseJsonScripts]
    T --> U[scriptTexts: budget 128.000 karakter<br/>break jika script lebih besar]
    U -. script rehydration 201K-309K tidak pernah dibaca .-> V[__DEFAULT_SCOPE__ tidak ditemukan]
    V --> W[return emptyList]
    R --> X[RawMediaCandidate]
    S --> X
    X --> Y[MediaCandidateFactory<br/>MediaUrlValidator + MediaFormatDetector]
    Y --> Z[MediaCandidateDeduplicator]
    Z --> AA[MediaExtractionResult<br/>SUCCESS / NO_MEDIA_FOUND / ...]
    O --> AB[ScraperResult]
    AA --> AB
    AB --> AC[MediaRoScraperResultCard]
    AC --> AD[MediaRoMediaCandidatesSection]
    AD --> AE{DownloadEligibility.isEligible?}
    AE -- format UNKNOWN --> AF[tidak ada tombol Unduh]
    AE -- eligible --> AG[MediaRoApp.startDownload]
    AG --> AH[DownloadCoordinator.start]
    AH --> AI[DownloadEngine]
    AI --> AJ[DownloadUrlValidator + DownloadDns<br/>validasi ulang URL/DNS/redirect]
    AI --> AK[DownloadContentValidator + MediaSignatureValidator]
```

### 3.2 Titik kegagalan yang terbukti

| Tahap | Status pada audit | Bukti |
|---|---|---|
| Deteksi domain/platform | Berhasil | `vt.tiktok.com` terdaftar di `PlatformCatalog` |
| Resolusi short link | **Berhasil penuh** | Live HTTP: `301` → URL video `www.tiktok.com/@<user>/video/<id>` |
| Fetch halaman | Berhasil | `200`, `text/html`, ±449 KB (UA aplikasi) |
| Batas ukuran body | Aman | 449 KB < 2 MB (`SafeHttpFetcher.MAX_BODY_BYTES`) |
| Metadata OG/Twitter | Tidak ada di halaman | HTML live tidak memuat `og:title`/`og:image`/`twitter:*` |
| Metadata DOM TikTok | Tidak ada di HTML awal | Selector `data-e2e` dirender JS |
| Metadata JSON `itemStruct.desc` | **Tidak dibaca** | Payload ada, extractor metadata tidak membacanya |
| Parsing rehydration JSON | **Gagal** | Script 309.088/201.109 karakter > budget 128.000 |
| Ekstraksi `playAddr`/`downloadAddr` | **Gagal** | `TikTokMediaExtractor` menerima daftar script kosong |
| Format media | Akan gagal walau diekstrak | URL tanpa ekstensi + `video.format=mp4` diabaikan |
| Eligibility unduhan | Akan menolak | `format UNKNOWN` → `UNSUPPORTED_FORMAT` |
| Handoff unduhan | Tidak tercapai | Tidak ada kandidat yang eligible |

---

## 4. File dan Function Inventory

### 4.1 Input, deteksi, dan resolusi

| File | Class/Function | Tanggung jawab | Catatan |
|---|---|---|---|
| `ui/screens/home/HomeScreen.kt` | `HomeScreen`, `UrlDetectionStatus.canRequestMetadata` | Input URL, tombol analisa/metadata, menampilkan kartu hasil | `HomeScreen.kt:127-224`, `:238-277`, `:369-372` |
| `data/url/UrlCandidateExtractor.kt` | `extract` | Mengambil URL dari teks share | `:11-18` |
| `data/url/UrlParser.kt` | `parse` | Validasi skema/host, platform, content kind, short link | `:11-68` |
| `data/url/PlatformCatalog.kt` | `platformFor`, `isShortLink`, `classify` | Katalog host TikTok termasuk `vt.tiktok.com`/`vm.tiktok.com` | `:15-26`, `:162-227` |
| `data/url/UrlSafety.kt` | `isSafeRequestUrl`, `resolveMetadataUrl` | Validasi sintaksis URL dan host katalog | `:14-49` |
| `data/url/UrlNormalizer.kt` | `normalize` | Normalisasi `HttpUrl` | `:12-18` |
| `data/url/UrlDetectionRepositoryImpl.kt` | `detect`, `detectCandidate` | Entry point deteksi | `:11-53` |

### 4.2 Fetch dan transport

| File | Class/Function | Tanggung jawab | Catatan |
|---|---|---|---|
| `data/scraper/ScraperRepositoryImpl.kt` | `scrape` | Orkestrasi deteksi → fetch → metadata → media | `:41-160`; `:90-134` |
| `data/scraper/fetch/SafeHttpFetcher.kt` | `fetch` | Redirect manual maks. 5, validasi status/content-type, batas 2 MB | `:18-99` |
| `data/scraper/fetch/RedirectValidator.kt` | `validateInitial`, `validateRedirect` | Host redirect harus tetap platform yang sama | `:11-31` |
| `data/scraper/transport/OkHttpScraperTransport.kt` | `get`, `readBody` | GET + header + batas body | UA: `MediaRo/${VERSION} (+GitHub)` `:22-29`, `:117-118` |
| `data/scraper/transport/ScraperHttpClient.kt` | `create` | `followRedirects(false)`, `Proxy.NO_PROXY`, `SafeDns` | `:9-17` |
| `data/network/http/MediaRoHttpClient.kt` | `create` | Timeout 15/30/30/60 detik | `:12-21` |
| `data/scraper/HtmlContentTypeValidator.kt` | `isSupported` | Hanya `text/html` / `application/xhtml+xml` | `:11-27` |

### 4.3 Metadata

| File | Class/Function | Tanggung jawab | Catatan |
|---|---|---|---|
| `data/scraper/parser/HtmlMetadataParser.kt` | `extract` | `og:*`, `twitter:*`, `<title>`, JSON-LD | `:20-69`; urutan title `:27-33` |
| `data/scraper/adapter/TikTokScraper.kt` | `applyPlatform` | Fallback selector `data-e2e` + `og:image` | `:11-22` |
| `data/scraper/adapter/PlatformScraperRegistry.kt` | `scraperFor` | Registry scraper per platform | `:6-22` |

### 4.4 Media extraction

| File | Class/Function | Tanggung jawab | Catatan |
|---|---|---|---|
| `data/media/MediaExtractionEngine.kt` | `extract` | Gabung kandidat generic + platform, validasi, dedup, status | `:19-115`; status `:90-105` |
| `data/media/EmbeddedJsonMediaParser.kt` | `scriptTexts`, `parseJsonScripts`, `findObjectWithKey`, `walk` | Membaca `<script>` JSON dan menelusuri objek | **`scriptTexts` `:9-22`; batas `:163`** |
| `data/media/TikTokMediaExtractor.kt` | `extract`, `addUrl`, `firstUrl` | Baca `__DEFAULT_SCOPE__` → `webapp.video-detail` → `itemStruct` | **`:17-111`; scope key `:25-29`** |
| `data/media/HtmlMediaMetadataParser.kt` | `parse` | Kandidat dari OG/Twitter/HTML/JSON-LD | `:17-33` |
| `data/media/MediaCandidateFactory.kt` | `create` | Validasi URL, deteksi format, availability | `:27-88` |
| `data/media/MediaUrlValidator.kt` | `validate` | HTTPS/port 443/host aman/panjang URL | `:28-71` |
| `data/media/MediaFormatDetector.kt` | `detect`, `extensionOf` | Deteksi format dari MIME/ekstensi/formatHint | **`extensionOf` `:58-69`** |
| `data/media/MediaCandidateDeduplicator.kt` | `deduplicate` | Dedup berdasarkan URL + tipe + format + manifest | `:12-31` |
| `data/media/DrmDetector.kt` | `detect` | Deteksi indikator DRM dari meta/link/script | `:12-51` |

### 4.5 UI hasil dan handoff unduhan

| File | Class/Function | Tanggung jawab | Catatan |
|---|---|---|---|
| `ui/components/MediaRoScraperResultCard.kt` | `ScraperResultCard`, `MetadataRows` | Menampilkan platform, kind, **host**, metadata, media | host saja `:149-154`; media `:170-178` |
| `ui/components/MediaRoMediaCandidatesSection.kt` | `MediaRoMediaCandidatesSection`, `MediaGroups`, `MediaCandidateRow` | Kelompokkan kandidat; tombol Unduh hanya jika eligible | `:148-157` |
| `domain/model/DownloadEligibility.kt` | `rejectionFor`, `isEligible`, `requestFor` | Syarat unduhan | **format UNKNOWN ditolak `:39-42`** |
| `ui/MediaRoApp.kt` | `startDownload` | Buat `DownloadRequest` dan mulai coordinator | `:89-113` |
| `data/download/DownloadCoordinator.kt` | `start`, `startJob` | Admission, scheduling, queue | `:60-83` |
| `data/download/engine/DownloadEngine.kt` | `execute`, validasi | Content-Type + signature file | signature `:224`, `:658` |
| `data/download/network/DownloadUrlValidator.kt` | `validate`, `validateRedirect` | Validasi ulang URL unduhan | `:28-76` |
| `data/download/network/DownloadDns.kt` | `lookup` | Tolak IP privat/reserved saat resolusi DNS | `:12-27` |

### 4.6 Test yang diperiksa

| File | Cakupan | Keterbatasan |
|---|---|---|
| `app/src/test/java/id/my/mediaro/data/media/PlatformMediaExtractorsTest.kt` | TikTok fixture kecil `tiktok-universal` | `:33-46`; fixture hanya ±600 byte |
| `app/src/test/resources/media/tiktok-universal.html` | Struktur `webapp.video-detail` sintetis | Tidak menguji ukuran >128K, `webapp.reflow.video.detail`, URL tanpa ekstensi |
| `app/src/test/java/id/my/mediaro/data/scraper/ScraperRepositoryImplTest.kt` | Fake fetcher + HTML kecil | Tidak memakai HTML TikTok nyata |
| `app/src/test/java/id/my/mediaro/data/media/MediaFormatDetectorTest.kt` | MIME/ekstensi/manifest | Tidak menguji `mime_type` query atau `video.format` |
| `app/src/test/java/id/my/mediaro/data/media/MediaExtractionEngineTest.kt` | Generic, unsafe, DRM, parse error | Tidak menguji payload TikTok besar |
| `app/src/androidTest/...` | Instrumented test | Tidak dijalankan (tanpa perangkat/emulator) |

---

## 5. Root Cause Analysis

### 5.1 Root cause utama (P0) — terbukti

`EmbeddedJsonMediaParser.scriptTexts()`:

```kotlin
// EmbeddedJsonMediaParser.kt:9-22
var remaining = MAX_SCRIPT_CHARACTERS          // 128_000
...
val data = script.data()
if (data.isBlank()) continue
if (data.length > remaining) break              // <-- berhenti total
remaining -= data.length
texts += data
```

`MAX_SCRIPT_CHARACTERS = 128_000` (`:163`).

Pada halaman TikTok nyata, script yang dibutuhkan adalah:

```html
<script id="__UNIVERSAL_DATA_FOR_REHYDRATION__" type="application/json">
  {"__DEFAULT_SCOPE__":{"webapp.video-detail":{...}}}
</script>
```

Ukuran script pada audit live:

- User-Agent aplikasi (`MediaRo/0.2.0 ...`): **309.088 karakter**
- User-Agent browser mobile: **201.109 karakter**

Keduanya > 128.000. Karena `break`, script tersebut tidak pernah masuk `texts`. `parseJsonScripts()` juga tidak pernah melihatnya. `TikTokMediaExtractor.extract()` kemudian:

```kotlin
val scope = roots...findObjectWithKey(it, "__DEFAULT_SCOPE__")... ?: return output
val item = scope.optJSONObject("webapp.video-detail")... ?: return output
```

`output` tetap kosong. `HtmlMediaMetadataParser` juga kosong karena halaman live tidak memiliki `og:video`/`og:image`/`twitter:*`/JSON-LD media. `MediaExtractionEngine` lalu mengembalikan:

```kotlin
MediaExtractionResult.empty(status = NO_MEDIA_FOUND, ...)
```

UI menampilkan `media_section_title_none` = **“Media belum ditemukan”** dan `scraper_result_metadata_only` = **“Hanya metadata. Tidak ada referensi media yang bisa diunduh.”** (`strings.xml:154`, `:159`). Ini identik dengan laporan pengguna.

**Reproduksi algoritma terhadap HTML live:**

| UA | Script terkumpul sebelum break | Total karakter | Script rehydration | Sisa budget saat break | `__DEFAULT_SCOPE__` terkumpul? |
|---|---|---|---|---|---|
| Aplikasi | 8 | 106.600 | 309.088 | 21.400 | Tidak |
| Browser mobile | 5 | 32.391 | 201.109 | 95.609 | Tidak |

Jadi kegagalan bukan pada jaringan, bukan pada redirect, dan bukan pada deteksi platform. Kegagalan terjadi di tahap pembacaan script.

### 5.2 Blocker lapis kedua (P1) — terbukti secara kode + data live

Semua URL video TikTok yang ditemukan pada payload live **tidak memiliki ekstensi file**:

- `https://v16-webapp-prime.tiktok.com/video/tos/.../?...&mime_type=video_mp4&...`
- `https://v19-webapp-prime.tiktok.com/video/tos/.../?...&mime_type=video_mp4&...`
- `https://www.tiktok.com/aweme/v1/play/?...`

`MediaFormatDetector.extensionOf()` hanya melihat path sebelum `?`/`#`, lalu mengambil substring setelah `/` terakhir. Karena path berakhir dengan `/`, hasilnya `null` → `MediaFormat.UNKNOWN`. Extractor TikTok juga tidak meneruskan:

- `video.format` yang bernilai `"mp4"` pada payload live, atau
- parameter query `mime_type=video_mp4`.

Akibatnya `MediaCandidateFactory` membuat kandidat dengan `format = UNKNOWN`. `DownloadEligibility.rejectionFor()` menolak:

```kotlin
if (candidate.format == MediaFormat.UNKNOWN ||
    candidate.format.mediaType != candidate.mediaType) {
    return DownloadRejection.UNSUPPORTED_FORMAT
}
```

Tombol Unduh tidak dirender (`MediaRoMediaCandidatesSection.kt:148`). Jika dipaksa, `MediaSignatureValidator.validate()` juga mengembalikan `false` untuk `MediaFormat.UNKNOWN` (`MediaSignatureValidator.kt:54-56`), sehingga unduhan tetap gagal.

Pada payload live: **14 URL video**, semuanya tanpa ekstensi, semuanya akan menjadi `UNKNOWN` jika hanya mengandalkan path.

### 5.3 Varian halaman TikTok (P1, laten) — terbukti ada

Dengan UA browser mobile, TikTok menyajikan struktur berbeda:

- UA aplikasi (bot-like): `__DEFAULT_SCOPE__` → `webapp.video-detail` (didukung kode).
- UA browser mobile: `__DEFAULT_SCOPE__` → `webapp.reflow.video.detail` (**tidak didukung kode**), `webapp.video-detail` tidak ada.

`TikTokMediaExtractor` hanya mencari `webapp.video-detail` (`:25-29`). Saat ini UA aplikasi masih mendapat varian yang didukung, jadi ini belum menjadi blocker aktif. Namun ini adalah risiko tinggi bila TikTok mengubah pemetaan UA/varian halaman.

### 5.4 Judul generik (P2) — terbukti

Halaman live memiliki:

```html
<title>TikTok - Make Your Day</title>
```

Tidak ada `og:title`, `twitter:title`, atau JSON-LD yang dipakai. `HtmlMetadataParser.extract()` memilih `document.title()` sebagai fallback (`:27-33`). `TikTokScraper.applyPlatform()` mencoba selector `[data-e2e=browse-video-desc]` dan `[data-e2e=browse-username]`, tetapi selector tersebut tidak ada di HTML SSR (dirender JS). Judul video sebenarnya ada di payload:

```json
"itemStruct": { "desc": "Pink Uma #umamusume ..." }
```

Namun metadata extractor tidak membacanya. Karena `ScraperMetadata.hasCoreMetadata` membutuhkan `title != null && description != null`, hasilnya `PARTIAL_SUCCESS` dengan judul generik — sesuai tampilan pengguna.

### 5.5 Status tidak jujur (P2) — berdasarkan kode

`TikTokMediaExtractor` mengembalikan `output` kosong pada beberapa kondisi (`?: return output`), termasuk saat:

- `__DEFAULT_SCOPE__` tidak ditemukan,
- `webapp.video-detail` tidak ada,
- `itemStruct` tidak ada.

`MediaExtractionEngine` tidak dapat membedakan “struktur berubah”, “video tidak tersedia”, “akses/region dibatasi”, dan “halaman memang tidak punya media”. Semua menjadi `NO_MEDIA_FOUND`. `statusCode`/`statusMsg` di `webapp.video-detail` diabaikan. Status `SOURCE_METADATA_UNAVAILABLE` ada di enum tetapi tidak pernah dipancarkan oleh kode produksi (grep hanya menemukan deklarasi dan UI mapping).

### 5.6 Hipotesis yang tidak lagi dipakai

Interpretasi awal “URL resolution gagal sebagian” **tidak terbukti**. Live HTTP menunjukkan `301` langsung ke URL video. Interpretasi “metadata halaman umum, bukan metadata video” **terbukti**. Interpretasi “tahap referensi media belum terbukti berhasil” **terbukti** dan penyebabnya sudah diidentifikasi.

---

## 6. Findings

### AUD-01 — P0 Critical — Payload rehydration TikTok tidak pernah diparse karena batas 128K

- **Lokasi:** `app/src/main/java/id/my/mediaro/data/media/EmbeddedJsonMediaParser.kt:9-22`, konstanta `:163`; dampak di `TikTokMediaExtractor.kt:17-29`; status di `MediaExtractionEngine.kt:44-62`.
- **Bukti:**
  - Live HTML UA aplikasi: script `__UNIVERSAL_DATA_FOR_REHYDRATION__` = 309.088 karakter.
  - Live HTML UA browser mobile: 201.109 karakter.
  - `MAX_SCRIPT_CHARACTERS = 128_000`.
  - Reproduksi algoritma: script rehydration tidak masuk daftar; `__DEFAULT_SCOPE__` tidak ditemukan.
  - UI string yang muncul persis: “Media belum ditemukan” (`strings.xml:159`).
- **Dampak:** 100% kegagalan ekstraksi media TikTok pada halaman video nyata, meskipun halaman berisi `playAddr`, `downloadAddr`, dan `bitrateInfo`.
- **Penyebab:** budget kumulatif 128K + `break` saat satu script lebih besar dari sisa budget. Script besar yang justru dibutuhkan tidak pernah diparse. Budget juga dihabiskan oleh script lain (mis. `chunk-manifest` 73.746 karakter).
- **Rekomendasi:** baca script berdasarkan `id` (`__UNIVERSAL_DATA_FOR_REHYDRATION__`) dengan batas per-script yang realistis (mis. 1–2 MB, selaras `MAX_BODY_BYTES`); jangan gunakan `break` untuk script tak relevan (gunakan `continue`/lewati); pertahankan batas total yang aman. Tambahkan test dengan payload >128K.

### AUD-02 — P1 High — Format video TikTok menjadi UNKNOWN sehingga unduhan selalu ditolak

- **Lokasi:** `MediaFormatDetector.kt:58-69`; `TikTokMediaExtractor.kt:37-54`, `:113-141`; `DownloadEligibility.kt:39-42`; `MediaSignatureValidator.kt:54-56`.
- **Bukti:**
  - 14 URL video live semuanya berbentuk path berakhir `/` tanpa ekstensi, dengan query `mime_type=video_mp4`.
  - Payload `video.format = "mp4"`, `codecType = "h264"`, `definition = "540p"`, tetapi extractor tidak meneruskannya.
  - `extensionOf()` mengembalikan `null` → `MediaFormat.UNKNOWN`.
  - `DownloadEligibility` menolak `UNKNOWN` sebagai `UNSUPPORTED_FORMAT`.
- **Dampak:** setelah AUD-01 diperbaiki, kandidat video akan tampil tetapi **tombol Unduh tetap tidak muncul**. Jika dipaksa, signature validator menolak.
- **Penyebab:** deteksi format hanya memakai MIME eksplisit dari `RawMediaCandidate.mimeType`/`formatHint` dan ekstensi path; tidak membaca `video.format` maupun `mime_type` di query URL.
- **Rekomendasi:** teruskan `formatHint = video.format` dan/atau `mimeType` yang diturunkan dari `mime_type` query ke `RawMediaCandidate`; tambahkan dukungan query `mime_type`/`mime` yang dikenal di `MediaFormatDetector`; jangan melonggarkan `DownloadEligibility` untuk `UNKNOWN`.

### AUD-03 — P1 High — Extractor TikTok hanya mendukung `webapp.video-detail`, bukan `webapp.reflow.video.detail`

- **Lokasi:** `TikTokMediaExtractor.kt:25-29`.
- **Bukti:** live HTML UA browser mobile memiliki `__DEFAULT_SCOPE__` dengan key `webapp.reflow.video.detail` dan **tidak** memiliki `webapp.video-detail`; `itemStruct` tetap berisi `playAddr`/`downloadAddr`.
- **Dampak:** jika TikTok menyajikan varian reflow (mis. UA berubah, A/B test, region, atau perubahan server), ekstraksi mengembalikan kosong meskipun payload lengkap.
- **Penyebab:** satu key scope di-hardcode.
- **Rekomendasi:** coba `webapp.video-detail` lalu fallback `webapp.reflow.video.detail`; letakkan logika ini tetap di `TikTokMediaExtractor.kt` (satu provider satu file), bukan di shared parser. Tambahkan fixture reflow.

### AUD-04 — P2 Medium — Judul/author video tidak diambil dari `itemStruct`, sehingga tampil judul generik

- **Lokasi:** `TikTokScraper.kt:11-22`; `HtmlMetadataParser.kt:27-33`; `TikTokMediaExtractor.kt:31` (hanya title untuk kandidat media, bukan metadata halaman).
- **Bukti:** halaman live: `<title>TikTok - Make Your Day</title>`, tanpa OG/Twitter; `itemStruct.desc` berisi judul/deskripsi video nyata; selector `data-e2e` tidak ada di HTML SSR.
- **Dampak:** pengguna melihat “TikTok – Make Your Day” dan mengira metadata video tidak ditemukan; metadata video sebenarnya ada di payload.
- **Penyebab:** metadata hanya dibaca dari meta/DOM generik; tidak ada fallback ke JSON rehydration.
- **Rekomendasi:** di `TikTokScraper`/parser TikTok, baca `itemStruct.desc` dan author (`uniqueId`/`nickname`) sebagai fallback; jika payload video tidak ada, jangan sajikan `<title>` generik sebagai judul video (bedakan “judul halaman” vs “judul video”).

### AUD-05 — P2 Medium — Hasil kosong disamakan dengan `NO_MEDIA_FOUND`; status/akses tidak dibedakan

- **Lokasi:** `TikTokMediaExtractor.kt:24,29`; `MediaExtractionEngine.kt:44-62`; `MediaExtractionStatus.kt:15` (`SOURCE_METADATA_UNAVAILABLE` tidak dipakai).
- **Bukti:** seluruh `?: return output` menghasilkan list kosong tanpa error; `statusCode`/`statusMsg` `webapp.video-detail` diabaikan; `SOURCE_METADATA_UNAVAILABLE` tidak pernah dipancarkan di kode produksi.
- **Dampak:** kegagalan struktural, video dihapus/privat, atau pembatasan akses/region semuanya tampil sebagai “Media belum ditemukan”, sehingga sulit didiagnosis dan berpotensi menyesatkan pengguna.
- **Penyebab:** kontrak `PlatformMediaExtractor.extract()` hanya mengembalikan `List`, tidak membawa alasan kegagalan; engine hanya membedakan exception vs kosong.
- **Rekomendasi:** tambahkan hasil terstruktur/alasan (mis. exception khusus TikTok yang dipetakan engine ke `SOURCE_METADATA_UNAVAILABLE`, `ACCESS_RESTRICTED`, atau `PARSE_ERROR`), dan baca `statusCode`/`statusMsg`. Jangan mengubah semua provider sekaligus; mulai dari TikTok dengan test.

### AUD-06 — P2 Medium — Test tidak merepresentasikan halaman TikTok nyata

- **Lokasi:** `app/src/test/resources/media/tiktok-universal.html` (±600 byte); `PlatformMediaExtractorsTest.kt:33-46`; `MediaFormatDetectorTest.kt`; `ScraperRepositoryImplTest.kt`.
- **Bukti:** fixture hanya `webapp.video-detail`, script kecil, URL `.mp4` ber-ekstensi, tanpa `reflow`, tanpa query `mime_type`, tanpa payload besar.
- **Dampak:** seluruh unit test TikTok lulus meskipun implementasi gagal pada halaman nyata. Bug AUD-01/AUD-02/AUD-03 tidak terdeteksi.
- **Penyebab:** tidak ada regression test berbasis payload live yang disanitasi; tidak ada test batas ukuran script.
- **Rekomendasi:** tambahkan fixture sintetis >128K (tanpa token), fixture varian `webapp.reflow.video.detail`, URL tanpa ekstensi + `mime_type=video_mp4` + `video.format=mp4`, dan test eligibility/signature.

### AUD-07 — P3 Low — UI hanya menampilkan host URL hasil resolusi, bukan URL final

- **Lokasi:** `MediaRoScraperResultCard.kt:149-154`.
- **Bukti:** kode memanggil `result.resolvedUrl?.toHttpUrlOrNull()?.host` lalu menampilkan `host` saja. Pengguna melihat “Domain: www.tiktok.com”.
- **Dampak:** menyulitkan diagnosis; pengguna/QA dapat menyimpulkan resolusi berhenti di domain padahal URL final sudah lengkap (termasuk path video). Ini berkontribusi pada interpretasi awal yang keliru.
- **Penyebab:** desain kartu hanya menampilkan host untuk menghindari URL panjang/token.
- **Rekomendasi:** tampilkan path/segmen penting (tanpa query sensitif) atau indikator “URL video terdeteksi”, dan sediakan detail status tahap ekstraksi. Jangan menampilkan signature/token.

### AUD-08 — P3 Low — Batas `MAX_SCRIPTS = 20` dan budget kumulatif rapuh terhadap urutan script

- **Lokasi:** `EmbeddedJsonMediaParser.kt:161-165`.
- **Bukti:** halaman live memiliki 75 `<script>`; rehydration berada di indeks 11 (UA aplikasi) dan 7 (UA browser). Jika urutan berubah atau rehydration bergeser setelah indeks 20, script tidak akan dibaca meskipun ukurannya kecil.
- **Dampak:** kegagalan laten jika TikTok mengubah susunan halaman.
- **Penyebab:** pemilihan script berbasis urutan + budget total, bukan `id`/marker.
- **Rekomendasi:** cari script berdasarkan `id`/marker terlebih dahulu; batas jumlah script hanya sebagai pengaman fallback.

### SEC-01 — P3 Low — Validasi URL kandidat media bersifat sintaksis sampai tahap unduhan

- **Lokasi:** `MediaUrlValidator.kt:28-71`; `DownloadUrlValidator.kt:28-76`; `DownloadDns.kt:12-27`.
- **Bukti:** extractor tidak melakukan DNS lookup/koneksi (by design). Validasi host/IP publik baru dilakukan di `DownloadDns` saat unduhan.
- **Dampak:** secara teori, hostname publik yang mengarah ke IP privat dapat lolos tahap tampilan kandidat; namun tidak ada koneksi yang dilakukan saat ekstraksi, dan unduhan menolak IP non-publik. Ini residual risk, bukan kerentanan yang terbukti.
- **Penyebab:** pemisahan fase ekstraksi (tanpa jaringan tambahan) dan fase unduhan (validasi jaringan).
- **Rekomendasi:** pertahankan pemisahan ini; pastikan semua jalur unduhan benar-benar memakai `DownloadDns` dan validasi redirect per hop. Jangan menambahkan DNS lookup ke fase ekstraksi tanpa kebutuhan.

---

## 7. Test Results

### 7.1 Yang benar-benar dijalankan

| Pengujian | Metode | Hasil |
|---|---|---|
| Pemeriksaan repository | `pwd`, `git status`, `git branch`, `git log`, `git remote -v` | Bersih, `main`, commit `32ef86e`, sinkron dengan `origin/main` |
| Inventarisasi file | `find`, `grep`, pembacaan file | ±35 file utama diperiksa |
| Live HTTP short link (UA aplikasi) | `curl` GET read-only, `-L`, UA dan header meniru `OkHttpScraperTransport` | `301` → URL video; `200`; `text/html; charset=utf-8`; 449.312 byte |
| Live HTTP short link (UA browser mobile) | `curl` GET read-only dengan UA Chrome Android | `301` → URL video yang sama; `200`; 402.519 byte |
| Analisis payload | Parse HTML/JSON live di luar repo | Rehydration 309.088/201.109 karakter; `itemStruct`, `playAddr`, `downloadAddr`, `bitrateInfo` ada |
| Reproduksi algoritma `scriptTexts` | Simulasi deterministik di luar repo terhadap HTML live | Script rehydration tidak pernah masuk daftar; `__DEFAULT_SCOPE__` tidak ditemukan |
| Analisis format | Simulasi `extensionOf` + data live | 14 URL video tanpa ekstensi; format akan `UNKNOWN`; eligibility menolak |
| Pemeriksaan DRM | Scan token DRM pada payload live | Tidak ada indikator (`widevine`, `fairplay`, `playready`, `pssh`, `encrypted`, `drm`) |
| Secret scan | `grep` untuk API key/secret/token/log | Tidak ditemukan secret; tidak ada logging URL |
| Unit test Gradle | `./gradlew --no-daemon --offline :app:testDebugUnitTest` | **BLOCKED**: `SDK location not found` (tidak ada Android SDK/`ANDROID_HOME`) |
| Build/lint | Tidak dijalankan | **BLOCKED** oleh ketiadaan Android SDK |
| Instrumented/device test | Tidak dijalankan | Sesuai aturan audit: tanpa ADB/USB/root/perangkat lain |

Catatan: simulasi algoritma di atas adalah reproduksi perilaku kode (bukan eksekusi unit test Kotlin). Hasilnya konsisten dengan pembacaan source dan dengan gejala UI yang dilaporkan.

### 7.2 Yang tidak diklaim

- Tidak ada klaim bahwa unit test lulus; Gradle gagal sebelum test berjalan.
- Tidak ada klaim pengujian perangkat fisik/emulator.
- Tidak ada klaim bahwa perbaikan sudah diterapkan atau TikTok sudah berfungsi setelah audit.

---

## 8. Security Review

### 8.1 Kontrol yang sudah baik

| Kontrol | Implementasi | Status |
|---|---|---|
| HTTPS-only | `HttpsOnlyInterceptor`, `UrlSafety`, `MediaUrlValidator` | Baik |
| Redirect scraper dibatasi | `RedirectValidator` + katalog platform + maks. 5 | Baik |
| DNS scraper aman | `ScraperHttpClient` memakai `SafeDns`; `Proxy.NO_PROXY` | Baik |
| Batas body | 2 MB (deklarasi + streaming) | Baik; halaman live 449 KB |
| Content-Type | Hanya `text/html`/`application/xhtml+xml` | Baik |
| SSRF download | `DownloadUrlValidator` + `DownloadDns` menolak IP privat/reserved; redirect maks. 5 | Baik |
| Cleartext | `usesCleartextTraffic=false` + network security config | Baik |
| Secret | Tidak ada API key/secret di source; tidak ada logging URL | Baik |
| DRM/CAPTCHA/paywall | Tidak ada bypass; hanya deteksi | Baik |
| Third-party provider | Tidak ada; ADR 0002 | Baik |

### 8.2 Residual risk

- **SEC-01 (P3):** validasi host/IP kandidat media baru dilakukan saat unduhan; tidak ada koneksi saat ekstraksi. Dapat diterima selama semua jalur unduhan memakai `DownloadDns` dan validasi redirect.
- **Akses/region:** TikTok dapat membatasi konten. Saat ini pembatasan tersebut tidak dibedakan dari “tidak ada media” (lihat AUD-05), sehingga pengguna tidak mendapat pesan yang tepat. Tidak ada upaya melewati pembatasan, dan itu memang benar.
- **Retensi URL bertanda tangan:** URL CDN membawa signature/expiry. URL tidak ditulis ke log dan disimpan terenkripsi untuk tugas aktif; pastikan tidak ada perubahan yang menambahkan logging URL.
- **Ukuran body:** 2 MB memberi ruang sekitar 4,4× terhadap halaman live 449 KB. Jika TikTok memperbesar halaman, akan muncul `RESPONSE_TOO_LARGE`. Ini bukan temuan aktif, tetapi perlu dipantau.

---

## 9. Regression Risk

| Area | Risiko | Mitigasi |
|---|---|---|
| `EmbeddedJsonMediaParser` (shared) | Dipakai TikTok, YouTube, Instagram, X, Reddit. Menaikkan batas script dapat menambah memori/CPU pada halaman 2 MB. | Batas per-script dan total yang eksplisit, tetap di bawah `MAX_BODY_BYTES`; test semua extractor dengan script besar. |
| `MediaFormatDetector` (shared) | Menambah parsing `mime_type` query dapat menimbulkan false positive pada URL non-media. | Hanya terima MIME yang dikenal (`video/*`, `audio/*`, `image/*`) dan prioritaskan `formatHint` eksplisit; tambahkan test negatif. |
| `TikTokMediaExtractor` | Fallback `webapp.reflow.video.detail` harus tetap di file TikTok, bukan shared parser, agar tidak mencampur logika provider. | Satu provider satu file; test fixture per varian. |
| `MediaExtractionEngine` | Perubahan status (mis. `SOURCE_METADATA_UNAVAILABLE`) memengaruhi UI semua provider. | Tambahkan mapping status + test; jangan ubah perilaku provider lain tanpa test. |
| `ScraperRepositoryImpl` | Tidak perlu diubah untuk perbaikan ini. | Pertahankan satu fetch; jangan menambah request kedua. |
| `DrmDetector` | Jika budget dinaikkan, payload besar dapat dipindai dan memicu false positive `drm`/`encrypted`. | Uji payload live; saat ini tidak ada token DRM pada rehydration TikTok; jangan menaikkan budget tanpa test. |
| `DownloadEligibility` | Jangan melonggarkan aturan `UNKNOWN` hanya agar tombol muncul; itu menurunkan validasi. | Perbaiki deteksi format, bukan eligibility. |

---

## 10. Recommended Remediation Plan

Urutan dari akar masalah paling mendasar. **Belum ada yang diterapkan pada audit ini.**

1. **Perbaiki `EmbeddedJsonMediaParser` (P0).**
   - Tambahkan metode untuk mengambil script berdasarkan `id`/marker (khususnya `__UNIVERSAL_DATA_FOR_REHYDRATION__`).
   - Naikkan batas per-script secara realistis (mis. 1–2 MB, selaras `MAX_BODY_BYTES`), atau hilangkan budget kumulatif untuk script yang dicari berdasarkan id.
   - Ganti `break` saat `data.length > remaining` dengan `continue` untuk script yang tidak relevan, agar satu script besar tidak memblokir script lain.
   - Pertahankan batas total agar tidak terjadi memory pressure.
2. **Perbaiki format media TikTok (P1).**
   - Teruskan `video.format` (`mp4`) sebagai `formatHint` untuk `playAddr`, `downloadAddr`, dan `bitrateInfo`.
   - Dukung `mime_type` query di `MediaFormatDetector` (hanya nilai MIME yang dikenal) atau isi `mimeType` dari query di extractor.
   - Tambahkan test: URL tanpa ekstensi + `mime_type=video_mp4` → `MP4`; `DownloadEligibility.isEligible` true.
3. **Dukung varian reflow TikTok (P1).**
   - Coba `webapp.video-detail`, lalu `webapp.reflow.video.detail`.
   - Jangan ubah shared parser untuk kekhususan ini.
4. **Ambil metadata video dari `itemStruct` (P2).**
   - `desc`, author (`uniqueId`/`nickname`), dan `shareMeta` sebagai fallback.
   - Jangan tampilkan `<title>` generik sebagai judul video jika payload video tersedia.
5. **Perbaiki kejujuran status (P2).**
   - Bedakan `NO_MEDIA_FOUND`, `SOURCE_METADATA_UNAVAILABLE`, `ACCESS_RESTRICTED`, dan `PARSE_ERROR` berdasarkan keberadaan scope/`statusCode`/`statusMsg`.
   - Petakan ke UI dengan pesan yang sesuai.
6. **Tambah regression test (P2).**
   - Fixture >128K dengan `__UNIVERSAL_DATA_FOR_REHYDRATION__`.
   - Fixture bot (`webapp.video-detail`) dan mobile (`webapp.reflow.video.detail`), disanitasi tanpa signature/token asli.
   - Test format/eligibility/signature untuk URL tanpa ekstensi.
   - Test shared parser untuk YouTube/Instagram/X/Reddit dengan script besar.
7. **Perbaiki observability UI (P3).**
   - Tampilkan path/segmen URL final (tanpa query sensitif) atau indikator “video terdeteksi”, plus status tahap ekstraksi.
8. **Verifikasi menyeluruh.**
   - Unit test, lint, integration test dengan fake fetcher, lalu live device test dengan tautan persis.

---

## 11. Verification Plan

Setiap perbaikan harus dibuktikan dengan bukti yang dapat direproduksi:

### 11.1 Unit test (deterministik)

| Test | Ekspektasi |
|---|---|
| `scriptTexts` dengan payload rehydration 309K | Script masuk hasil; `__DEFAULT_SCOPE__` ditemukan |
| `TikTokMediaExtractor` fixture bot | Minimal 1 `RawMediaCandidate` video dengan `playAddr` |
| `TikTokMediaExtractor` fixture reflow | Minimal 1 kandidat video; tidak kosong |
| `MediaFormatDetector` URL `/.../?mime_type=video_mp4` | `MP4`, `VIDEO` |
| `MediaCandidateFactory` + `DownloadEligibility` | Kandidat TikTok eligible; `rejectionFor == null` |
| `MediaSignatureValidator` MP4 | `VALID` untuk prefix `ftyp` |
| `MediaExtractionEngine` fixture bot/reflow | `SUCCESS`, `videoCount > 0` |
| Regression YouTube/Instagram/X/Reddit dengan script besar | Kandidat tetap ditemukan; tidak ada regresi |

### 11.2 Integration test

`ScraperRepositoryImpl` dengan `FakePageFetcher` yang mengembalikan HTML TikTok hidup yang sudah disanitasi:

- `status = PARTIAL_SUCCESS/SUCCESS` (sesuai metadata),
- `resolvedUrl` berisi path video,
- `contentKind = VIDEO`,
- `mediaExtraction.status = SUCCESS`,
- `mediaExtraction.videoCount >= 1`,
- tidak ada request kedua (`requestedUrls.size == 1`).

### 11.3 Live test (manual, perangkat)

Gunakan tautan persis `https://vt.tiktok.com/ZSss4RDjS/` pada perangkat:

1. Tekan “Periksa Metadata”.
2. Pastikan domain/host `www.tiktok.com`, jenis `Video`.
3. Pastikan judul berasal dari `itemStruct.desc` (bukan “TikTok - Make Your Day”), atau ada indikator jelas jika metadata video tidak tersedia.
4. Pastikan daftar video muncul, bukan “Media belum ditemukan”.
5. Pastikan tombol Unduh muncul pada kandidat video.
6. Unduh satu kandidat; pastikan `DownloadContentValidator` dan `MediaSignatureValidator` menerima `ftyp` MP4; file tersimpan.
7. Ulangi dengan tautan video langsung (`https://www.tiktok.com/@<user>/video/<id>`) untuk memastikan bukan hanya short link.

### 11.4 Security verification

- Konfirmasi tidak ada URL bertanda tangan di log.
- Konfirmasi redirect scraper tetap dibatasi katalog platform.
- Konfirmasi `DownloadDns` menolak hostname yang resolve ke IP privat.
- Konfirmasi tidak ada cookie/credential/DRM bypass yang ditambahkan.

### 11.5 Regression verification

- Jalankan seluruh unit test yang ada.
- Jalankan `lintDebug`.
- Uji minimal satu URL YouTube/Instagram/X/Reddit dengan fixture besar untuk memastikan perubahan shared parser tidak merusak provider lain.

---

## 12. Remaining Unknowns

| Hal yang belum pasti | Alasan / batasan |
|---|---|
| Apakah APK release yang diuji pengguna identik dengan commit `32ef86e` | APK tidak diperiksa (direktori `~/apk-dolo` tidak disentuh); audit dilakukan pada `main` yang bersih dan gejalanya cocok persis |
| Apakah TikTok akan menyajikan varian halaman yang sama di region/perangkat pengguna pada waktu pengujian | Live test dilakukan dari Termux dengan `Accept-Language: id-ID`, region halaman `ID`; varian dapat berubah karena A/B test/geo |
| Hasil unit test Kotlin yang sebenarnya | Tidak dapat dijalankan: Android SDK tidak tersedia (`SDK location not found`) |
| Hasil build/lint APK | Tidak dijalankan karena keterbatasan SDK |
| Pengujian perangkat fisik | Tidak dilakukan; sesuai aturan audit tanpa ADB/USB/root |
| Status hukum/ToS jangka panjang TikTok | Tidak diaudit; aplikasi hanya mengambil halaman publik tanpa bypass |
| Apakah semua video TikTok memakai pola URL CDN yang sama | Hanya satu tautan live yang diuji; pola `playAddr`/`downloadAddr`/`bitrateInfo` konsisten pada payload tersebut |
| Apakah `bitrateInfo` selalu ada | Pada varian bot ada; pada varian browser mobile tidak ada (hanya `playAddr`/`downloadAddr`) |

---

## Lampiran A — Bukti Live HTTP (ringkas, tanpa token/signature)

| Item | UA aplikasi | UA browser mobile |
|---|---|---|
| URL awal | `https://vt.tiktok.com/ZSss4RDjS/` | sama |
| Status redirect | `301 Moved Permanently` | sama |
| Lokasi redirect | `https://www.tiktok.com/@<user>/video/<id>?...` | sama |
| Status final | `200` | `200` |
| Content-Type | `text/html; charset=utf-8` | sama |
| Ukuran body | 449.312 byte | 402.519 byte |
| `<title>` | `TikTok - Make Your Day` | sama |
| `og:title` / `og:image` | Tidak ada | Tidak ada |
| `__UNIVERSAL_DATA_FOR_REHYDRATION__` | Ada | Ada |
| Ukuran script rehydration | 309.088 karakter | 201.109 karakter |
| Scope key video | `webapp.video-detail` | `webapp.reflow.video.detail` |
| `itemStruct.desc` | Ada | Ada |
| `video.playAddr` / `downloadAddr` | Ada | Ada |
| `video.bitrateInfo` | Ada (4 entri) | Tidak ada |
| `video.format` | `mp4` | `mp4` |
| Indikator DRM di payload | Tidak ada | Tidak ada |

**Catatan:** URL CDN lengkap beserta `signature`, `expire`, dan token tidak dicantumkan dalam laporan ini.

---

## Lampiran B — Perintah reproduksi

```bash
# Repository
cd ~/MediaRo
git status --short --branch
git rev-parse HEAD

# Live HTTP (read-only; meniru header transport aplikasi)
curl -sS -D /tmp/hdr.txt -o /tmp/tiktok.html -L --max-redirs 5 \
  -A 'MediaRo/0.2.0 (+https://github.com/prasetyoaldo188-dev/MediaRo)' \
  -H 'Accept: text/html,application/xhtml+xml' \
  -H 'Accept-Language: id-ID,id;q=0.9,en;q=0.8' \
  'https://vt.tiktok.com/ZSss4RDjS/'

# Unit test (akan gagal tanpa Android SDK)
./gradlew --no-daemon --offline :app:testDebugUnitTest
```

---

## Lampiran C — Kesimpulan satu paragraf

MediaRo sudah benar dalam mengenali domain, menolak skema tidak aman, mengikuti redirect, dan mengambil halaman video TikTok. Kegagalan terjadi setelah halaman diterima: parser JSON tertanam membatasi pembacaan script ke 128K dan berhenti sebelum script rehydration TikTok (201K–309K) yang memuat `playAddr`/`downloadAddr`; akibatnya media tidak pernah ditemukan. Setelah itu diperbaiki, deteksi format masih akan menolak URL CDN TikTok yang tidak berekstensi, sehingga unduhan tetap tidak tersedia sampai `video.format`/`mime_type` diteruskan. Perbaikan harus dimulai dari parser, lalu format, lalu varian reflow dan metadata, dengan test regresi berbasis payload nyata yang disanitasi.
