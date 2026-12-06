# ADR 0004: Integrasi SSSTik untuk tautan unduhan TikTok

- Status: Accepted (keputusan produk Phase 4)
- Tanggal: 2026-12-06
- Menggantikan: ADR 0003 (`0003-ssstik-provider-no-go.md`)
- Terkait: `docs/SSSTIK-FEASIBILITY.md`

## Konteks

URL media dari CDN TikTok (`v16-webapp-prime.tiktok.com`) menolak permintaan langsung
dengan `Access Denied`. `BrowserHeaderInterceptor` saja tidak cukup. Pemilik produk
meminta MediaRo memakai alur ssstik.io untuk memperoleh tautan unduhan yang valid.

ADR 0003 sebelumnya menetapkan NO-GO karena ssstik.io tidak punya API resmi, `robots.txt`
membatasi `/*?url=`, alur memakai token sesi, dan URL pengguna dikirim ke pihak ketiga.
Keputusan produk pada Phase 4 secara eksplisit menerima risiko tersebut.

## Keputusan

1. `SsstikProvider` di lapisan data memanggil `GET https://ssstik.io/` untuk token `s_tt`,
   lalu `POST /abc?url=dl` dengan `id`, `locale`, dan `tt`.
2. Hasil HTML diparse dengan Jsoup. URL video diambil dari anchor `without_watermark`,
   audio dari anchor `music`. Tombol HD sengaja tidak dipakai karena jalurnya
   digerbangi iklan berhadiah dan permintaan langsung dijawab `sssblockedclient`.
3. Sesi disimpan in-memory lewat `CookieJar`; tidak ada cookie atau token yang ditulis ke disk.
4. `DownloadCoordinator` memprioritaskan URL ssstik untuk kandidat TikTok. URL asli
   (CDN TikTok) disimpan sebagai fallback dan dicoba ulang oleh `DownloadEngine` bila
   server membatasi akses.
5. Pengaturan menampilkan disclaimer layanan pihak ketiga. Dengan mengunduh video TikTok,
   pengguna menyetujui pengiriman tautan ke ssstik.io.

## Konsekuensi

- Ketergantungan pada situs pihak ketiga yang dapat berubah tanpa pemberitahuan.
- URL dan alamat IP pengguna diproses ssstik.io sesuai kebijakan mereka.
- Jika ssstik gagal, MediaRo kembali memakai URL asli dan hasilnya mungkin
  `ACCESS_RESTRICTED`, sama seperti sebelum Phase 4.
- URL ssstik bertanda tangan dan dapat kedaluwarsa. `pageUrl` TikTok belum
  dipersistensi, jadi retry setelah proses atau aplikasi berhenti memakai URL
  tersimpan dan belum otomatis resolve ulang.
- Tidak ada bypass autentikasi, DRM, CAPTCHA, atau konten privat. Hanya media publik.

## Verifikasi

Build, unit test, lint, dan build debug APK terverifikasi pada GitHub Actions run
`47598857438` (Android CI). Live HTTP 2026-12-06 memakai tautan TikTok publik:
landing `200`, POST `ssssuccess_videoandmp3`, dan URL video hasil provider
merespons `206` dengan payload MP4 (`ftyp isom`, sekitar 2,08 MB). Device test
belum dijalankan. Tidak ada klaim berhasil sebelum dijalankan.
