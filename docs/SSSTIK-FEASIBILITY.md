# Studi Kelayakan Integrasi SSSTik ke MediaRo

Tanggal: 2026-12-05
Status: **NO-GO untuk integrasi otomatis**
Keputusan arsitektur: `docs/adr/0003-ssstik-provider-no-go.md`
Mode: audit read-only; tidak ada request ekstraksi, tidak ada perubahan pada pipeline MediaRo

---

## 1. Ringkasan Eksekutif

Permintaan integrasi SSSTik tidak dapat dipenuhi sebagai provider ekstraksi otomatis yang sah dan stabil pada kondisi saat ini. Penyebab utamanya bukan teknis semata, tetapi kombinasi:

1. Tidak ada API resmi atau kontrak integrasi publik yang terdokumentasi.
2. `robots.txt` SSSTik secara eksplisit membatasi pola URL yang dipakai endpoint ekstraksi.
3. Alur ekstraksi yang beredar di implementasi pihak ketiga memerlukan token sesi dan header anti-bot yang tidak terdokumentasi.
4. Domain utama tidak menyediakan halaman ketentuan penggunaan yang dapat dijadikan dasar otomatisasi.
5. Mengirim URL TikTok pengguna ke SSSTik membawa implikasi privasi yang belum memiliki mekanisme persetujuan di MediaRo.

Karena itu tidak ada kode provider SSSTik yang ditambahkan. Tidak ada klaim bahwa SSSTik berfungsi di MediaRo.

---

## 2. Ruang Lingkup dan Metode

Yang diperiksa:

- Halaman publik `https://ssstik.io/id` dan `https://ssstik.io/`.
- `https://ssstik.io/robots.txt`.
- `https://ssstik.io/sitemap.xml`.
- `https://ssstik.io/privacy`.
- Ketersediaan halaman API/ToS pada domain utama.
- Implementasi publik pihak ketiga yang mengaku memakai SSSTik, sebagai bukti pola alur (bukan kontrak resmi).
- ADR 0002 dan arsitektur ekstraksi MediaRo.

Yang **tidak** dilakukan:

- Tidak ada POST ke endpoint ekstraksi SSSTik.
- Tidak ada upaya melewati Cloudflare, CAPTCHA, atau anti-bot.
- Tidak ada pengambilan token sesi atau cookie.
- Tidak ada pengujian live terhadap URL TikTok melalui SSSTik.
- Tidak ada perubahan pada `SafeDns`, `RedirectValidator`, `MediaUrlValidator`, `MediaCandidateFactory`, atau Download Engine.

---

## 3. Temuan

### 3.1 Layanan yang ditawarkan

Halaman publik SSSTik menawarkan unduhan video TikTok tanpa watermark dalam MP4, konversi audio MP3, dan unduhan story. Layanan diposisikan untuk penggunaan manual melalui browser: pengguna menempel tautan, menekan tombol, lalu memilih hasil.

Tidak ada dokumentasi API, SDK, atau kontrak programatik yang ditautkan dari halaman utama, sitemap, atau halaman kontak.

### 3.2 Tidak ada API resmi

| Pemeriksaan | Hasil |
|---|---|
| `GET https://ssstik.io/api` | `404` |
| `GET https://ssstik.io/id/api` | `404` |
| Halaman API di `sitemap.xml` | Tidak ada |
| Dokumentasi API di halaman utama | Tidak ada |
| SDK/resmi pihak ketiga | Tidak ditemukan |

`sitemap.xml` hanya memuat halaman manusia: beranda, download story, APK, MP3, kontak, TikTok viewer, dan variasi bahasa. Tidak ada halaman API atau developer.

### 3.3 robots.txt membatasi endpoint ekstraksi

Isi `https://ssstik.io/robots.txt`:

```text
User-agent: *
Disallow: /*?url=

Sitemap: https://ssstik.io/sitemap.xml
```

Pola `?url=` adalah pola yang dipakai endpoint ekstraksi pada implementasi publik pihak ketiga (mis. `/abc?url=dl`). Artinya jalur yang dibutuhkan untuk otomatisasi secara eksplisit berada dalam area yang tidak diizinkan untuk crawler/otomasi oleh `robots.txt`.

### 3.4 Alur ekstraksi tidak terdokumentasi dan memakai anti-bot

Implementasi publik pihak ketiga (mis. proyek open source di GitHub dan paket npm) menunjukkan pola berikut:

