# MediaRo UI Redesign

Dokumen ini adalah kontrak desain untuk Tahap 0. Isinya menjadi acuan Tahap 1 sampai Tahap 5. Belum ada kode UI yang diubah pada tahap ini.

## 1. Arah visual

MediaRo adalah alat, bukan etalase. Antarmuka baru harus terasa seperti lembar kerja yang dirawat: tenang, presisi, dan langsung. Ruang kosong menjadi pemisah utama, bukan garis, bayangan, atau kartu bertumpuk.

Metafora: kertas kerja dan tinta. Latar hangat seperti kertas, teks seperti tinta, satu aksen hijau pinus untuk tindakan. Tidak ada gradien dekoratif, glow, glassmorphism, atau ilustrasi tanpa fungsi.

Prinsip yang mengikat seluruh layar:

- Satu aksen: Pine `#0E5A4C` pada mode terang dan `#7CD7BF` pada mode gelap. Warna semantik hanya untuk status (berhasil, peringatan, gagal, informasi), tidak untuk dekorasi.
- Satu skala tipografi, satu skala jarak kelipatan 4 dp, satu skala radius.
- Satu aksi utama per layar. Di Beranda: Periksa tautan. Di Unduhan: lanjutkan atau coba lagi item yang butuh perhatian. Di File Saya: buka file. Di Pengaturan: tidak ada aksi utama, hanya pilihan.
- Permukaan memakai warna tonal. Border hanya untuk kontrol input saat fokus dan pemisah fungsional yang sangat jarang.
- Bahasa Indonesia natural, singkat, spesifik. Semua teks berada di `strings.xml`.
- Mode terang dan gelap dirancang bersamaan, bukan hasil inversi.
- Gerak hanya untuk mengantar perubahan state atau memberi umpan balik sentuh. Tidak ada animasi berulang yang dekoratif.

## 2. Audit UI saat ini

### 2.1 Komponen yang ada

- Tema: `Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Theme.kt`.
- Komponen bersama: `MediaRoComponents.kt` (bottom bar, layar, section header, card, icon tile, thumbnail, status tag, info row, action row, filter row/chip, empty state, primary button, summary tile, chip), `MediaRoMotion.kt` (press scale, shimmer, loading glyph, success badge), `MediaRoConnectivityStatus.kt`, `MediaRoUrlResultCard.kt`, `MediaRoScraperResultCard.kt`, `MediaRoMediaCandidatesSection.kt`, `MediaRoVideoPreviewDialog.kt`, `AppUpdateDialog.kt`, `UrlDisplayLabels.kt`.
- Layar: `HomeScreen.kt` (1.576 baris), `DownloadsScreen.kt` (679), `FilesScreen.kt` (859), `SettingsScreen.kt` (439), `MediaRoPlayerScreen.kt` (498), `MediaRoApp.kt` (466).
- Navigasi: `MediaRoDestination.kt` memakai empat enum tanpa Navigation Compose.

### 2.2 Masalah visual utama

