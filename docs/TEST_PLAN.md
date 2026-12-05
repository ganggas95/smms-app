# Rencana Pengujian SMMS V1.1

**Acuan:** [SMMS_V1_1.md](SMMS_V1_1.md) §Dokumen 3 dan [SMMS_DEVELOPMENT_PLAN.md](SMMS_DEVELOPMENT_PLAN.md)  
**Status:** Aktif — diperbarui setiap fase

## 1. Prinsip

- Setiap ID test case pada dokumen QA wajib punya bukti: otomatis, atau manual dengan hasil dan tanggal.
- Domain engine diuji sebagai fungsi murni dengan `Clock` tetap; tidak ada `Thread.sleep` untuk logika waktu.
- API diuji dengan fake repository agar cepat dan deterministik; Room diuji terpisah pada perangkat.
- Test tidak bergantung pada internet, kecuali test sync yang memakai server lokal/fake.
- Perintah gate dijalankan pada setiap fase; kegagalan memblokir fase berikutnya.

## 2. Lingkungan

| Lingkungan | Isi |
|---|---|
| JVM | JDK 17, Gradle 9.6.0, AGP 9.5.3 |
| Unit test | JUnit4, kotlin-test, coroutines-test, Turbine |
| API test | Ktor `testApplication` + fake repository |
| Android | Emulator `Television_4K` (API 37) dan perangkat TV final |
| Dashboard | Node 26 / pnpm 12, Vitest + React Testing Library, `tsc --noEmit` |
| Database | Room in-memory dan file DB pada perangkat |

## 3. Perintah gate

```bash
# Android
GRADLE_USER_HOME=.gradle-user ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleRelease

# Instrumented (perangkat/emulator)
./gradlew :app:connectedDebugAndroidTest

# Dashboard
cd dashboard-web && pnpm install --frozen-lockfile && pnpm test && pnpm build
```

## 4. Traceability test case

Legenda jenis: **U** unit JVM, **S** server/API, **D** database instrumented, **UI** Compose UI, **W** dashboard web, **M** manual/perangkat.

### 4.1 Authentication

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| AUTH-001 | Login kredensial benar | S | `AuthRoutesTest.loginSuccess` |
| AUTH-002 | Password salah ditolak | S | `AuthRoutesTest.loginWrongPassword` |
| AUTH-003 | Sesi kedaluwarsa → login lagi | S | `SessionManagerTest.expiredSession` |
| AUTH-004 | Login berulang gagal → 429 | S | `RateLimiterTest.blocksAfterFiveFailures` |
| AUTH-005 | Logout mengakhiri sesi | S | `AuthRoutesTest.logoutInvalidatesSession` |

### 4.2 Profil masjid

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| MOS-001 | Membuat profil | S | `MosqueRoutesTest.createProfile` |
| MOS-002 | Ubah koordinat | S | `MosqueRoutesTest.updateCoordinates` |
| MOS-003 | Ubah timezone memengaruhi jadwal | U + S | `PrayerTimelineResolverTest.timezoneChange` |
| MOS-004 | Koordinat tidak valid | S | `MosqueValidationTest.invalidCoordinates` |

### 4.3 Jadwal shalat

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| PRY-001 | Input jadwal harian | S + D | `PrayerRoutesTest.createSchedule` |
| PRY-002 | Edit jadwal tampil di display | S + U | `PrayerTimelineResolverTest.updatedTime` |
| PRY-003 | Duplikasi tanggal+shalat ditolak | S + D | `PrayerScheduleDaoTest.uniqueConstraint` |
| PRY-004 | Import CSV valid | U + S | `CsvPrayerParserTest.validFile` |
| PRY-005 | Import CSV invalid | U + S | `CsvPrayerParserTest.invalidRows` |
| PRY-006 | Pergantian bulan | U | `PrayerTimelineResolverTest.monthRollover` |
| PRY-007 | Jadwal tidak tersedia | U + UI | `MissingScheduleTest` / `DspMissingDataTest` |

