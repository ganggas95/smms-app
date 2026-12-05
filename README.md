# SMMS — Smart Mosque Management System

Aplikasi Android TV local-first untuk digital signage dan pengelolaan masjid. Android TV menjadi
host tunggal: display Compose for TV, embedded Ktor server, database Room/SQLite, dan dashboard web
yang disajikan langsung dari APK. Fungsi inti tetap berjalan tanpa internet.

**Status saat ini:** Phase 0–6 selesai, termasuk Phase 6.1 audio prioritas (foundation,
data core, server/auth, sync EQuran.id, TV display, dashboard web, backup/restore, CSV,
running text, audio pra-shalat, audio prioritas, dan video/live termasuk YouTube Embed). Lihat [docs/PHASE_6_REPORT.md](docs/PHASE_6_REPORT.md)
dan [docs/SMMS_DEVELOPMENT_PLAN.md](docs/SMMS_DEVELOPMENT_PLAN.md).

TV menampilkan jadwal harian, countdown, Hijriah, petugas, dua jadwal Jumat berikutnya, pengumuman,
running text, rotasi slide, priority azan/iqamah, audio sebelum shalat, video/live takeover, dan
overlay QR/status dari remote. Dashboard takmir berjalan dari TV yang sama untuk mengelola jadwal,
petugas, pengumuman, tampilan, konten, audio, media, dan sinkronisasi.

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

# Unit test + lint + release
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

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

1. Pasang APK: `adb install -r app/build/outputs/apk/debug/app-debug.apk`
2. Buka aplikasi **SMMS** dari launcher TV.
3. Aplikasi menampilkan jam, tanggal, status jadwal, URL dashboard, dan **PIN setup** saat
   pertama kali dijalankan.
4. Buka URL dashboard dari HP/laptop di LAN yang sama, lalu isi PIN TV, username, dan password
   pada halaman setup. Setelah itu login dengan akun yang baru dibuat.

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
Pengumuman, Tampilan TV, Sinkronisasi, Sistem & Audit, Backup, dan Akun.

Latar belakang TV dapat diatur di halaman **Tampilan TV** (tema, warna solid, atau gambar)
dengan peredup agar teks tetap terbaca. Detail ada di
[docs/DISPLAY_BACKGROUND.md](docs/DISPLAY_BACKGROUND.md).

Backup/restore tersedia di halaman **Backup**: ZIP `.smmsbackup`, enkripsi passphrase opsional,
retensi 10 file, safety backup sebelum restore. Impor/ekspor CSV tersedia di halaman **Jadwal Shalat**.

## Struktur repo

```text
app/                         Aplikasi Android TV (satu modul, package berlapis)
├── src/main/java/com/alhikmah/smms/
│   ├── platform/            AppContainer, AppClock, NetworkAddressProvider, BootReceiver
│   ├── data/db/             Room v3 (17 tabel), DAO, migrasi 1→2→3, schema
│   ├── data/repository/     Repository Room, audit, seeder
│   ├── domain/              Model, validasi, timeline, prioritas, rotasi
│   ├── server/              Ktor module, routes, DTO, auth/CSRF/session, static dashboard
│   ├── sync/                Provider EQuran, SyncEngine, cache, WorkManager
│   ├── security/            bcrypt, token generator
│   └── feature/display/     Compose for TV
├── src/main/assets/dashboard/  Hasil build Vite (generated, git-ignored)
├── schemas/                 Room schema export (committed)
dashboard-web/               React + TypeScript + Vite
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

Test plan lengkap dan traceability ke ID QA ada di [docs/TEST_PLAN.md](docs/TEST_PLAN.md).
Saat ini: 136 unit test JVM (termasuk auth/CSRF/CRUD/sync/display/background/backup/CSV) dan 25 instrumented
test (migrasi + repository + sync + background + backup) lulus. Dashboard: `pnpm --dir dashboard-web run typecheck` dan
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
- [Laporan Phase 5 — Reliability, Backup, CSV](docs/PHASE_5_REPORT.md)