1. Identitas pecah. Ada empat pilihan palet (Ocean, Midnight, Sunset, Dynamic) dikali dua mode, ditambah 5 warna extended dan 3 warna hero. Total ada 242 literal `Color(0x…)` di paket `ui`. Aksen tidak lagi tunggal.
2. Hierarki layar tidak konsisten. Beranda, Unduhan, dan File Saya memakai `displaySmall` 32 sp; Pengaturan memakai `headlineLarge` 30 sp. Beranda punya dua judul besar (header dan hero) yang bersaing.
3. Terlalu banyak wadah. Beranda memakai header, kartu platform, baris server, kartu offline, kartu hero, kartu hasil, dan catatan privasi. Hampir semua memakai border 1 dp `outlineVariant` dengan alpha 0,6, ditambah divider di beberapa tempat.
4. Kontrol yang tidak berfungsi. Kartu platform bisa dipilih tetapi pilihan itu tidak memengaruhi pemeriksaan tautan. Baris server hanya punya satu opsi dan menampilkan tanda centang seolah ada pilihan. Keduanya terlihat seperti fitur, bukan dekorasi.
5. Warna platform melanggar satu aksen. TikTok memakai teal, Instagram magenta `#C13584`, YouTube merah `#CC0000`. Warna ini muncul di kartu platform, bukan di konten media.
6. Skala tidak konsisten. Jarak mentah 2, 3, 6, 9, 10, dan 14 dp muncul di layar. Radius mentah 6, 8, 12, 20, 22, dan 28 dp muncul berdampingan. Nilai `MediaRoSpacing` hanya sebagian dipakai.
7. Lebar konten tidak dipusatkan. `MediaRoScreen` memusatkan konten, tetapi Unduhan dan File Saya memakai `widthIn` di dalam kolom selebar layar tanpa `wrapContentWidth`/center, sehingga pada tablet konten menempel ke kiri.
8. Navigasi tidak cocok dengan judul layar. Label bawah "Riwayat" dan "Galeri", sedangkan judul layar "Unduhan" dan "File Saya".
9. Unduhan kekurangan bahasa status. Baris hanya menampilkan ikon atau persen. Teks status, penyebab gagal, dan aksi pemulihan tidak terlihat tanpa membuka menu. Progress bar tetap tampil pada item selesai dan gagal. Tombol menu 40 dp, di bawah target 48 dp.
10. File Saya memakai gradien dekoratif di header, bayangan 12 dp, dan grid dengan celah 2 dp tanpa label file. Detail tipe ditulis langsung di Kotlin ("Video", "Audio", "Gambar"), tidak lewat `strings.xml`.
11. Pengaturan terlalu panjang. Tiga baris mode tema dan empat baris palet memakai pola baris yang sama, sehingga pilihan utama tenggelam. Dialog informasi berupa satu paragraf panjang tanpa hierarki.
12. Gerak berlebihan. Fade konten aplikasi 420 ms, spring memantul pada tombol, scale 0,9 pada tombol periksa, shimmer 1,3 detik, dan pulse tak berujung pada `MediaRoSuccessBadge`.
13. State tidak lengkap secara visual. Beranda sudah punya loading, error, offline, dan sukses. Unduhan dan File Saya hanya punya kosong dan isi; kegagalan aksi muncul sebagai Toast, bukan state yang dirancang. Tidak ada state memuat awal yang eksplisit.
14. Target sentuh dan tipografi kecil. Beberapa `IconButton` dipaksa 40 atau 44 dp. `labelSmall` 11 sp dipakai untuk informasi status.
15. Sisa kode mati dan duplikasi. `MediaRoCard`, `MediaRoSummaryTile`, `MediaRoChip`, `MediaRoInfoRow`, `MediaRoActionRow`, `MediaRoSuccessBadge`, `MediaRoMediaThumbnail`, `mediaRoPress`, dan `rememberPressScale` tidak dipakai. Pemetaan tone status diduplikasi di dua berkas.
16. Identitas sistem belum selaras. `ic_launcher_background` masih ungu `#6A4CF5`; window background terang `#F7F8FA` dan gelap `#000000`, sedangkan tema Compose memakai `#F6F8F9` dan `#101415`.

## 3. Token desain baru

### 3.1 Warna

Nama peran mengikuti Material 3. Semua nilai di bawah adalah kontrak; tidak ada warna lain di layar.

Mode terang:

| Peran | Nilai | Catatan |
| --- | --- | --- |
| primary | `#0E5A4C` | satu-satunya aksen, kontras 8,12:1 di atas putih |
| onPrimary | `#FFFFFF` | |
| primaryContainer | `#CDE8DF` | pilihan aktif, bukan dekorasi |
| onPrimaryContainer | `#06352C` | |
| secondary | `#4E625B` | netral hijau, untuk aksen sekunder yang jarang |
| onSecondary | `#FFFFFF` | |
| secondaryContainer | `#DAE6E0` | |
| onSecondaryContainer | `#0B1F19` | |
| background | `#F6F4EF` | kertas hangat |
| onBackground | `#171A17` | kontras 15,97:1 |
| surface | `#FCFBF7` | |
| onSurface | `#171A17` | |
| surfaceContainerLowest | `#FFFFFF` | |
| surfaceContainerLow | `#FAF8F3` | kartu dan baris |
| surfaceContainer | `#F2EFE9` | |
| surfaceContainerHigh | `#EAE6DE` | input terisi, thumbnail fallback |
| surfaceContainerHighest | `#E2DDD3` | |
| onSurfaceVariant | `#4A5550` | kontras 7,06:1 di background |
| outline | `#6C7670` | batas kontrol, 4,28:1 |
| outlineVariant | `#D8D3C8` | hanya pemisah tipis fungsional |
| error | `#B3261E` | |
| onError | `#FFFFFF` | |
| errorContainer | `#F9DEDC` | |
| onErrorContainer | `#410E0B` | |
| success | `#1E6B47` | semantik |
| successContainer | `#D6EFDF` | |
| onSuccessContainer | `#06351D` | |
| warning | `#7A5A00` | semantik |
| warningContainer | `#FBEBC4` | |
| onWarningContainer | `#2A1E00` | |
| info | `#2C5C86` | semantik |
| infoContainer | `#DCE8F5` | |
| onInfoContainer | `#0A2138` | |

Mode gelap:

| Peran | Nilai |
| --- | --- |
| primary | `#7CD7BF` |
| onPrimary | `#00382D` |
| primaryContainer | `#164C40` |
| onPrimaryContainer | `#C6EFE4` |
| secondary | `#B3C7BF` |
| onSecondary | `#1D332B` |
| secondaryContainer | `#2F443C` |
| onSecondaryContainer | `#CFE3DA` |
| background | `#0D110E` |
| onBackground | `#E4E7E1` |
| surface | `#111612` |
| onSurface | `#E4E7E1` |
| surfaceContainerLowest | `#080B09` |
| surfaceContainerLow | `#151B17` |
| surfaceContainer | `#1A211C` |
| surfaceContainerHigh | `#222A24` |
| surfaceContainerHighest | `#2C352E` |
| onSurfaceVariant | `#B6C1BA` |
| outline | `#8B958E` |
| outlineVariant | `#3C463F` |
| error | `#FFB4AB` |
| onError | `#690005` |
| errorContainer | `#6B1B17` |
| onErrorContainer | `#FFDAD6` |
| success | `#7FD9A9` |
| successContainer | `#123A26` |
| onSuccessContainer | `#C9F4D9` |
| warning | `#E9C46A` |
| warningContainer | `#3E2F06` |
| onWarningContainer | `#FFE8B8` |
| info | `#9FC5F0` |
| infoContainer | `#16324C` |
| onInfoContainer | `#D9E7FA` |

Aturan pemakaian:

- Aksen hanya untuk tombol utama, pilihan aktif, progres aktif, dan fokus input.
- Status memakai pasangan container/on-container, tidak pernah warna teks mentah di atas background.
- Thumbnail tanpa gambar memakai `surfaceContainerHigh` + ikon `onSurfaceVariant`. Tidak ada gradien pengganti.
- Scrim hitam hanya di atas gambar media atau pemutar, karena fungsinya menjaga keterbacaan.
- Window background XML disamakan: terang `#F6F4EF`, gelap `#0D110E`. Launcher background menjadi `#0E5A4C`.

### 3.2 Tipografi

Font sistem (`FontFamily.SansSerif`). Tidak menambah font atau dependency.

| Peran | Ukuran/baris | Berat | Jarak huruf | Pakai |
| --- | --- | --- | --- | --- |
| displaySmall | 30/36 | Bold | -0,6 | judul hero Beranda saja |
| headlineLarge | 26/32 | SemiBold | -0,3 | judul layar |
| headlineMedium | 22/28 | SemiBold | -0,2 | judul sheet/dialog |
| headlineSmall | 20/26 | SemiBold | 0 | judul bagian besar |
| titleLarge | 18/24 | SemiBold | 0 | judul kartu media |
| titleMedium | 16/22 | SemiBold | 0 | judul baris |
| titleSmall | 14/20 | Medium | 0 | label kontrol |
| bodyLarge | 16/24 | Normal | 0 | paragraf |
| bodyMedium | 14/21 | Normal | 0 | teks utama baris |
| bodySmall | 12/17 | Normal | 0,1 | metadata |
| labelLarge | 14/20 | Medium | 0,1 | tombol |
| labelMedium | 12/16 | Medium | 0,2 | chip, status |
| labelSmall | 12/16 | Medium | 0,2 | catatan kaki, tidak lebih kecil dari 12 sp |