- Mengambil halaman beranda untuk memperoleh token sesi (mis. nilai `tt`/`s_tt`).
- Mengirim POST ke endpoint ekstraksi dengan parameter `id` (URL TikTok), `locale`, dan token sesi.
- Menyertakan header HTMX (`hx-request`, `hx-target`, `hx-current-url`, `hx-trigger: _gcaptcha_pt`) dan `Origin`/`Referer`.
- Membaca HTML hasil, lalu mengekstrak tautan media.

Pola ini **bukan** kontrak resmi. Endpoint, nama parameter, nama token, dan header dapat berubah sewaktu-waktu. Untuk memakainya secara otomatis, implementasi harus mereproduksi token dan alur anti-bot, yang dilarang oleh batasan pekerjaan ini dan berisiko melanggar kontrol akses situs.

Catatan: pola di atas hanya dibaca dari kode publik pihak ketiga. Tidak ada request ekstraksi yang dijalankan dari lingkungan ini.

### 3.5 Ketentuan penggunaan

| Pemeriksaan | Hasil |
|---|---|
| `GET https://ssstik.io/terms` | `404` |
| `GET https://ssstik.io/terms-of-service` | `404` |
| `GET https://ssstik.io/id/terms` | `404` |
| ToS di `sitemap.xml` | Tidak ada |
| Privacy policy | Ada di `https://ssstik.io/privacy` |

Domain lain (`ssstik.io.vn`) memuat Terms of Service yang melarang "bots, scripts, or automated tools", tetapi domain tersebut bukan domain utama yang diminta dan tidak dapat diperlakukan sebagai kontrak resmi `ssstik.io`. Ketidakjelasan ini memperkuat alasan NO-GO.

### 3.6 Privasi

Kebijakan privasi SSSTik menyatakan bahwa server mencatat informasi dari header HTTP, termasuk IP, waktu permintaan, dan URL permintaan. Jika MediaRo mengirim URL TikTok pengguna ke SSSTik, maka:

- URL tersebut dibagikan ke pihak ketiga.
- IP pengguna tercatat di pihak ketiga.
- Pemrosesan lebih lanjut mengikuti kebijakan pihak ketiga, bukan kebijakan MediaRo.

MediaRo saat ini tidak memiliki UI persetujuan untuk pengiriman URL ke layanan eksternal. Menambahkan UI saja tidak menyelesaikan masalah kontrak dan anti-bot di atas.

### 3.7 Kestabilan dan ketergantungan

- Tidak ada SLA atau jaminan ketersediaan.
- Struktur HTML, token, dan header dapat berubah tanpa pemberitahuan.
- Tidak ada versi API atau kebijakan deprecation.
- Layanan dapat membatasi akses atau menolak permintaan kapan saja.

---

## 4. Matriks Keputusan

| Kriteria | Syarat | Kondisi SSSTik | Hasil |
|---|---|---|---|
| Kontrak publik | API/dokumentasi resmi | Tidak ada | Gagal |
| Izin otomatisasi | robots.txt/ToS mengizinkan | `Disallow: /*?url=` | Gagal |
| Tanpa bypass | Tidak perlu anti-bot/CAPTCHA | Memerlukan token/`_gcaptcha_pt` | Gagal |
| Privasi | Persetujuan + minimalisasi | URL/IP diproses pihak ketiga; belum ada consent | Gagal |
| Stabilitas | Ada versi/SLA | Tidak ada | Gagal |
| Keamanan | Tanpa secret di APK | Tidak ada API key, tetapi token sesi/anti-bot | Gagal |

**Keputusan: NO-GO.**

---

## 5. Alternatif yang Realistis

### 5.1 Native TikTok extractor (jalur utama, sudah ada)

MediaRo sudah memiliki `TikTokMediaExtractor` yang membaca payload rehydration TikTok. Perbaikan parser JSON tertanam yang sudah ada dipertahankan pada branch ini. Pekerjaan lanjutan yang disarankan:

1. AUD-02: teruskan `video.format`/`mime_type` agar format video TikTok tidak menjadi `UNKNOWN`.
2. AUD-03: dukung varian `webapp.reflow.video.detail`.
3. AUD-04/AUD-05: metadata dari `itemStruct` dan status yang lebih jujur.
4. Regression test dengan fixture besar dan varian halaman.

Ini adalah jalur yang sesuai dengan prinsip local-first dan tidak bergantung pada pihak ketiga.

### 5.2 Handoff manual ke browser (opsional)

Jika pengguna tetap ingin memakai SSSTik, aplikasi dapat menyediakan tombol yang membuka `https://ssstik.io/id` di browser eksternal. Pengguna menempelkan URL dan memilih hasil sendiri.

