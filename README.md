# SMMS — Smart Mosque Management System

Aplikasi Android TV local-first untuk digital signage dan pengelolaan masjid. Android TV menjadi
host tunggal: display Compose for TV, embedded Ktor server, database Room/SQLite, dan dashboard web
yang disajikan langsung dari APK. Fungsi inti tetap berjalan tanpa internet.

**Status saat ini:** Phase 0–6 selesai, ditambah SMMS 1.1.0 (audio penanda azan/iqamah,
waktu tambahan Imsak/Terbit/Dhuha, mode Jumat tanpa iqamah, running text khusus Jumat),
SMMS 1.2.x (mode hemat daya malam dengan slide sederhana + peredupan visual, sync
EQuran untuk Imsak/Terbit/Dhuha, audio utama Jumat + audio prioritas Jumat/tarhim,
logo masjid, dan mode SMMS sebagai Home app), SMMS 1.3.x (fitur Ramadhan, tema Sinematik,
countdown pra-azan/pra-iqamah dengan wording kustom, dan perbaikan tampilan), serta
**SMMS 1.4.0** (pratinjau audio TV/perangkat, alur fokus Jumat dengan durasi yang dapat
diatur, nama petugas otomatis, background full-screen + opacity, dan tombol tes preview).
**SMMS 1.4.1** menambahkan sinkronisasi jam TV NTP/HTTP dengan mode aman, running text
lebih besar dengan tulisan Arab/sumber bold, playlist audio acak untuk audio utama,
prioritas, audio utama Jumat, dan tarhim, serta kontrol daya sound system via ESP32.
**SMMS 1.5.0** menambahkan otomatisasi daya amplifier (nyala sebelum audio dan mati setelah
shalat tanpa memotong audio), serta RTC ESP32 sebagai sumber/fallback waktu TV.
**SMMS 1.5.1** menambahkan diagnostik mikrokontroler: reset reason, jumlah boot, dan jumlah
brownout ESP32 ditampilkan di halaman **Daya & Sound System** (butuh firmware ESP32 v1.2.0+).
**SMMS 1.6.0** menambahkan monitor suhu box via sensor DS18B20 di firmware ESP32 dan kartu
**Suhu & sensor DS18B20** di dashboard (butuh firmware ESP32 v1.3.0+).
**SMMS 1.7.0** menambahkan fitur **Pengajian**: banner digital full-screen untuk momen hari besar
Islam dan pengajian, dengan mode fokus yang mengalahkan rotasi slide, layar fokus shalat, audio
otomatis, dan mode hemat daya, serta override otomatisasi daya sound system.
**SMMS 1.7.1** membebaskan resolusi banner: yang diwajibkan hanya rasio **16:9** (resolusi apa pun
diterima dan dipaskan ke layar TV; gambar yang lebih besar dari layar dikecilkan otomatis).
Detail: [docs/TIME_SYNC.md](docs/TIME_SYNC.md),
[docs/ESP32_SOUND_SWITCH.md](docs/ESP32_SOUND_SWITCH.md),
[docs/PENGAJIAN.md](docs/PENGAJIAN.md), dan
[docs/PRAYER_EXTRAS.md](docs/PRAYER_EXTRAS.md).
Fondasi lain tetap: data core, server/auth, sync EQuran.id, TV display, dashboard web,
backup/restore, CSV, audio pra-shalat/prioritas, video/live termasuk YouTube Embed, 7 tema
(termasuk template layar penuh `SINEMATIK`),
dan background TV. Release APK sudah ditandatangani dan siap diuji di Google TV. Lihat
[docs/PRE_PRODUCTION.md](docs/PRE_PRODUCTION.md), [docs/AUTO_START.md](docs/AUTO_START.md), [docs/PRAYER_EXTRAS.md](docs/PRAYER_EXTRAS.md), [docs/LOW_POWER.md](docs/LOW_POWER.md),
[docs/RAMADHAN.md](docs/RAMADHAN.md),
[docs/TV_PERFORMANCE.md](docs/TV_PERFORMANCE.md), [docs/PHASE_6_REPORT.md](docs/PHASE_6_REPORT.md), dan
[docs/SMMS_DEVELOPMENT_PLAN.md](docs/SMMS_DEVELOPMENT_PLAN.md).