Bold hanya untuk angka/nilai dan judul hero. Judul layar memakai SemiBold agar tidak berteriak. Tidak ada huruf kapital penuh untuk kalimat.

### 3.3 Jarak

Skala tunggal kelipatan 4 dp:

| Token | Nilai |
| --- | --- |
| xxs | 4 dp |
| xs | 8 dp |
| sm | 12 dp |
| md | 16 dp |
| lg | 24 dp |
| xl | 32 dp |
| xxl | 48 dp |

- `screenHorizontal = 16 dp`, `screenVertical = 24 dp`.
- `contentMaxWidth = 640 dp`, dipusatkan.
- Jarak antar bagian 32 dp; jarak antar item daftar 12 dp; jarak di dalam kartu 16 dp.
- Tidak ada nilai 2, 3, 6, 9, 10, 14, 20, atau 40 dp di layar.

### 3.4 Radius

| Token | Nilai | Pakai |
| --- | --- | --- |
| extraSmall | 4 dp | tag status kecil |
| small | 8 dp | thumbnail, chip kecil |
| medium | 12 dp | input, tombol, kartu |
| large | 16 dp | hero media, sheet, dialog |
| extraLarge | 24 dp | sudut atas bottom sheet |

Chip filter memakai bentuk kapsul karena fungsinya pilihan tunggal.

### 3.5 Elevasi dan garis

- Elevasi 0 untuk semua kartu. Pemisahan memakai jarak dan warna tonal.
- Tanpa border pada kartu, daftar, atau header.
- Garis 1 dp `outlineVariant` hanya untuk pemisah di dalam sheet/dialog yang padat dan untuk indikator fokus input.
- Tidak ada bayangan pada header pencarian atau kartu.

### 3.6 Gerak

| Token | Durasi | Pakai |
| --- | --- | --- |
| cepat | 120 ms | fade status, ripple, perubahan ikon |
| sedang | 180 ms | buka/tutup sheet, crossfade tab |
| lambat | 240 ms | masuknya kartu hasil |

- Tanpa spring memantul, tanpa scale tekan, tanpa pulse tak berujung.
- Skeleton memakai pulse opacity 1.200 ms, hanya saat memuat.
- Transisi tab memakai crossfade 160 ms. Tidak ada slide horizontal.
- Haptic hanya pada aksi yang mengubah pekerjaan (mulai unduh, selesai unduh), bukan setiap ketukan.

## 4. Komponen bersama

Dibangun ulang di `ui/components/`:

- `MediaRoScreen`: latar `background`, konten maksimal 640 dp, aman inset, padding 16/24, scroll.
- `MediaRoHeader`: judul layar (`headlineLarge`), subjudul opsional (`bodyMedium`), aksi kanan opsional 48 dp.
- `MediaRoBrandMark`: bidang 32 dp radius 8, aksen, tanda MediaRo putih. Tidak memakai bayangan.
- `MediaRoBottomBar`: `NavigationBar` Material 3 tanpa divider, indikator `primaryContainer`, label selalu tampil.
- `MediaRoSurface`: permukaan tonal `surfaceContainerLow`, radius 12, tanpa border, padding 16.
- `MediaRoPrimaryButton`: tinggi 52 dp, radius 12, aksen penuh, ripple bawaan Material.
- `MediaRoSecondaryButton`: tonal, tinggi 48 dp.
- `MediaRoTextField`: gaya filled, radius 12, ikon kiri, aksi tempel/bersihkan 48 dp, fokus 1 dp aksen.
- `MediaRoFilterRow` dan `MediaRoFilterChip`: chip kapsul, tinggi 40 dp dengan area sentuh 48 dp, selected memakai aksen.
- `MediaRoStatusTag`: teks 12 sp + titik status; selalu ada teks, warna bukan satu-satunya penanda.
- `MediaRoNotice`: satu baris/kolom tonal untuk offline, peringatan, atau error inline dengan aksi teks.
- `MediaRoEmptyState`: ikon 56 dp dalam lingkaran tonal, judul `titleLarge`, deskripsi `bodyMedium`, satu tombol utama, maksimal satu aksi teks sekunder.
- `MediaRoErrorState`: varian `MediaRoEmptyState` dengan tone error dan tombol coba lagi.
- `MediaRoLoadingBlock`: skeleton dengan pulse; `MediaRoLoadingLine` untuk baris teks.
- `MediaRoListItem`: baris 64-72 dp, thumbnail 56 dp radius 8, judul + metadata, aksi kanan 48 dp.
- `MediaRoThumbnail`: gambar atau ikon fallback tonal, tanpa border.
- `MediaRoSheet`: pembungkus `ModalBottomSheet` dengan judul `headlineMedium`, handle standar, padding 24.
- `MediaRoDialog`: `AlertDialog` dengan judul `headlineSmall`, isi `bodyMedium` yang bisa digulir, satu tombol tutup.
- `MediaRoConnectivityIndicator`: titik 8 dp + label `labelMedium`, bukan pil besar; hanya tampil saat perlu (offline/lokal).
- `MediaRoSection`: judul bagian + isi, jarak 12 dp, tanpa kartu pembungkus.