- Tidak ada otomatisasi.
- Tidak ada token/cookie yang disimpan.
- Tidak ada scraping.
- Hasil tidak otomatis masuk ke pipeline MediaRo.
- Jika diimplementasikan, harus ada teks yang jelas bahwa MediaRo tidak memproses atau menjamin hasil pihak ketiga.

Alternatif ini tidak diimplementasikan pada perubahan ini.

### 5.3 API resmi di masa depan

Jika SSSTik menerbitkan API resmi dengan dokumentasi, autentikasi aman, rate limit, dan ketentuan yang mengizinkan otomatisasi, integrasi dapat dievaluasi ulang melalui ADR baru.

### 5.4 Dukungan URL media langsung

MediaRo dapat mempertimbangkan fitur terpisah untuk menerima URL media langsung yang ditempel pengguna, dengan validasi keamanan yang sama. Ini bukan integrasi SSSTik.

---

## 6. Dampak pada Arsitektur MediaRo

Karena NO-GO, tidak ada perubahan pada:

- `PlatformMediaExtractor` dan registry.
- `MediaExtractionEngine`.
- `MediaCandidateFactory`.
- `MediaUrlValidator`.
- `SafeDns`, `RedirectValidator`, `ScraperHttpClient`.
- Download Engine dan model unduhan.
- UI dan alur persetujuan.

Tidak ada `UrlPlatform.SSSTIK` yang ditambahkan. URL TikTok tetap dikenali sebagai `UrlPlatform.TIKTOK`.

Pekerjaan parser JSON tertanam yang sudah ada dipreservasi dan dipush pada branch `fix/tiktok-embedded-json-parser`, lalu dijadikan basis branch ini. Perubahan tersebut tidak menghapus pekerjaan pengguna dan tidak menyentuh Download Engine.

---

## 7. Status Verifikasi

| Item | Status | Catatan |
|---|---|---|
| Audit repository | PASS | Working tree awal berisi perubahan parser yang belum di-commit; dipertahankan |
| Audit situs SSSTik | PASS | Read-only GET; tidak ada request ekstraksi |
| Unit test Gradle | BLOCKED | Android SDK tidak tersedia di lingkungan ini (`ANDROID_HOME`/`ANDROID_SDK_ROOT` kosong, tidak ada `local.properties`) |
| Lint | BLOCKED | Alasan yang sama |
| Build APK | BLOCKED | Alasan yang sama |
| Live test SSSTik | TIDAK DILAKUKAN | NO-GO; tidak ada otomatisasi yang dijalankan |
| Physical device test | TIDAK DILAKUKAN | Tidak ada perangkat/emulator yang dipakai |

Tidak ada klaim bahwa unit test, lint, build, atau live test SSSTik berhasil.

---

## 8. Lampiran: Perintah dan Hasil Pemeriksaan

```bash
# robots.txt
curl -sS https://ssstik.io/robots.txt
# User-agent: *
# Disallow: /*?url=
# Sitemap: https://ssstik.io/sitemap.xml

# Ketersediaan halaman API/ToS (tanpa mengikuti redirect)
for u in \
  https://ssstik.io/api \
  https://ssstik.io/id/api \
  https://ssstik.io/terms \
  https://ssstik.io/terms-of-service \
  https://ssstik.io/id/terms \
  https://ssstik.io/id/privacy; do
  code=$(curl -sS -o /dev/null -w '%{http_code}' -A 'Mozilla/5.0' --max-time 25 "$u")
  echo "$code $u"
done
# 404 https://ssstik.io/api
# 404 https://ssstik.io/id/api
# 404 https://ssstik.io/terms
# 404 https://ssstik.io/terms-of-service
# 404 https://ssstik.io/id/terms
# 200 https://ssstik.io/id/privacy

# Sitemap: tidak ada halaman API/ToS
curl -sS https://ssstik.io/sitemap.xml \
  | grep -oE '<loc>[^<]+</loc>' \
  | sed 's/<[^>]*>//g' \
  | grep -iE 'term|api|legal|tos|condition'
# (tidak ada hasil)
```

Catatan: angka status dapat berubah sewaktu-waktu. Temuan di atas adalah kondisi pada tanggal audit.

---

## 9. Kesimpulan

Integrasi otomatis SSSTik tidak memenuhi syarat kontrak, izin, keamanan, dan privasi yang ditetapkan MediaRo. Keputusan yang benar adalah NO-GO, bukan implementasi provider palsu. MediaRo tetap memakai native TikTok extractor dan pekerjaan parser yang sudah ada dipertahankan. Jika SSSTik menyediakan API resmi yang mengizinkan otomatisasi, evaluasi dapat dibuka kembali melalui ADR baru.