Fitur **kontrol manual dan otomatis daya sound system via ESP32** tersedia mulai rilis 1.5.0;
diagnostik reset/brownout ESP32 ditambahkan di rilis 1.5.1:
firmware di [`firmware/esp32-sound-switch`](firmware/esp32-sound-switch/README.md), halaman
**Daya & Sound System** di dashboard, dan panduan di
[docs/ESP32_SOUND_SWITCH.md](docs/ESP32_SOUND_SWITCH.md). Relay dapat dinyalakan sebelum audio
shalat dan dimatikan setelah shalat selesai tanpa memotong audio yang masih berjalan.

TV menampilkan jadwal harian, countdown, Hijriah, petugas, dua jadwal Jumat berikutnya, pengumuman,
running text 3 konten acak/hari (termasuk konten khusus Jumat dan Ramadhan), rotasi slide, petugas
Tarawih malam ini + malam berikutnya selama Ramadhan, waktu Imsak dengan hitung mundur dan audio
20/10/5/tepat waktu, countdown azan/iqamah dengan wording kustom, mode fokus priority azan/iqamah/khutbah/shalat
Jumat, audio sebelum
shalat, penanda azan per shalat + penanda iqamah, waktu tambahan opsional, video/live takeover,
mode hemat daya malam, dan overlay QR/status dari remote. Dashboard takmir berjalan dari TV yang sama untuk mengelola jadwal,
petugas, pengumuman, tampilan, konten, audio, media, Jumat, Ramadhan, dan sinkronisasi.

![Dashboard](docs/assets/phase4-overview.png)

## Persyaratan

| Komponen | Versi |
|---|---|
| JDK | 17 |
| Android SDK | Platform 37, build-tools 36 |
| Node.js | ≥ 22 (diuji 26.13) |
| pnpm | ≥ 12 (diuji 12.21) |
| Gradle | 9.6.0 (wrapper) |

## Build

```bash
# Debug APK (dashboard dibangun sebelum aset dikemas)
./gradlew :app:assembleDebug

# Unit test + lint + release (release perlu keystore.properties, lihat di bawah)
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

### Release signing

Release APK ditandatangani memakai `keystore.properties` di root (git-ignored):

```properties
storeFile=keystore/smms-release.jks
storePassword=...
keyAlias=smms
keyPassword=...
```

Tanpa file tersebut, `assembleRelease` tetap berjalan tetapi menghasilkan
`app-release-unsigned.apk` yang tidak bisa dipasang di perangkat. Jangan gunakan
`keystore/debug.keystore` untuk release. Amankan keystore dan password-nya; tanpa kunci yang
sama, update APK tidak bisa dipasang di atas instalasi lama.

Dashboard dibangun otomatis oleh Gradle sebelum aset APK dikemas. Untuk build Android tanpa
Node/pnpm (misalnya hanya memeriksa kode Kotlin):

```bash
./gradlew :app:assembleDebug -PskipDashboard
```

Dashboard dapat dikerjakan terpisah:

```bash
cd dashboard-web
pnpm install --frozen-lockfile
pnpm run build       # menghasilkan dashboard-web/dist
pnpm run typecheck
```

## Menjalankan di Android TV

Untuk uji perangkat, gunakan **release APK** yang sudah ditandatangani:

```bash
adb install -r dist/smms-1.7.1-google-tv.apk
# atau hasil build: app/build/outputs/apk/release/app-release.apk
```

1. Pasang APK release (atau debug untuk pengembangan:
   `adb install -r app/build/outputs/apk/debug/app-debug.apk`).
2. Buka aplikasi **SMMS** dari launcher TV.
3. Aplikasi menampilkan jam, tanggal, status jadwal, URL dashboard, dan **PIN setup** saat
   pertama kali dijalankan.
4. Buka URL dashboard dari HP/laptop di LAN yang sama, lalu isi PIN TV, username, dan password
   pada halaman setup. Setelah itu login dengan akun yang baru dibuat.
5. Opsional: allow **Display over other apps** untuk SMMS di Settings TV agar fallback
   auto-start setelah reboot lebih mungkin berhasil (lihat
   [docs/AUTO_START.md](docs/AUTO_START.md) §3).

Checklist lengkap Google TV, skenario uji, soak test, dan rollback ada di
[docs/PRE_PRODUCTION.md](docs/PRE_PRODUCTION.md).

Server default ada di port **8080**. Jika port sedang dipakai (misalnya versi debug dan release
berjalan bersamaan), server memakai port berikutnya (8081–8090) dan URL/QR otomatis mengikuti.
Selama pengujian dengan emulator, gunakan `adb forward tcp:18080 tcp:8080` lalu akses
`http://127.0.0.1:18080/`.