Komponen layar:

- Beranda: `LinkComposer`, `MediaHero`, `QualitySheet`, `BatchPanel`, `HomeStatus`.
- Unduhan: `DownloadFilterBar`, `DownloadRow`, `DownloadActions`.
- File Saya: `FileToolbar`, `FileTile`, `FilePreviewSheet`.
- Pengaturan: `SettingsGroup`, `ThemeModeSelector`, `SettingsRow`, `SettingsSwitchRow`.

Komponen yang dihapus pada Tahap 5: `MediaRoCard` (diganti `MediaRoSurface`), `MediaRoSummaryTile`, `MediaRoChip`, `MediaRoInfoRow`, `MediaRoActionRow`, `MediaRoSuccessBadge`, `MediaRoMediaThumbnail`, `mediaRoPress`, `rememberPressScale`, dan pemetaan tone duplikat.

Ikon tetap memakai vector drawable yang sudah ada. Ikon yang tidak lagi punya fungsi (misalnya `ic_server` jika baris server dihapus) dihapus pada Tahap 5.

## 5. Sketsa tata letak

Notasi: `[ ]` kontrol, `( )` aksi teks, `▣` gambar, `…` isi dinamis. Lebar ponsel 360-430 dp.

### 5.1 Beranda

Normal, belum ada tautan:

```text
┌─────────────────────────────────────┐
│ [MK] MediaRo              ● Online  │  header 56 dp
│                                     │
│ Simpan media.                       │  displaySmall
│ Tempel tautan publik, MediaRo       │  bodyMedium
│ menyiapkan unduhannya.              │
│                                     │
│ ┌─────────────────────────────────┐ │
│ │ 🔗 https://…                    │ │  input filled 56 dp
│ │                    [Tempel] [×] │ │
│ └─────────────────────────────────┘ │
│ [        Periksa tautan        ]    │  tombol utama 52 dp
│ (Beberapa tautan sekaligus)         │  aksi teks sekunder
│                                     │
│ TikTok, Instagram, YouTube, X,      │  bodySmall
│ dan Reddit.                         │
│                                     │
│                                     │
│ Tautan diperiksa di perangkat.      │  catatan kaki
│ MediaRo 0.3.1                       │
└─────────────────────────────────────┘
```

Memuat:

```text
│ ┌─────────────────────────────────┐ │
│ │ ▣ skeleton 16:9                 │ │
│ │                                 │ │
│ │ ▬▬▬▬▬▬▬▬▬  judul                │ │
│ │ ▬▬▬▬▬  metadata                 │ │
│ └─────────────────────────────────┘ │
│ Membaca halaman publik…             │
│ (Batalkan)                          │
```

Sukses:

```text
│ ┌─────────────────────────────────┐ │
│ │ ▣ gambar media 16:9             │ │
│ │ [TikTok]                        │ │
│ │          ( ▶ )                  │ │
│ │ Judul media dua baris           │ │
│ └─────────────────────────────────┘ │
│ TikTok · Video · 1080p · 12,4 MB    │
│ [          Unduh          ]         │  satu aksi utama
│ (Pilih kualitas)                    │
│                                     │
│ Tautan diperiksa di perangkat.      │
```

Gagal atau offline:

```text
│ ┌─────────────────────────────────┐ │
│ │ ! Halaman tidak bisa dibaca    │ │  permukaan warning/error tonal
│ │   Server menolak permintaan.    │ │
│ │   (Coba lagi)                   │ │
│ └─────────────────────────────────┘ │
```

Keputusan penting:

- Kartu platform dan baris server dihapus. Platform dikenali otomatis dari tautan. Di bawah komposer hanya ada satu baris daftar platform yang didukung, tanpa ikon dan tanpa pilihan.
- Mode massal dipindah menjadi aksi teks "Beberapa tautan sekaligus", tidak lagi di menu overflow.
- Hero tetap satu-satunya kartu besar. Tidak ada kartu hasil terpisah untuk metadata; metadata ringkas menjadi satu baris di bawah hero.
- Kualitas dipilih lewat sheet dengan daftar baris, bukan kartu.

### 5.2 Unduhan

Isi:

```text
┌─────────────────────────────────────┐
│ Unduhan                             │  headlineLarge
│ 2 aktif · 14 selesai                │  bodyMedium
│                                     │
│ [Semua] [Aktif] [Selesai] [Gagal]   │  chip 4 pilihan utama
│ (Filter lain)                       │  menu: Antrean, Dijeda, Dibatalkan
│                                     │
│ ▣  Video liburan.mp4                │  baris 72 dp
│    Mengunduh · 42% · 5,2 dari 12 MB │
│    ▬▬▬▬▬▬▬░░░░░░░░░░░              │  hanya saat aktif
│                            [‖] [⋮]  │  48 dp
│                                     │
│ ▣  Klip singkat.mp4                 │
│    Selesai · 8,1 MB                 │
│                            [▶] [⋮]  │
│                                     │
│ ▣  Audio wawancara.mp3              │
│    Gagal · Jaringan tidak tersedia  │
│    (Coba lagi)                      │
│                            [⋮]      │
└─────────────────────────────────────┘
```

Butuh tindakan:

```text
│ ▣  Video privat.mp4                 │
│    Perlu tindakan · tautan kedaluwarsa
│    (Salin tautan) (Buka browser)    │
│                            [⋮]      │
```

Kosong:

```text
│                                     │
│              (ikon)                 │
│         Belum ada unduhan           │
│  Unduhan yang kamu mulai akan       │
│  muncul di sini beserta progresnya. │
│        [ Buka Beranda ]             │
```

Memuat awal:

```text
│ ▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬                   │  skeleton baris 1
│ ▬▬▬▬▬▬▬▬▬▬                        │
```

Gagal memuat daftar:

```text
│ ! Daftar unduhan tidak bisa dibaca  │
│   Data lokal tidak dapat diakses.   │
│   (Muat ulang)                      │
```

Keputusan penting:

- Tujuh filter dipecah menjadi empat chip utama dan satu menu untuk filter jarang.
- Progress bar hanya untuk status aktif. Status selalu berupa teks. Error dan aksi pemulihan terlihat tanpa membuka menu.
- Baris tidak memakai kartu dan tidak memakai divider. Pemisah adalah jarak 12 dp.
- Hapus tetap memakai dialog konfirmasi, baik dari geser maupun menu.
- Loading/error daftar memerlukan pembungkus state di `DownloadsViewModel`. Ini state UI, bukan perubahan Room. Perlu persetujuan karena menambah perilaku tampilan.

### 5.3 File Saya

Isi:

```text
┌─────────────────────────────────────┐
│ File Saya                           │  headlineLarge
│ 18 file · 240 MB                    │  bodyMedium
│                                     │
│ ┌───────────────────────┐  [⇅ 48]   │  input pencarian + urutkan
│ │ 🔍 Cari nama file     │           │
│ └───────────────────────┘           │
│ [Semua] [Video] [Audio] [Gambar]    │
│                                     │
│ ┌───────────┐  ┌───────────┐        │  grid 2 kolom, celah 12
│ │ ▣ 0:42    │  │ ▣ 1:08    │        │  thumbnail 1:1, radius 8
│ └───────────┘  └───────────┘        │
│ Video liburan  Klip singkat         │  bodySmall 1 baris
│ 12,4 MB        8,1 MB               │  bodySmall
│                                     │
│ ┌───────────┐  ┌───────────┐        │
│ │ ♪         │  │ ▣ 0:15    │        │
│ └───────────┘  └───────────┘        │
│ Audio…          Foto…               │
└─────────────────────────────────────┘
```

Pratinjau:

```text
│ ╭─────────────────────────────────╮ │
│ │         (handle)                │ │  sheet radius 24
│ │ Nama file                       │ │  headlineSmall
│ │ Video · 0:42 · 12,4 MB          │ │
│ │ ┌─────────────────────────────┐ │ │
│ │ │ ▣ pratinjau 16:9             │ │ │
│ │ └─────────────────────────────┘ │ │
│ │ [           Buka            ]   │ │  aksi utama
│ │ [Bagikan]        [Ekspor]       │ │  dua aksi tonal
│ │ (Hapus file)                    │ │  aksi destruktif
│ ╰─────────────────────────────────╯ │
```

Kosong, izin, atau pencarian tanpa hasil memakai `MediaRoEmptyState` yang sama:

```text
│              (ikon)                 │
│         Belum ada video             │
│  Video yang kamu simpan akan        │
│  muncul di sini.                    │
│        [ Buka Beranda ]             │
```

Keputusan penting:

- Gradien header dan bayangan pencarian dihapus.
- Grid memakai celah 12 dp, radius 8 dp, dan label nama + ukuran di bawah thumbnail.
- Tiga aksi pratinjau tidak lagi berupa empat tombol teks sejajar. Satu tombol utama, dua aksi tonal, satu aksi destruktif.
- Sinkronisasi memakai progress tipis di bawah toolbar, tidak menggeser konten.
- Teks tipe file dipindah ke `strings.xml`.

### 5.4 Pengaturan

```text
┌─────────────────────────────────────┐
│ Pengaturan                          │  headlineLarge
│ Atur tampilan dan unduhan.          │  bodyMedium
│                                     │
│ TAMPILAN                            │  labelMedium
│ ┌─────────────────────────────────┐ │
│ │ [Sistem] [Terang] [Gelap]       │ │  segmented, satu kontrol
│ └─────────────────────────────────┘ │
│ Warna mengikuti pilihan di atas.    │  bodySmall
│                                     │
│ UNDUHAN                             │
│ Kualitas pintar              [ ●]   │  switch
│ Pilih kualitas terbaik otomatis.    │
│ Unduhan latar belakang          ›   │
│ Tetap mengunduh saat layar mati.    │
│                                     │
│ BANTUAN                             │
│ Kebijakan privasi               ›   │
│ Izin aplikasi                   ›   │
│ Layanan pihak ketiga            ›   │
│ Bantuan                         ›   │
│ Tentang MediaRo                 ›   │
│                                     │
│ MediaRo 0.3.1                       │
└─────────────────────────────────────┘
```

Dialog:

```text
│ Kebijakan privasi                   │
│                                     │
│ Data tetap di perangkat.            │  bodyMedium, paragraf pendek
│                                     │
│ • Tidak ada akun.                   │
│ • Tidak ada backend MediaRo.        │
│ • URL aktif dienkripsi.             │
│                                     │
│                          [ Tutup ]  │
```

Keputusan penting:

- Tiga baris mode tema diganti satu segmented control. Empat baris palet dihapus dari UI. Ini menghapus fitur pilihan palet yang ada; perlu persetujuan.
- Tidak ada warna ungu/biru generik. Dynamic Color tidak dipakai karena merusak satu aksen.
- Dialog memakai daftar pendek dan paragraf maksimal 3 baris, bukan tembok teks.
- Baris pengaturan memakai `MediaRoListItem` dengan target sentuh 48-56 dp dan tanpa divider; pemisah adalah jarak kelompok.