### 4.4 Iqamah

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| IQA-001 | Atur interval iqamah | S | `IqamahRoutesTest.updateRules` |
| IQA-002 | Ubah Subuh tidak mengubah lainnya | U | `IqamahResolverTest.onlySubuhChanges` |
| IQA-003 | Override tanggal | U + D | `IqamahResolverTest.dateOverride` |
| IQA-004 | Interval tidak valid | S | `IqamahValidationTest.rejectsNegative` |

### 4.5 Petugas

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| OFF-001 | Tambah petugas | S | `OfficerRoutesTest.create` |
| OFF-002 | Edit petugas | S | `OfficerRoutesTest.update` |
| OFF-003 | Nonaktifkan petugas | S | `OfficerRoutesTest.deactivate` |
| OFF-004 | Assign petugas nonaktif ditolak | S | `AssignmentRoutesTest.inactiveOfficer` |
| OFF-005 | Penugasan ganda terdeteksi | S + D | `AssignmentDaoTest.uniqueDatePrayer` |

### 4.6 Jumat

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| FRI-001 | Membuat jadwal Jumat | S | `FridayRoutesTest.create` |
| FRI-002 | Atur khatib | S | `FridayRoutesTest.setKhatib` |
| FRI-003 | Atur imam dan bilal | S | `FridayRoutesTest.setImamBilal` |
| FRI-004 | Jadwal kedaluwarsa tidak tampil | U | `FridayVisibilityTest.expiredHidden` |
| FRI-005 | Tanpa petugas → "Belum ditentukan" | U + UI | `FridayVisibilityTest.missingOfficer` |

### 4.7 Pengumuman

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| ANN-001 | Membuat pengumuman | S | `AnnouncementRoutesTest.create` |
| ANN-002 | Aktif ditampilkan | U | `AnnouncementSelectorTest.activeVisible` |
| ANN-003 | Kedaluwarsa tidak tampil | U | `AnnouncementSelectorTest.expiredHidden` |
| ANN-004 | Prioritas mengubah urutan | U | `AnnouncementSelectorTest.priorityOrder` |
| ANN-005 | Nonaktif tidak tampil | U | `AnnouncementSelectorTest.inactiveHidden` |

### 4.8 Display engine

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| DSP-001 | Fullscreen | M | Screenshot 4K/1080p; `phase3-*.png` |
| DSP-002 | Rotasi normal | U + M | `DisplayFrameBuilderTest.rotation`, `RotationEngineTest` |
| DSP-003 | Slide tanpa data dilewati | U | `DisplayFrameBuilderTest.emptySlides`, `RotationEngineTest` |
| DSP-004 | Countdown benar | U + M | `DisplayFrameBuilderTest`, screenshot |
| DSP-005 | PRE_AZAN | U + M | `PriorityPolicyTest.preAzan`, screenshot priority |
| DSP-006 | AZAN_TIME | U | `PriorityPolicyTest.azan` |
| DSP-007 | PRE_IQAMAH | U | `PriorityPolicyTest.preIqamah` |
| DSP-008 | IQAMAH_TIME | U | `PriorityPolicyTest.iqamah` |
| DSP-009 | RECOVERY → normal | U | `PriorityPolicyTest.recovery` |
| DSP-010 | Perubahan jadwal → display update | S + M | Ubah jadwal/petugas/pengumuman via API → TV berubah |

### 4.9 Embedded server

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| SRV-001 | Aplikasi dibuka, server jalan | M | `adb shell` + `curl` |
| SRV-002 | Dashboard dari HP | M | Browser LAN/`adb forward` |
| SRV-003 | API tanpa login ditolak | S | `AuthGuardTest.unauthenticated` |
| SRV-004 | API dengan sesi valid | S | `AuthGuardTest.authenticated` |
| SRV-005 | Port konflik ditangani | U + S | `ServerPortFallbackTest` |
| SRV-006 | Wi-Fi putus → status berubah | M | Emulator toggle network |
| SRV-007 | IP berubah → QR diperbarui | U + M | `NetworkAddressProviderTest` |
| SRV-008 | Server berhenti → dashboard tidak bisa | M | `am stopservice` |
| SRV-009 | Server mulai kembali | M | restart service |