## Sinkronisasi EQuran.id (opsional)

Jadwal shalat dapat ditarik dari API EQuran.id (sumber Bimas Islam Kemenag) setelah admin
mengaktifkannya. Data manual/CSV tetap prioritas; hasil sync harus di-approve dan tidak pernah
menimpa jadwal manual secara diam-diam.

Gunakan halaman **Sinkronisasi** di dashboard: pilih provinsi/kabupaten, setujui sumber data,
lalu tarik jadwal dan tinjau kandidat sebelum disetujui. Endpoint API tetap tersedia untuk
otomasi; detail kontrak, timezone, cache, error, dan atribusi ada di
[docs/EQURAN_INTEGRATION.md](docs/EQURAN_INTEGRATION.md).

## Dashboard web

Setelah APK terpasang, buka `http://IP_TV:8080/` dari HP/laptop di LAN yang sama. Pada instalasi
pertama, PIN tampil di layar TV dan dipakai di halaman `/setup`. Setelah itu login dengan akun
takmir. Halaman tersedia: Ringkasan, Masjid, Jadwal Shalat, Iqamah, Petugas, Penugasan, Jumat,
Ramadhan, Pengumuman, Tampilan TV, Inspirasi, Audio, Media, Sinkronisasi, Daya & Sound System,
Sistem & Audit, Backup, dan Akun.

Latar belakang TV dapat diatur di halaman **Tampilan TV** (tema, warna solid, atau gambar)
dengan peredup agar teks tetap terbaca. Detail ada di
[docs/DISPLAY_BACKGROUND.md](docs/DISPLAY_BACKGROUND.md).

Backup/restore tersedia di halaman **Backup**: ZIP `.smmsbackup`, enkripsi passphrase opsional,
retensi 10 file, safety backup sebelum restore. Impor/ekspor CSV tersedia di halaman **Jadwal Shalat**.

## Kontrol daya sound system (ESP32)

Firmware [`firmware/esp32-sound-switch`](firmware/esp32-sound-switch/README.md) mengendalikan relay
daya amplifier/sound system dan menyediakan API HTTP untuk SMMS. Setelah firmware di-flash dan
berada di LAN yang sama dengan TV, buka halaman **Daya & Sound System**, isi alamat ESP32, aktifkan
kontrol, lalu gunakan tombol **Nyalakan** / **Matikan**. Sakelar fisik dan LCD di perangkat tetap
bekerja. Otomatisasi dapat diatur di halaman yang sama: relay nyala beberapa detik sebelum audio
pertama suatu shalat dan mati setelah jendela shalat selesai; perintah mati ditunda selama audio
masih diputar.

Belum ada *lease* fail-safe, status relay adalah status perintah bukan sensor beban, dan perangkat
memakai HTTP biasa di LAN. Wiring, keselamatan, uji bench, dan troubleshooting ada di
[docs/ESP32_SOUND_SWITCH.md](docs/ESP32_SOUND_SWITCH.md).

## Struktur repo

```text
app/                         Aplikasi Android TV (satu modul, package berlapis)
├── src/main/java/com/alhikmah/smms/
│   ├── platform/            AppContainer, AppClock, NetworkAddressProvider, BootReceiver
│   ├── data/db/             Room v7 (29 tabel), DAO, migrasi 1→7, schema
│   ├── data/repository/     Repository Room, audit, seeder
│   ├── domain/              Model, validasi, timeline, prioritas, rotasi
│   ├── server/              Ktor module, routes, DTO, auth/CSRF/session, static dashboard
│   ├── sync/                Provider EQuran, SyncEngine, cache, WorkManager
│   ├── security/            bcrypt, token generator
│   └── feature/display/     Compose for TV
├── src/main/assets/dashboard/  Hasil build Vite (generated, git-ignored)
├── schemas/                 Room schema export (committed)
dashboard-web/               React + TypeScript + Vite
firmware/esp32-sound-switch/ Firmware ESP32 switch daya sound system
docs/                        Spesifikasi, rencana, test plan, laporan
keystore/debug.keystore      Kunci debug bersama (bukan kunci release)
```

## Keputusan build penting

- **AGP 9.5.3 built-in Kotlin** memakai KGP 2.2.10. Compose compiler dan serialization plugin
  memakai versi 2.2.10.
