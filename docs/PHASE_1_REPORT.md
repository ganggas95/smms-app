# Laporan Phase 1 — Data Core

**Tanggal:** 2026-12-05  
**Status:** Selesai (gate Phase 1 lulus)  
**Acuan:** [SMMS_DEVELOPMENT_PLAN.md](SMMS_DEVELOPMENT_PLAN.md), [TEST_PLAN.md](TEST_PLAN.md), [PHASE_0_REPORT.md](PHASE_0_REPORT.md)  
**Device uji:** Emulator Android TV `Television_4K` (3840×2160, API 36, arm64)

## 1. Ruang lingkup yang diselesaikan

- Skema Room v2 lengkap: 16 tabel, foreign key, unique index, dan schema export.
- Migrasi eksplisit v1 → v2 yang mempertahankan data Phase 0.
- DAO lengkap untuk seluruh tabel operasional.
- Model domain, validator, mapper entity ↔ domain, `DomainError`/`Outcome`.
- Repository Room untuk masjid, jadwal, iqamah, petugas, penugasan, Jumat,
  pengumuman, display config, settings, admin, session, dan audit.
- `AuditWriter` (append-only, JSON summary, tanpa secret) + `DatabaseGate`.
- Seeder idempotent untuk profil masjid awal, iqamah default, display default, settings.
- Engine domain murni:
  - `PrayerTimelineResolver` (azan/iqamah absolut, lintas hari, timezone, override).
  - `PrayerPriorityPolicy` (PRE_AZAN → AZAN → PRE_IQAMAH → IQAMAH → RECOVERY).
  - `RotationEngine` (rotasi slide, skip data kosong, wrap, durasi).
- Unit test domain 53 test; instrumented test 10 test (migrasi + repository).
- Verifikasi runtime: database v2, seed benar, server tetap sehat.

## 2. Skema v2

| Tabel | Keterangan |
|---|---|
| `mosques` | Profil lengkap (desa, kecamatan, kabupaten, provinsi, logo, offset Hijriah), satu baris `default` |
| `prayer_schedules` | 5 waktu, unique `(prayer_date, prayer_name)`, source, approval, audit kolom |
| `officers` | Master petugas, kategori, aktif/arsip |
| `officer_assignments` | Penugasan per tanggal+shalat, unique, FK RESTRICT |
| `iqamah_rules` | Interval default per shalat |
| `iqamah_overrides` | Override per tanggal+shalat, unique |
| `friday_services` | Jadwal Jumat, unique tanggal |
| `friday_assignments` | Khatib/Imam/Muazin/Bilal, unique per service+role |
| `announcements` | Periode tayang, prioritas, aktif/arsip, index window |
| `display_configs` | Durasi/urutan/aktif per slide |
| `admins` | Akun takmir, hash password, status |
| `admin_sessions` | Token hash, expiry, idle tracking |
| `app_settings` | Key-value bertipe (server, prioritas, sesi, sync, backup) |
| `audit_logs` | Append-only, ringkasan JSON, IP, admin nullable |
| `sync_metadata` | Status provider sync |
| `sync_candidates` | Kandidat hasil sync untuk preview/approve |

Migrasi `1 → 2`:

- Tabel `mosques`, `prayer_schedules`, dan `admins` dibuat ulang dengan DDL v2 lalu data lama
  disalin; indexed ulang. Ini menjaga kecocokan schema dengan export Room sekaligus menghindari
  default value yang tidak diharapkan.
- 12 tabel baru dibuat beserta index/FK-nya.
- Divalidasi oleh `MigrationTest.migrate1To2_preservesExistingRowsAndAddsNewTables` (lulus).

## 3. Repository dan aturan domain

- `RoomMosqueRepository`, `RoomPrayerRepository`, `RoomIqamahRepository`,
  `RoomOfficerRepository`, `RoomAssignmentRepository`, `RoomFridayRepository`,
  `RoomAnnouncementRepository`, `RoomDisplayConfigRepository`, `RoomSettingsRepository`,
  `RoomAdminRepository`, `RoomSessionRepository`, `RoomAuditRepository`.
- Semua operasi tulis multi-tabel memakai transaksi Room dan menulis audit di transaksi yang sama.
- Aturan yang ditegakkan:
  - Jadwal duplikat tanggal+shalat → `DUPLICATE`.
  - Petugas nonaktif tidak bisa di-assign → `INACTIVE_OFFICER`.
  - Penugasan tanpa petugas → `VALIDATION_ERROR`.
  - Duplikasi penugasan tanggal+shalat → `DUPLICATE`.
  - Pengumuman hanya terlihat pada `start_at <= now < end_at`, aktif, tidak arsip.
  - Petugas nonaktif tidak bisa dipakai di Jumat.
  - Profil masjid: koordinat, timezone, offset Hijriah, kontak divalidasi.
  - Display config: durasi 5–3600 detik, urutan ≥ 0, slide unik.
  - Admin: username 3–64 karakter dengan pola aman.
- Seeder: masjid awal (timezone Asia/Makassar), iqamah 20/10/10/5/10, display 30/15/15/20,
  setting `setup.completed=false`, `sync.provider=NONE`, `backup.encryption=OFF`, threshold
  prioritas 10/2/5/5, session 720/240 menit. Idempotent lewat `schema.seeded`.

## 4. Engine domain

- **Timeline**: lima slot harian; azan/iqamah sebagai `Instant` absolut; jadwal besok ikut
  dihitung untuk Subuh setelah Isya; baris hilang tidak diisi otomatis; override iqamah per tanggal.