### 4.10 Offline

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| OFFL-001 | Internet putus, display tetap | M | Matikan data/Wi-Fi eksternal |
| OFFL-002 | Dashboard LAN tetap | M | Akses LAN |
| OFFL-003 | Data tetap dapat diedit | M + S | CRUD |
| OFFL-004 | Internet kembali, sync | M | Manual sync |
| OFFL-005 | Sync gagal, data lokal utuh | U + S | `SyncApplyTest.failureRollback` |
| OFFL-006 | Provider down, jadwal lokal dipakai | U | `SyncServiceTest.providerUnavailable` |

### 4.11 Sinkronisasi

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| SYN-001 | Sync valid | U | `EquranProviderTest`, `EquranSyncServiceTest.fetchStagesPreviewAndApprove` |
| SYN-002 | Data invalid ditolak | U | `EquranProviderTest` (hari/waktu/echo invalid) |
| SYN-003 | Konflik ditampilkan | U + D | `EquranSyncServiceTest.manualConflictRequiresConfirmation` |
| SYN-004 | Admin menolak → lokal tetap | S + D | `SyncRoutesTest`, `EquranSyncServiceTest` (reject) |
| SYN-005 | Admin setuju → diperbarui | S + D | `EquranSyncServiceTest.manualConflictRequiresConfirmation` |
| SYN-006 | Sync terputus → konsisten | U + D | `EquranProviderTest` retry/error; transaksi `EquranSyncServiceTest` |
| SYN-007 | Sync berulang tanpa duplikasi | U + D | `EquranSyncServiceTest.secondFetchUsesCache...` |

### 4.12 Backup/restore

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| BAK-001 | Buat backup | S + D | `BackupManagerTest.create` |
| BAK-002 | Download backup | S | `BackupRoutesTest.download` |
| BAK-003 | Restore valid | D + M | `RestoreManagerTest.validArchive` |
| BAK-004 | File rusak ditolak | U | `BackupValidatorTest.corruptChecksum` |
| BAK-005 | Versi tidak didukung ditolak | U | `BackupValidatorTest.unsupportedVersion` |
| BAK-006 | Restore gagal → DB lama aman | D | `RestoreManagerTest.rollbackOnFailure` |

### 4.13 Android device

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| AND-001 | Instalasi APK | M | `adb install` |
| AND-002 | Reboot, auto-start | M | Perangkat final |
| AND-003 | App dihentikan sistem, recovery | M | `adb shell am kill` |
| AND-004 | Listrik putus, DB konsisten | M | Cabut daya + `quick_check` |
| AND-005 | Remote tidak mengganggu display | M | Navigasi remote |
| AND-006 | Full HD layout | M | 1080p |
| AND-007 | 4K layout | M | `Television_4K` |
| AND-008 | Long-run tanpa leak | M | Soak 168 jam |

### 4.14 Keamanan

| ID | Skenario | Jenis | Target |
|---|---|---|---|
| SEC-001 | Brute force → rate limit | S | `RateLimiterTest` |
| SEC-002 | SQL injection | S + D | Input berisi SQL disimpan sebagai teks |
| SEC-003 | XSS pengumuman | W + UI | React escaping, teks TV |
| SEC-004 | CSRF | S | `CsrfTest.missingHeaderRejected` |
| SEC-005 | Sesi kedaluwarsa | S | `SessionManagerTest` |
| SEC-006 | Backup terlindungi | U + M | Passphrase opsional |
| SEC-007 | Akses subnet terlarang | S | `IpAllowlistTest.publicRejected` |

## 5. Data uji

