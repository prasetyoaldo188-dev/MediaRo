# ADR 0003: Tidak mengintegrasikan SSSTik sebagai provider otomatis

- Status: Superseded by ADR 0004 (keputusan produk Phase 4)
- Tanggal: 2026-12-05
- Konteks: Permintaan integrasi provider SSSTik (`https://ssstik.io/id`) ke MediaRo
- Terkait: ADR 0002 (`0002-no-third-party-extractor.md`)

## Masalah

Permintaan produk meminta SSSTik diintegrasikan sebagai provider ekstraksi TikTok di MediaRo, dengan asumsi provider eksternal dapat dipanggil secara programatik, hasilnya dinormalisasi ke model kandidat, lalu divalidasi dan diteruskan ke Download Engine.

Sebelum implementasi, perlu dipastikan bahwa:

1. Ada kontrak integrasi publik yang resmi dan stabil.
2. Ketentuan penggunaan mengizinkan otomatisasi.
3. Integrasi tidak memerlukan bypass CAPTCHA, anti-bot, atau endpoint privat.
4. Privasi pengguna dapat dijaga dengan persetujuan eksplisit.

## Keputusan

MediaRo **tidak** mengintegrasikan SSSTik sebagai provider ekstraksi otomatis pada kondisi saat ini. Tidak ada kode provider SSSTik, tidak ada endpoint ekstraksi yang dipanggil, tidak ada token/cookie yang disimpan, dan tidak ada URL pengguna yang dikirim ke SSSTik oleh aplikasi.

Keputusan ini adalah **NO-GO**, bukan kegagalan implementasi. Tidak ada klaim bahwa provider SSSTik berfungsi.

## Tinjauan ADR 0002

ADR 0002 menolak layanan ekstraksi pihak ketiga karena tidak ada API resmi/stabil, risiko API key di APK, privasi, ketidakpastian ketentuan penggunaan, dan prinsip local-first. Permintaan SSSTik adalah perubahan keputusan produk yang harus diuji terhadap kriteria ADR 0002.

Hasil tinjauan:

| Kriteria ADR 0002 | Kondisi SSSTik | Status |
|---|---|---|
| API resmi, stabil, terdokumentasi | Tidak ditemukan | Tidak terpenuhi |
| Model keamanan tanpa secret di APK | Tidak ada API key, tetapi otomatisasi memerlukan token sesi dan header anti-bot | Tidak terpenuhi |
| Ketentuan penggunaan jelas | Halaman ToS resmi tidak ditemukan di domain utama; robots.txt membatasi endpoint ekstraksi | Tidak terpenuhi |
| Analisis privasi dan biaya | URL dan IP pengguna diproses pihak ketiga; tidak ada persetujuan di aplikasi saat ini | Tidak terpenuhi |

ADR 0002 tetap berlaku. ADR 0003 mencatat evaluasi spesifik SSSTik dan menegaskan bahwa pengecualian belum dapat diberikan.

## Bukti

Audit lengkap ada di `docs/SSSTIK-FEASIBILITY.md`. Ringkasan bukti:

1. **Tidak ada API resmi.** `https://ssstik.io/sitemap.xml` hanya memuat halaman manusia (beranda, story, MP3, APK, kontak, viewer). Tidak ada halaman API. `https://ssstik.io/api`, `https://ssstik.io/id/api`, `https://ssstik.io/terms`, `https://ssstik.io/terms-of-service`, dan `https://ssstik.io/id/terms` mengembalikan `404`.
2. **robots.txt membatasi endpoint ekstraksi.** `https://ssstik.io/robots.txt` berisi `Disallow: /*?url=`. Pola `?url=` adalah pola yang dipakai endpoint ekstraksi (`/abc?url=dl`) pada implementasi publik pihak ketiga.
3. **Alur ekstraksi tidak terdokumentasi dan memakai anti-bot.** Implementasi publik pihak ketiga menunjukkan POST ke `/abc?url=dl` dengan token sesi (`tt`) dari beranda, header HTMX, dan `hx-trigger: _gcaptcha_pt`. Ini bukan kontrak resmi dan memerlukan reproduksi mekanisme anti-bot.
4. **Privasi.** Kebijakan privasi `https://ssstik.io/privacy` menyatakan server mencatat IP, waktu, dan URL permintaan. Mengirim URL TikTok pengguna berarti membagikan URL tersebut dan IP pengguna ke pihak ketiga.
5. **Ketentuan penggunaan resmi tidak ditemukan di domain utama.** Ada ToS di domain lain (`ssstik.io.vn`) yang melarang "bots, scripts, or automated tools", tetapi domain tersebut tidak dapat diperlakukan sebagai kontrak resmi `ssstik.io`. Ketidakjelasan ini menambah risiko.

