# REA APK — rea-agents 7.0.0 di Android

APK Android yang menjalankan CLI **rea-agents 7.0.0** (https://github.com/morluto/rea)
langsung di HP, lewat runtime Node.js Termux arm64 yang di-embed di APK.
rea adalah tool reverse-engineering local-only: CLI + MCP server yang
mengorkestrasi analisis lewat provider (Ghidra, Hopper, IDA, jadx, apktool,
dan lain-lain) dan mengembalikan Evidence dengan provenance.

Paket: `com.hozinking.reaapk` · minSdk 24 · targetSdk 35 · v1.0.0 (versionCode 1)

## Cara kerja

1. Pilih file target lewat pemilih file (APK / DEX / ELF / ZIP / IPA / binary).
2. Pilih tugas analisis (doctor, capabilities, extract-artifact, analyze,
   decode-android-resources, config).
3. Aplikasi mengekstrak runtime (sekali saja, di HP) lalu menjalankan
   `node rea/scripts/rea.mjs <tugas>` sebagai proses anak, log di-stream
   ke layar, hasil tampil di viewer dan bisa disimpan ke penyimpanan
   internal aplikasi (`filesDir/results/`).
4. Pengaturan provider (env var rea) disimpan di SharedPreferences HP saja,
   tidak pernah masuk repo.

## Batas jujur — baca dulu

rea sendiri **tidak memanggil LLM**. rea adalah mesin analisis yang
dipakai oleh agen AI (Muse, Claude Code, dan sejenisnya) lewat CLI/MCP;
penalarannya ada di agen pemanggil, bukan di rea. Karena itu aplikasi
ini **tidak punya dan tidak butuh API key LLM**. Jangan cari kolom API key
di aplikasi — memang tidak ada.

Yang lebih penting: **analisis mendalam rea butuh provider, dan tidak
satu pun provider itu bisa jalan di Android.** Diverifikasi 2026-12-08
dengan rea-agents 7.0.0 tanpa provider:

| Provider | Status di Android | Alasan |
|---|---|---|
| Ghidra 12.x | tidak tersedia | Program desktop + butuh Java |
| Hopper | tidak tersedia | Program desktop macOS/Linux |
| IDA Pro + MCP | tidak tersedia | Program desktop + registrasi eksternal |
| Kuna | tidak tersedia | Binary desktop |
| jadx (jadx-headless-mcp) | tidak tersedia | Butuh Java: Termux openjdk-17 ~213 MB terpasang + jar 42,6 MB — tidak layak di-bundle |
| apktool 2.11.1 | tidak tersedia | Butuh Java (lihat jadx) |
| Frida | tidak tersedia | Butuh frida-server di perangkat target |
| Rizin / Cutter | tidak tersedia | Tool desktop, tidak di-bundle |
| REA bawaan | **jalan** | Logika murni di rea dist (JS) |

Yang **jalan di Android** (terverifikasi): `doctor`, `capabilities`,
`config`, dan `extract-artifact` (bongkar isi APK/ZIP + Evidence JSON —
teruji di APK 2,4 MB: keluar `AndroidManifest.xml`, `classes.dex`, `res`,
`resources.arsc`, `META-INF`).

Yang **gagal dengan jujur** (rea menolak sendiri, bukan crash aplikasi):
`analyze` (APK maupun ELF — `provider_unavailable` / `capability_unavailable`)
dan `decode-android-resources` (butuh apktool + Java).

Jadi aplikasi ini adalah **rea CLI portabel + extractor**, bukan
pengganti Ghidra/jadx di HP. Kalau butuh decompile class APK, tetap
pakai jadx di PC.

## Ukuran APK yang diharapkan

Besar. Sekitar **250–280 MB**:

- Runtime Node.js Termux arm64: ~94 MB (node 49 MB + libicudata 32,8 MB + lib lain).
- Bundle rea-agents 7.0.0 yang sudah di-prune: ~177 MB (dari 336 MB paket
  terpasang; yang dibuang: frida 113 MB, playwright-core 14 MB, prebuild
  win32/darwin/linux-x64/musl ~30 MB — lihat `vendor-rea.sh`).
- Aplikasi Kotlin sendiri: beberapa MB.

APK sebesar ini tidak bisa diinstal lewat Play Store (bukan target);
instalasi lewat sideload / GitHub release. Ekstraksi pertama di HP
memakan waktu beberapa menit dan butuh ruang kosong ~300 MB.

## Build (GitHub Actions, release-only)

Workflow `.github/workflows/build.yml` (ubuntu-latest, Temurin JDK 17):

1. `npm install rea-agents@7.0.0`, lalu `./vendor-rea.sh` (prune) ke
   `app/src/main/assets/rea`.
2. Download Node Termux 26.14.0 arm64 + lib (pinned) ke
   `app/src/main/assets/node`, verifikasi closure dengan `readelf`.
3. Decode keystore dari Secrets (`KEYSTORE_BASE64`) ke `app/release.keystore`.
4. `./gradlew assembleRelease` dengan `KEYSTORE_PATH/PASSWORD/ALIAS/KEY_PASSWORD`.
5. Rename jadi `ReaApk-v1.0.<run_number>.apk`, auto-release `v1.0.<run_number>`.

Secrets yang dibutuhkan (sama seperti proyek lain): `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Tidak ada keystore di repo
(`.gitignore` memblokir `*.keystore`/`*.jks`/`*.apk`).

## Verifikasi lokal

```sh
# unit test JVM (logika murni, tanpa perangkat)
./test/run-tests.sh        # 53/53 lolos (2026-12-08)

# build manual verifikasi (tanpa Gradle; daemon Gradle diblokir sandbox)
./build-manual/build.sh    # output app-verify.apk (debug-signed, BUKAN deliverable)
```

Build manual **tidak** menyertakan runtime Node + bundle rea (diunduh
saat CI); yang diverifikasi: kode Kotlin compile, dex lengkap,
badging benar, APK ter-sign v2+v3.

## Belum dites

- **rea CLI belum pernah jalan di HP Android.** Node Termux + bundle rea
  baru terverifikasi di Linux x86_64 (pruned copy: `--version`, `doctor`,
  `extract-artifact` jalan). First run di HP user (ekstraksi runtime,
  `doctor`, lalu `extract-artifact` di satu APK kecil) adalah langkah
  pertama yang wajib dites setelah instalasi.
- Alur USB/OTG tidak relevan di sini (rea tidak memakai USB).
- Performa extract APK besar di HP belum diukur; timeout per tugas 10 menit.

## Lisensi / provenance

- rea-agents: MIT (morluto/rea). Bundle yang di-vendor adalah paket npm
  resmi `rea-agents@7.0.0` tanpa modifikasi isi, hanya pruning file yang
  tidak bisa jalan di Android (lihat `vendor-rea.sh`).
- Node.js: dari paket Termux (MIT/BSD sesuai paket).
- Kode Kotlin aplikasi ini: orisinal, ditulis untuk proyek ini.