- Waktu tetap: `2026-12-05T05:30:00+08:00` (Asia/Makassar), `Clock.fixed`.
- Jadwal: Subuh 04:45, Zuhur 12:05, Asar 15:20, Magrib 18:05, Isya 19:15.
- Iqamah: 20/10/10/5/10 menit.
- Petugas: satu aktif per kategori, satu nonaktif, satu untuk uji duplikasi.
- Pengumuman: satu aktif, satu kedaluwarsa, satu prioritas tinggi.
- Jumat: satu mendatang lengkap, satu tanpa petugas, satu kedaluwarsa.
- Backup: satu valid, satu checksum salah, satu schemaVersion tidak dikenal.

## 6. Performa

| Metrik | Target | Cara |
|---|---|---|
| API P95 LAN | < 500 ms | Loop request (autocannon/curl) ke endpoint baca |
| Dashboard load | < 5 detik | Browser/DevTools pada LAN |
| Update display | < 2 detik | Ubah jadwal → ukur sampai UI berubah (log/timestamp) |
| Countdown | ±1 detik | Bandingkan dengan `date` host pada beberapa titik |
| Soak | 168 jam | Logcat, memori (`dumpsys meminfo`), `PRAGMA quick_check` |

## 7. UAT

Checklist mengikuti §12 dokumen spesifikasi. UAT dilakukan bersama pengurus masjid; hasil dicatat dengan tanggal, perangkat, dan tanda tangan/approval.

## 8. Status saat ini (Phase 0 — selesai)

- [x] Unit test domain: `CountdownCalculatorTest` (4), `SelectPrimaryIpv4Test` (4)
- [x] Unit test port fallback: `ServerPortsTest` (3)
- [x] Ktor test: `HealthRoutesTest` (3), `DashboardRoutesTest` (6)
- [x] Build debug/release/lint: lulus (20 test, 0 failure; 22 warning lint; R8 lulus)
- [x] Verifikasi emulator TV: server 8080, health/dashboard/QR/SPA, Room WAL, FGS specialUse
- [x] Verifikasi release R8: fallback port 8081, proses tetap hidup, health/root 200

Rincian bukti dan screenshot ada di [PHASE_0_REPORT.md](PHASE_0_REPORT.md).

## 9. Status Phase 1 — Data Core (selesai)

- [x] Unit test domain: 53 test (timeline, priority, rotation, validasi, countdown, IP/port,
      routing Ktor), 0 failure.
- [x] Instrumented test 10 test di emulator TV: migrasi 1→2 + 9 repository/DAO.
- [x] Migrasi 1→2 mempertahankan data masjid, jadwal, admin dan menambah 12 tabel.
- [x] Repository: duplikasi jadwal/penugasan, petugas nonaktif, pengumuman, Jumat,
      display/iqamah, admin/session, audit, seeder idempotent.
- [x] Runtime: `PRAGMA user_version=2`, 5 iqamah, 4 display config, settings seed,
      health endpoint 200.
- [x] `assembleDebug`, `assembleRelease`, `lintDebug` lulus.

Rincian ada di [PHASE_1_REPORT.md](PHASE_1_REPORT.md).

## 10. Status Phase 2 — Server & Auth (selesai)

- [x] Auth/CSRF/rate limit/setup/session expiry/idle/ganti password: 12 test Ktor.
- [x] CRUD route: 8 test Ktor (profil, jadwal, petugas, pengumuman, display, Jumat, iqamah, 404).
- [x] Security primitives: bcrypt, token, rate limiter, IP allowlist.
- [x] 86 unit test total, 10 instrumented test, 0 failure.
- [x] Runtime debug: setup PIN TV, setup, session, CSRF 403/200, CRUD, audit.
- [x] Runtime release R8: setup, login, bcrypt, CRUD, system status.
- [x] `assembleDebug`, `assembleRelease`, `lintDebug` lulus.

Rincian ada di [PHASE_2_REPORT.md](PHASE_2_REPORT.md).

## 11. Status Phase 2.5 — Sync EQuran.id (selesai)