### 5.5 Pemutar dan pratinjau

Struktur Media3 dipertahankan. Yang berubah hanya tampilan:

- Latar hitam penuh, kontrol bawah dengan scrim fungsional.
- Tombol 48 dp, ikon konsisten 24 dp, teks `labelMedium` putih.
- Slider memakai aksen terang di atas hitam.
- Pratinjau 5 detik tetap; badge "5 detik" menjadi teks biasa tanpa warna aksen tambahan.
- Tidak ada gestur baru.

## 6. Aksesibilitas

- Semua pasangan teks utama memenuhi WCAG AA. Pasangan yang diverifikasi: primary/putih 8,12:1; onBackground/background 15,97:1; onSurfaceVariant/background 7,06:1; onPrimaryContainer/primaryContainer 10,43:1; error/putih 6,54:1; dark primary/background 11,17:1; dark onBackground/background 15,24:1; dark onSurfaceVariant/background 10,26:1.
- Outline kontrol 4,28:1 di background, di atas batas 3:1 untuk komponen UI.
- Target sentuh minimal 48 dp untuk semua ikon, chip, baris, dan tombol.
- Teks minimal 12 sp. Tidak ada 11 sp.
- Status selalu disertai teks; warna bukan satu-satunya penanda.
- Setiap gambar bermakna punya `contentDescription`; dekorasi memakai `null`.
- Heading memakai `semantics { heading() }`.
- Pilihan tema memakai role RadioButton dalam satu grup. Switch memakai role Switch bawaan.
- Navigasi bawah tetap dapat dijangkau dengan TalkBack; label dan ikon dipisah dengan benar (ikon dekoratif).
- Layout mendukung font scale 200%: tidak ada tinggi baris tetap, tidak ada teks terpotong, tombol boleh membungkus.
- Mode gelap diuji dengan kontras yang sama, bukan sekadar inversi.

## 7. Ruang lingkup dan batas

Tidak disentuh:

- `data/`, `domain/`, `di/`, Room, DataStore, engine unduhan, ekstraksi, keamanan.
- `applicationId`, `namespace`, versi, manifest permission, `network_security_config`.
- Perilaku fitur: pemeriksaan tautan, ekstraksi, unduhan, berbagi, ekspor, pemutar.

Perubahan yang diusulkan hanya di `ui/` dan `res/` serta dokumentasi.

## 8. Keputusan yang perlu persetujuan

Tahap 0 berhenti di sini. Sebelum Tahap 1, mohon konfirmasi:

1. Menghapus pilihan palet Ocean/Midnight/Sunset/Dynamic dari Pengaturan dan menyederhanakan tema menjadi Sistem/Terang/Gelap dengan satu aksen Pine. Data preferensi lama tetap dibaca agar aplikasi tidak crash, tetapi tidak lagi ditampilkan.
2. Menghapus kartu platform dan baris server dari Beranda karena tidak memengaruhi pemeriksaan tautan. Platform tetap dikenali otomatis.
3. Mengganti label navigasi "Riwayat" menjadi "Unduhan" dan "Galeri" menjadi "File Saya" agar cocok dengan judul layar.
4. Menyelaraskan `ic_launcher_background` dan window background dengan palet baru.
5. Menambahkan state memuat dan gagal daftar di Unduhan dan File Saya sebagai state UI (tanpa mengubah Room/DataStore). Jika tidak diinginkan, layar akan tetap memakai state kosong/isi yang ada.

Setelah disetujui, Tahap 1 menerapkan token dan komponen bersama, lalu build diverifikasi.

## 9. Rencana tahap

| Tahap | Isi | Verifikasi |
| --- | --- | --- |
| 0 | Audit dan dokumen ini | `testDebugUnitTest lintDebug assembleDebug` |
| 1 | `theme/`, komponen bersama, ikon yang perlu disesuaikan | idem |
| 2 | Beranda dan semua state-nya | idem |
| 3 | Unduhan dan semua state-nya | idem |
| 4 | File Saya dan Pengaturan | idem |
| 5 | Navigasi, transisi, pembersihan kode/string, README/docs | idem |

Satu commit per tahap, pesan singkat berbahasa Indonesia.