- **Priority**: state machine murni; default PRE_AZAN 10 menit, AZAN 2 menit, PRE_IQAMAH sampai
  iqamah, IQAMAH 5 menit, RECOVERY 5 menit; threshold dapat diubah. Tidak ada audio, hanya visual.
- **Rotation**: slide yang tidak punya data dilewati; Prayer Dashboard selalu tersedia sebagai
  fallback; urutan dan durasi dari display config; wrap aman; hitungan sisa waktu ke slide berikutnya.

## 5. Hasil pengujian

| Gate | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **53 test, 0 failure** |
| `:app:connectedDebugAndroidTest` | **10 test, 0 failure** (migrasi + 9 repository) |
| `:app:lintDebug` | Lulus — 22 warning, 0 error |
| `:app:assembleDebug` | Lulus — 38 MB |
| `:app:assembleRelease` | Lulus — 2,9 MB, R8 aktif |

Cakupan unit test:

- `PrayerTimelineResolverTest` (8): slot, upcoming, tepat azan, lintas hari, data hilang,
  override, timezone, jadwal kosong.
- `PrayerPriorityPolicyTest` (9): normal, batas PRE_AZAN, AZAN, PRE_IQAMAH, IQAMAH, RECOVERY,
  threshold kustom, data hilang, Subuh hari berikutnya.
- `RotationEngineTest` (8): skip slide, data tersedia, disable/durasi nol, fallback prayer,
  wrap, elapsed negatif, sisa waktu, plan kosong.
- `ValidatorsTest` (8): masjid, koordinat/timezone, iqamah, petugas, pengumuman, display, waktu.
- Test Phase 0 tetap lulus: countdown, pemilih IP/port, health/static route.

Cakupan instrumented test:

- Migrasi 1→2 mempertahankan masjid/jadwal/admin dan menambah 12 tabel baru.
- Seeder idempotent, duplikasi jadwal, petugas nonaktif, penugasan, pengumuman, Jumat,
  display/iqamah, admin/session, audit.

## 6. Verifikasi runtime

Setelah memasang debug Phase 1 di emulator TV:

- Room membuka database tanpa crash; `PRAGMA user_version = 2`.
- Seed: 5 `iqamah_rules`, 4 `display_configs`, masjid `default` dengan timezone `Asia/Makassar`,
  `schema.seeded=true`, `setup.completed=false`, `sync.provider=NONE`.
- Server tetap sehat: health endpoint 200, FGS tetap berjalan.
- Debug dan release lolos build; R8 tidak mematahkan Room/Ktor.

Catatan: `connectedDebugAndroidTest` meng-uninstall aplikasi setelah tes, sehingga data Phase 0 di
emulator ikut terhapus. Migrasi tetap tervalidasi otomatis oleh `MigrationTestHelper`; database baru
kemudian diverifikasi langsung lewat salinan `smms.db` + WAL dari perangkat.

## 7. Keputusan dan keterbatasan

- Migrasi 1→2 memakai recreate table untuk tabel yang berubah; aman untuk data Phase 0 dan
  lolos validasi Room. Migrasi berikutnya akan memakai pola yang sama atau ALTER TABLE bila aman.
- `observeActive(now)` masih menerima timestamp tetap; Phase 3 akan menambahkan refresh/ticker
  untuk perubahan periode pengumuman tanpa query per detik.
- `RotationEngine` selalu menyertakan Prayer Dashboard meskipun config prayer dinonaktifkan;
  ini disengaja agar informasi utama tidak hilang. Perilaku dapat diubah di Phase 3 bila takmir
  membutuhkan kontrol penuh.
- `FridayRepository.save` hanya mengubah role yang ada di map; role yang tidak dikirim dibiarkan.
- `DatabaseGate` sudah ada tetapi belum dipakai restore (Phase 5).
- Hashing password/CSRF/session middleware belum diimplementasikan (Phase 2); repository hanya
  menyimpan hash yang diberikan.
- UI TV masih shell Phase 0; integrasi timeline/rotasi/prioritas ke layar dilakukan Phase 3.
- Lint tetap 22 warning: 17 peringatan versi dependency yang sengaja dipin, serta isu
  resource/manifest minor.

## 8. Artefak

| Artefak | Lokasi |
|---|---|
| Schema v1/v2 | `app/schemas/com.alhikmah.smms.data.db.AppDatabase/1.json`, `2.json` |
| Migrasi | `app/src/main/java/com/alhikmah/smms/data/db/DatabaseMigrations.kt` |
| Repository | `app/src/main/java/com/alhikmah/smms/data/repository/` |
| Domain engine | `app/src/main/java/com/alhikmah/smms/domain/` |
| Unit test | `app/src/test/java/` |
| Instrumented test | `app/src/androidTest/java/` |
| Laporan test | `app/build/reports/tests/testDebugUnitTest/`, `app/build/outputs/androidTest-results/` |

## 9. Langkah berikutnya (Phase 2 — Server & Auth)

1. Middleware autentikasi: bcrypt, session token, cookie, CSRF, rate limit login.
2. Endpoint auth/setup + seluruh CRUD API v1 di atas repository Phase 1.
3. Static dashboard tetap disajikan; API error envelope mengikuti `DomainError`.
4. Ktor test untuk auth/CSRF/rate limit/CRUD; update dashboard shell untuk login.
5. Setelah Phase 2, dashboard pages (Phase 4) dan integrasi display (Phase 3) dapat berjalan paralel.