- [x] Provider EQuran: provinsi/kota/bulan, validasi HTTP + `code`, echo bulan/wilayah, 28–31 hari,
      lima waktu, cache parse, retry 5xx, mapping timezone 34 provinsi.
- [x] SyncEngine: config, fetch/stage, cache 30 hari, preview NEW/UPDATE/CONFLICT, approve/reject,
      audit, idempotensi, konflik manual, timezone mismatch.
- [x] API `/sync/*` + auth/CSRF: status/config/provinces/kabkota/schedules/preview/approve/reject.
- [x] Migrasi v1→v3 dan v2→v3; Room v3.
- [x] WorkManager periodic 24 jam; job terlihat di `dumpsys jobscheduler` saat autoSync aktif.
- [x] 104 unit test + 15 instrumented test, 0 failure; lint 25 warning/0 error; debug/release R8 lulus.
- [x] Live smoke: 310 kandidat, approve, 155 Des + 155 Jan `source=SYNC`, cache hit, konflik 409→200,
      timezone mismatch 422.

Rincian ada di [PHASE_2_5_REPORT.md](PHASE_2_5_REPORT.md).

## 12. Status Phase 3 — TV Display (selesai)

- [x] DisplayViewModel + DisplayFrameBuilder dari Room Flow.
- [x] Prayer dashboard, petugas, Jumat, pengumuman, priority overlay, QR/status overlay.
- [x] DisplayFrameBuilderTest (8) + ClockMonitorTest (3).
- [x] Rotasi dan priority live di emulator TV; 4K dan 1080p.
- [x] 115 unit test + 15 instrumented test, 0 failure; lint 25 warning/0 error; debug/release R8.
- [x] Perubahan jadwal/petugas/pengumuman lewat API tampil di TV.

Rincian ada di [PHASE_3_REPORT.md](PHASE_3_REPORT.md).

## 13. Status Phase 4 — Dashboard Web (selesai)

- [x] TypeScript strict + Vite production build.
- [x] Setup/login/logout/password; cookie sesi + CSRF.
- [x] Semua halaman data dan form CRUD utama.
- [x] Sync config/fetch/preview/approve/reject.
- [x] Refresh route langsung (SPA fallback) dan layout mobile 390 px.
- [x] Mutasi UI diuji manual: tambah petugas, fetch sync, logout.
- [x] 115 unit test + 15 instrumented test tetap lulus; lint 25 warning/0 error.

Rincian ada di [PHASE_4_REPORT.md](PHASE_4_REPORT.md).

## 14. Status background TV (selesai)

- [x] Model mode THEME/COLOR/IMAGE, validasi warna/dim, batas 8 MB.
- [x] Upload gambar: EXIF, downscale 3840 px, JPEG, file privat berversi.
- [x] API GET/PUT/upload/delete/image dengan auth + CSRF.
- [x] Dashboard preview, upload, hapus, simpan, peredup.
- [x] TV background layer + fallback tema + dim.
- [x] `DisplayBackgroundTest` (4 unit), `DisplayBackgroundRoutesTest` (5 unit),
      `DisplayBackgroundRepositoryTest` (6 instrumented).
- [x] Runtime upload/ganti/hapus, TV 4K, dan fallback.
- [x] 124 unit + 21 instrumented test, lint 0 error.

Rincian ada di [DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md).

## 15. Status Phase 5 — Reliability, Backup, CSV (selesai)

- [x] Backup ZIP + manifest/checksum + enkripsi passphrase opsional.
- [x] Restore tervalidasi, safety backup, 16 tabel, file background, sesi dihapus.
- [x] CSV parser/header/batas/duplikat; dry-run dan impor atomik; ekspor bulanan.
- [x] Audit `BACKUP_CREATE`, `BACKUP_RESTORE`, `PRAYER_CSV_IMPORT`.
- [x] Runtime backup/download/CSV/restore nyata; sesi lama 401.
- [x] 134 unit + 25 instrumented test, lint 0 error.

Rincian ada di [PHASE_5_REPORT.md](PHASE_5_REPORT.md).