## Alasan NO-GO

1. Tidak ada kontrak programatik resmi yang dapat diandalkan.
2. Integrasi otomatis mengharuskan penggunaan endpoint privat, token sesi, dan alur anti-bot yang tidak terdokumentasi. Ini dilarang oleh batasan pekerjaan dan berisiko melanggar kontrol akses situs.
3. `robots.txt` secara eksplisit tidak mengizinkan pola URL yang dipakai endpoint ekstraksi.
4. Tidak ada dasar hukum/ketentuan yang jelas untuk otomatisasi.
5. Privasi pengguna tidak dapat dijamin tanpa desain persetujuan dan tanpa kejelasan pemrosesan di pihak ketiga.
6. Ketergantungan pada situs yang dapat berubah sewaktu-waktu tidak sesuai dengan prinsip local-first MediaRo.

## Alternatif yang dipertimbangkan

### 1. Native TikTok extractor (dipakai)

Ekstraksi langsung dari halaman publik TikTok tetap menjadi jalur utama. Perbaikan parser JSON tertanam yang sudah ada dipertahankan. Pekerjaan lanjutan yang disarankan: format media TikTok (AUD-02) dan varian `webapp.reflow.video.detail` (AUD-03) pada `TikTokMediaExtractor`.

- Kelebihan: local-first, tanpa pihak ketiga, kontrol keamanan penuh, tidak melanggar robots.txt SSSTik.
- Kekurangan: bergantung pada HTML publik TikTok yang dapat berubah.

### 2. Handoff manual ke browser (opsional, bukan provider)

Jika pengguna tetap ingin memakai SSSTik, aplikasi dapat menyediakan tautan yang membuka `https://ssstik.io/id` di browser eksternal. Pengguna menempelkan URL dan memilih hasil sendiri di sana.

- Kelebihan: tidak ada otomatisasi, tidak ada token/cookie, tidak ada scraping, tidak ada klaim hasil oleh MediaRo.
- Kekurangan: bukan integrasi ke pipeline kandidat; hasil tidak masuk ke Download Engine MediaRo secara otomatis.
- Status: tidak diimplementasikan pada perubahan ini; hanya alternatif yang sah jika diminta sebagai fitur terpisah.

### 3. API resmi di masa depan

Jika SSSTik (atau layanan lain) menerbitkan API resmi dengan dokumentasi, autentikasi yang aman, rate limit, dan ketentuan yang mengizinkan otomatisasi, integrasi dapat dievaluasi ulang.

### 4. Dukungan URL media langsung

MediaRo dapat mempertimbangkan penerimaan URL media langsung yang ditempel pengguna, dengan validasi keamanan yang sama. Ini bukan integrasi SSSTik dan berada di luar cakupan perubahan ini.

## Konsekuensi

- Tidak ada secret, token, cookie, atau credential SSSTik di source code maupun APK.
- Tidak ada pengiriman URL pengguna ke SSSTik tanpa tindakan eksplisit pengguna di luar aplikasi.
- Tidak ada UI persetujuan provider yang ditambahkan karena tidak ada request eksternal yang dilakukan.
- Tidak ada kandidat palsu atau status sukses palsu.
- ADR 0002 tetap berlaku.
- Pekerjaan parser TikTok yang sudah ada dipertahankan dan dipush, sehingga tidak hilang.

## Kriteria untuk meninjau ulang

Keputusan dapat ditinjau ulang jika salah satu kondisi berikut terpenuhi:

1. SSSTik menerbitkan API resmi yang terdokumentasi, stabil, dan mengizinkan otomatisasi.
2. Ada izin tertulis dari SSSTik untuk integrasi pihak ketiga.
3. Ada desain persetujuan pengguna yang jelas, minimalisasi data, dan kebijakan retensi.
4. Ada bukti bahwa `robots.txt` dan ketentuan penggunaan mengizinkan pola akses yang dibutuhkan.
5. Ada jaminan keamanan yang tidak memerlukan bypass CAPTCHA, anti-bot, atau kontrol akses.

## Yang tidak dilakukan pada perubahan ini

- Tidak ada request POST ke endpoint ekstraksi SSSTik.
- Tidak ada pengambilan atau penyimpanan cookie/token SSSTik.
- Tidak ada perubahan pada `SafeDns`, `RedirectValidator`, `MediaUrlValidator`, `MediaCandidateFactory`, atau Download Engine.
- Tidak ada klaim bahwa unit test, lint, build, atau live test SSSTik berhasil.
