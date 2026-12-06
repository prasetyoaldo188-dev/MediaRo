# MediaRo Device Visual Testing

Status: **prepared, not yet executed**. Do not claim visual verification until the screenshots have been captured and reviewed.

## Target device

- Redmi 13 (`24040RN64Y`, codename `moon`, market name `Redmi 13`)
- Android 16 (API 36)
- Display: 1080 x 2460 px, 90 Hz, 440 dpi
- Values above were read from the device with `getprop` and `cmd display`.

## Build under test

- Android CI run: `47551675395`
- Artifact: `mediaro-debug-apk`
- File: `app-debug.apk`
- Do not use an APK from a different run unless the run ID is recorded with the screenshots.

## Get the APK

1. Open the GitHub Actions run `47551675395`.
2. Download the `mediaro-debug-apk` artifact.
3. Extract the artifact ZIP and keep `app-debug.apk`.

Optional from a machine with GitHub CLI:

```bash
gh run download 47551675395 -n mediaro-debug-apk -D ~/Downloads/mediaro-debug
```

## Install with Android Package Installer

1. Transfer `app-debug.apk` to the Redmi 13, for example to `Downloads`.
2. Open **Files** or **File Manager** and tap `app-debug.apk`.
3. If Android asks, allow **Install unknown apps** for the file manager.
4. Tap **Install** or **Update**.
5. Open **MediaRo** after installation.

If the installer reports a signature mismatch, do not uninstall production data without a backup. Use a test profile or back up first.

Alternative with USB debugging from a host:

```bash
adb install -r app-debug.apk
```

## Screenshot set

Use the actual device and capture both themes. Suggested file names:

| File | Screen | Theme |
|---|---|---|
| `01-beranda-light.png` | Beranda | Light |
| `02-beranda-dark.png` | Beranda | Dark |
| `03-unduhan-light.png` | Unduhan | Light |
| `04-unduhan-dark.png` | Unduhan | Dark |
| `05-file-saya-light.png` | File Saya | Light |
| `06-file-saya-dark.png` | File Saya | Dark |
| `07-pengaturan-light.png` | Pengaturan | Light |
| `08-pengaturan-dark.png` | Pengaturan | Dark |
| `09-bottom-nav-light.png` | Bottom navigation | Light |
| `10-bottom-nav-dark.png` | Bottom navigation | Dark |

Capture the bottom navigation clearly in at least one screenshot per theme, even though it is also visible on the main screens.

## Dialogs and states

Capture these if they are reachable without forcing data, network, or storage conditions:

- Kebijakan privasi
- Izin aplikasi
- Bantuan
- Tentang MediaRo
- Konfirmasi hapus unduhan
- Konfirmasi hapus file
- Empty state Unduhan
- Empty state File Saya
- Loading ekstraksi
- Error ekstraksi
- Hasil ekstraksi media

For loading, error, and extraction results, use a normal public URL if possible. Do not fake success, corrupt data, or force a failure just to produce a screenshot.

## What to send back

- All screenshots with the names above.
- Device model and Android version.
- CI run ID and APK artifact name.
- Theme used for each screenshot.
- Notes for clipping, overflow, low contrast, unreadable text, broken focus, or touch targets below 48 dp.

After the screenshots are reviewed, update `docs/UI-REDESIGN-CHECKPOINT.md` with the actual results.