- **KSP 2.2.10-2.0.2** masih menambahkan generated source lewat `kotlin.sourceSets`; karena itu
  `android.disallowKotlinSourceSets=false` diperlukan di `gradle.properties`.
- **Ktor 3.3.3** dipilih karena Ktor 3.4+ bergantung pada Kotlin 2.3.x, sementara built-in Kotlin
  di AGP 9.5.3 adalah 2.2.10. Naikkan keduanya bersamaan di masa depan.
- **Debug keystore** disimpan di repo agar build reproducible di environment yang tidak bisa menulis
  `~/.android`. Ini bukan kunci release.
- **`dashboard-web/pnpm-workspace.yaml`** mengizinkan postinstall `esbuild` (pnpm 12), sehingga
  `pnpm install --frozen-lockfile` dapat dijalankan tanpa flag tambahan.
- **Ktor client CIO + WorkManager** dipakai hanya untuk sync EQuran opsional; server tetap Ktor CIO.
- **EQuran.id** adalah pihak ketiga (sumber Bimas Islam Kemenag), bukan API resmi/SIHAT. Sync
  default NONAKTIF, memakai cache 30 hari, dan selalu melalui preview/approval admin.

## Pengujian

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
pnpm --dir dashboard-web run typecheck
pnpm --dir dashboard-web run build
```

Firmware ESP32 tidak dibangun oleh Gradle. Build sudah diverifikasi dengan `pio run`
(PlatformIO Core 6.2.0, `espressif32` 6.13.0); jalankan `pio run` di
`firmware/esp32-sound-switch/` pada mesin dengan PlatformIO, lalu uji bench dengan
`python3 firmware/esp32-sound-switch/tools/mock_device.py --port 8000`.

Test plan lengkap dan traceability ke ID QA ada di [docs/TEST_PLAN.md](docs/TEST_PLAN.md).
Saat ini: **298 unit test JVM** (termasuk auth/CSRF/CRUD/sync/display/tema/background/backup/CSV,
penanda audio, waktu tambahan, alur Jumat, Ramadhan, low power, logo masjid, kontrol daya ESP32) lulus;
**38 instrumented test** lulus di emulator TV API 36 (termasuk migrasi 6→7); lint **0 error**; build
debug/release berhasil. Dashboard: `pnpm --dir dashboard-web run typecheck` dan
`pnpm --dir dashboard-web run build`.

## Dokumentasi

- [Spesifikasi SMMS V1.1](docs/SMMS_V1_1.md)
- [Rencana pengembangan](docs/SMMS_DEVELOPMENT_PLAN.md)
- [Rencana pengujian](docs/TEST_PLAN.md)
- [Laporan Phase 0](docs/PHASE_0_REPORT.md)
- [Laporan Phase 1](docs/PHASE_1_REPORT.md)
- [Laporan Phase 2](docs/PHASE_2_REPORT.md)
- [Laporan Phase 2.5 — Sync EQuran](docs/PHASE_2_5_REPORT.md)
- [Laporan Phase 3 — TV Display](docs/PHASE_3_REPORT.md)
- [Laporan Phase 4 — Dashboard Web](docs/PHASE_4_REPORT.md)
- [Catatan API EQuran.id](docs/EQURAN_INTEGRATION.md)
- [Panduan background TV](docs/DISPLAY_BACKGROUND.md)
- [Tema & template tampilan TV](docs/DISPLAY_THEMES.md)
- [Mode fokus priority & wording per state](docs/COUNTDOWN_WORDING.md)
- [Pratinjau audio di TV atau perangkat](docs/AUDIO_PREVIEW.md)
- [Audio penanda, waktu tambahan, dan mode Jumat](docs/PRAYER_EXTRAS.md)
- [Fitur Ramadhan: petugas Tarawih, Imsak, running text](docs/RAMADHAN.md)
- [Fitur Pengajian: banner hari besar & mode fokus](docs/PENGAJIAN.md)
- [Mode hemat daya malam](docs/LOW_POWER.md)
- [Sinkronisasi waktu TV & mode aman](docs/TIME_SYNC.md)
- [Laporan Phase 5 — Reliability, Backup, CSV](docs/PHASE_5_REPORT.md)
- [Laporan Phase 6 — Running text, audio, video](docs/PHASE_6_REPORT.md)
- [Auto-start setelah reboot di Android TV](docs/AUTO_START.md)
- [Panduan pre-production Google TV](docs/PRE_PRODUCTION.md)
- [Switch daya sound system via ESP32](docs/ESP32_SOUND_SWITCH.md)
