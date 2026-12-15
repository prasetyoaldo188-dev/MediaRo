# Prompt Review — 2026-12-15

## Aturan
- Jangan ubah kode apa pun di fase ini.
- Jangan jalankan `assembleDebug`.
- Jangan commit.
- Tugas: baca, analisis, tulis temuan ke file `.md`.

## Masalah yang Direview

### M1: 1080p tidak muncul
Gejala: di layar hasil hanya muncul 720p dan Audio. Tidak ada 1080p.

Fakta:
- ssstik.io punya opsi "Tanpa watermark HD".
- Opsi HD butuh bypass iklan (langkah POST tambahan).
- Flow HD ssstik (referensi yeweroooo/scrapping):
  1. GET https://ssstik.io/ → ambil token `s_tt`.
  2. POST /abc?url=dl dengan form `{id, locale, tt}` + header `HX-Request: true`, `HX-Target`, `Origin`, `Referer`.
  3. Di HTML hasil, cari elemen `#hd_download` dengan atribut `data-directurl="/abc?url=..."`.
  4. POST path `data-directurl` tersebut dengan body `tt=`, header `HX-Request: true`.
  5. Baca header respons `hx-redirect` → itulah URL HD asli.

Yang direview:
- SsstikProvider.kt — apakah flow HD di atas sudah diimplementasikan?
- TikWmProvider.kt — apakah hdplay diambil dan dipetakan ke label 1080p?
- MediaStreamSizeResolver.kt — apakah kandidat HD dibuang karena false positive (ukuran sama dengan 720p)?
- ProviderFirstScraperRepository.kt — apakah HD bisa hilang saat merge?

### M2: Pilih 720p Video, hasil unduhan Audio
Gejala: user pilih "720p · Video", file yang terunduh `tiktok-xxx-audio.mp3`.

Yang direview:
- PlatformScreen.kt — callback onDownload menerima variabel apa? `selectedCandidate` atau `media` atau lainnya?
- DownloadCoordinator.prepareRequest() — bagaimana MediaCandidate dikonversi ke DownloadRequest? Apakah mediaType/url/qualityLabel dipertahankan?
- DownloadRequest — field mana yang dipakai DownloadEngine untuk unduh?
- DownloadEngine.buildUrlPlan() — apakah URL yang dipakai benar-benar url video, bukan url audio?
- Ada validasi Content-Type sebelum tulis file?

### M3: UI duplikat di tab Audio
Gejala: 2 entri `tiktok-u473173cf-audio.mp3` di UI, tapi di File Manager hanya 1 file.

Yang direview:
- DownloadTaskEntity — apakah dedupKey punya @Index(unique = true)?
- DownloadTaskDao.insertIfAbsent — apakah transaksi Room atomik?
- DownloadsScreen / FilesScreen — apakah ada distinctBy sebelum render?
- DownloadTaskRepositoryImpl — apakah ada path yang lolos dari dedup?

## Output Wajib
Tulis ke `refrensi/review/2026-12-15.md` dengan format:

# Review 2026-12-15

## M1: 1080p tidak muncul
- File dicek: ...
- Temuan: ...
- Root cause: ...
- Perlu data tambahan: ...

## M2: 720p → Audio
- File dicek: ...
- Temuan: ...
- Root cause: ...
- Perlu data tambahan: ...

## M3: Duplikat UI
- File dicek: ...
- Temuan: ...
- Root cause: ...
- Perlu data tambahan: ...

## Ringkasan Prioritas Fix
1. ...
2. ...
3. ...

Setelah menulis file, berhenti. Kirim isi file ke user.