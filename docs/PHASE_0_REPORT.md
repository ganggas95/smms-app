# Laporan Phase 0 — Foundation SMMS

**Tanggal:** 2026-12-05  
**Status:** Selesai (gate Phase 0 lulus)  
**Acuan:** [SMMS_DEVELOPMENT_PLAN.md](SMMS_DEVELOPMENT_PLAN.md) §13, [TEST_PLAN.md](TEST_PLAN.md)  
**Device uji:** Emulator Android TV `Television_4K` (3840×2160, API 36, arm64)

## 1. Ruang lingkup yang diselesaikan

- Repo sample Leanback dihapus dan diganti skeleton SMMS.
- Git diinisialisasi, baseline sample dicommit, dokumentasi rencana/test ditambahkan.
- Toolchain dipin: AGP 9.5.3, Gradle 9.6.0, JDK 17, built-in Kotlin 2.2.10, KSP 2.2.10-2.0.2,
  Compose compiler 2.2.10, Compose BOM 2026.02.01, Compose for TV 1.1.0, Room 2.8.5,
  Ktor 3.3.3, WorkManager 2.12.0 (katalog), ZXing 3.5.4, bcrypt 0.10.2.
- `minSdk` diturunkan dari 36 ke 28; `compileSdk`/`targetSdk` tetap 37.
- Skeleton package: `platform/`, `data/db/`, `domain/`, `server/`, `feature/display/`.
- Room v1 minimal (mosque, prayer schedule, admin, app setting) + schema export.
- Ktor CIO embedded server: `/api/v1/health`, `/api/v1/system/network`,
  `/api/v1/system/qr.png`, static dashboard + SPA fallback, port fallback 8080–8090.
- Foreground service `specialUse`, boot receiver best-effort, notification channel.
- Network address provider IPv4 + QR generator.
- Compose for TV display shell: jam, tanggal Indonesia, status jadwal, URL dashboard.
- Dashboard React 19 + TypeScript + Vite: shell status server, QR, alamat, modul berikutnya.
- Gradle pipeline dashboard: `pnpmInstall` → `pnpmBuild` → `copyDashboardAssets` → APK.
- Unit test JVM (20 test) + Ktor test + lint + release R8.
- Dokumentasi: README, rencana pengembangan, test plan, laporan ini.

## 2. Hasil gate

| Gate | Perintah | Hasil |
|---|---|---|
| Build debug | `:app:assembleDebug` | **Lulus** — APK 38 MB (debug, termasuk simbol) |
| Unit test | `:app:testDebugUnitTest` | **Lulus** — 20 test, 0 failure |
| Lint | `:app:lintDebug` | **Lulus** — 22 warning, 0 error |
| Build release + R8 | `:app:assembleRelease` | **Lulus** — APK unsigned 2,9 MB |
| Dashboard build | `pnpm run build` | **Lulus** — 226 KB JS, 3,4 KB CSS |
| Room schema | `app/schemas/.../1.json` | **Ada**, exportSchema aktif |
| Release runtime | install signed release di TV | **Lulus** — proses hidup, R8 tidak merusak Ktor/Room |

Perintah final yang dijalankan:

```bash
GRADLE_USER_HOME=.gradle-user \
  ~/.gradle/wrapper/dists/gradle-9.6.0-bin/*/gradle-9.6.0/bin/gradle \
  :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Wrapper Gradle belum bisa menulis `~/.gradle` di sandbox; build memakai binary Gradle yang sudah
terekstrak dan `GRADLE_USER_HOME` di workspace. Di mesin normal `./gradlew` dapat dipakai langsung.

## 3. Verifikasi runtime di emulator TV

### Debug

- APK terpasang dan `MainActivity` terbuka fullscreen tanpa system bar.
- Server log: `SMMS server listening on port 8080`.
- Service: `isForeground=true`, `types=0x40000000` (specialUse), notifikasi channel aktif.
- `GET /api/v1/health` → `200`, JSON `status=ok`, `version=1.0.0-debug`.
- `GET /` → `200 text/html`, dashboard build.
- `GET /assets/index-*.js` → `200 application/javascript`, cache immutable.
- `GET /prayers` → `200 text/html` (SPA fallback).
- `GET /api/v1/system/qr.png` → `200 image/png` (2.997 byte).
- `GET /api/v1/nope` → `404`.
- Room: `databases/smms.db`, `smms.db-wal` (WAL aktif).
- Tidak ada crash di logcat.

### Release (R8)

- APK release di-sign sementara dengan debug keystore untuk pengujian, lalu dipasang.
- Debug app tetap memegang port 8080; release mendeteksi port sibuk dan memakai **8081**.
- Log: `SMMS server listening on port 8081`, proses tetap hidup (`pidof` ada), health/root 200.
- Ini sekaligus memverifikasi fallback port dan bahwa R8 tidak mematahkan Ktor, Room, ZXing,
  serialization, Compose.

### Bukti visual

Display TV (debug, port 8080):

![Display TV](assets/phase0-tv.png)

Dashboard (release, diakses lewat adb forward; pada LAN alamat akan memakai IP TV):

![Dashboard Phase 0](assets/phase0-dashboard.png)

## 4. Masalah yang ditemukan dan perbaikannya

| Masalah | Penyebab | Perbaikan |
|---|---|---|
| Build gagal: `Using kotlin.sourceSets DSL ... not allowed` | KSP 2.2.10 masih mendaftarkan generated source lewat `kotlin.sourceSets`, sedangkan AGP 9 built-in Kotlin melarangnya | `android.disallowKotlinSourceSets=false` di `gradle.properties` (escape hatch resmi AGP); dicatat sebagai utang teknis sampai KSP/AGP mendukung penuh |
| `validateSigningDebug` gagal membuat `~/.android/debug.keystore` | Sandbox tidak dapat menulis ke home | Debug keystore di `keystore/debug.keystore` (debug-only, di-commit) dan `signingConfigs.debug` diarahkan ke sana |
| Compile error tipe `started` | Ktor 3.3 `embeddedServer().start()` mengembalikan `EmbeddedServer`, bukan `ApplicationEngine` | Simpan `started.engine` |
| Configuration cache gagal | Closure `onlyIf` menangkap objek script Gradle | Diganti `enabled = !skipDashboard.get()` |
| R8 gagal: missing `java.lang.management.ManagementFactory` | `IntellijIdeaDebugDetector` milik Ktor memakai API JDK desktop | `-dontwarn java.lang.management.**` di `keepRules/rules.keep` |
| **Release crash** saat port 8080 dipakai | Ktor CIO melempar bind error dari coroutine internal; exception kedua tidak tertangkap dan mematikan proses, meski fallback 8081 sempat mulai | Probe port dengan `ServerSocket` sebelum memanggil Ktor; pilih port bebas lewat `ServerPorts`; tambah unit test |
| Build log noise | Kotlin daemon gagal pada JDK/environment sandbox, compiler jatuh ke mode tanpa daemon | Tidak memblokir build; dicatat untuk investigasi environment |

## 5. Penyimpangan dari rencana (disetujui secara teknis)

1. **Ktor 3.3.3**, bukan 3.6.2. Ktor 3.4+ bergantung pada `kotlin-stdlib` 2.3.x, sedangkan AGP 9.5.3
   memakai KGP 2.2.10. Menaikkan KGP/KSP/Ktor bersamaan ditunda sampai ada jalur upgrade yang teruji.
2. **pnpm sistem**, bukan `node-gradle`. Gradle memakai `pnpm` dari PATH (Node 26 / pnpm 12). Izin build script `esbuild` disimpan di
   `dashboard-web/pnpm-workspace.yaml`. Reproduksibilitas dijaga lewat `pnpm-lock.yaml` +
   `packageManager` + `engines`.
3. **Debug keystore di repo** (hanya debug) untuk reproducibility di environment sandbox/CI.
4. **`android.disallowKotlinSourceSets=false`** diperlukan oleh kombinasi AGP 9.5.3 + KSP saat ini.
5. **minSdk 28** sudah diterapkan (rencana awal: 28).

## 6. Keterbatasan yang diketahui

- **Boot receiver** menerima `BOOT_COMPLETED` tetapi `startForegroundService` ditolak sistem pada
  API 36 (`ForegroundServiceStartNotAllowedException`); exception sudah ditangkap dan tidak
  mematikan aplikasi. Auto-start tetap best-effort dan harus diuji pada perangkat final.
- Launcher icon masih mipmap template Android; banner TV sudah memakai aset SMMS.
- API baru health/network/QR; autentikasi, CRUD, backup, dan sync belum ada (Phase 1–5).
- Belum ada instrumentation test/Room migration test; unit test baru mencakup domain murni,
  pemilihan IP/port, dan routing Ktor.
- Deteksi perubahan IP belum diuji dengan toggle jaringan; provider sudah mendengarkan callback.
- Server tidak melakukan retry otomatis jika start gagal; service mengandalkan restart sistem.
- Lint 22 warning: 17 peringatan versi dependency (sengaja dipin), 4 isu resource/manifest minor,
  1 peringatan versi Gradle/AGP.
- Release APK workspace masih unsigned; pengujian release memakai salinan yang di-sign debug.
- Debug APK 38 MB (simbol/debug), release 2,9 MB.

## 7. Artefak

| Artefak | Lokasi |
|---|---|
| APK debug | `app/build/outputs/apk/debug/app-debug.apk` |
| APK release unsigned | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| Room schema | `app/schemas/com.alhikmah.smms.data.db.AppDatabase/1.json` |
| Laporan lint | `app/build/reports/lint-results-debug.html` |
| Hasil unit test | `app/build/test-results/testDebugUnitTest/` |
| Screenshot | `docs/assets/phase0-tv.png`, `docs/assets/phase0-dashboard.png` |

## 8. Langkah berikutnya (Phase 1)

1. Skema Room lengkap sesuai rencana §6: officers, assignments, iqamah overrides, Friday,
   announcements, display config, audit log, sessions, sync metadata/candidates.
2. Repository + transaction + audit writer; seed iqamah/display config; `DatabaseGate`.
3. `PrayerTimelineResolver`, `PrayerPriorityPolicy`, `RotationEngine` dengan unit test berbasis
   `AppClock` tetap; timezone profil masjid.
4. Migration test awal dan instrumented DAO test di emulator TV.
5. Perbaiki sisa lint minor dan siapkan Phase 2 (server/auth) setelah gate Phase 1.
