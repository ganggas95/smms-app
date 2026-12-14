# Rencana Pengembangan SMMS V1.1

**Status:** Disetujui — Phase 0–5 selesai
**Acuan:** [SMMS_V1_1.md](SMMS_V1_1.md) (SRS, TDD, QA Test Specification)  
**Baseline repo:** commit `725812f` (sample Leanback Android TV)  
**Tanggal rencana:** 2026-12-05  
**Target:** satu masjid, satu perangkat Android TV, local-first/offline-first

---

## 1. Ringkasan

SMMS V1.1 menggabungkan digital signage, pengelolaan jadwal shalat, petugas, Jumat, pengumuman, dashboard LAN, QR akses, backup/restore, audit log, dan sinkronisasi opsional dalam **satu APK Android TV**. Android TV menjadi host: display Compose for TV, embedded Ktor server, Room/SQLite, dan dashboard React yang disajikan dari aset APK.

Repo saat ini masih berupa sample Leanback "Movies". Rencana ini menggantinya secara bertahap dengan arsitektur SMMS. Eksekusi dilakukan per fase dengan checkpoint; Phase 0 selesai ketika toolchain dan skeleton terbukti build serta berjalan.

## 2. Tujuan dan kriteria sukses

Tujuan: seluruh FR-001 s.d. FR-016 terimplementasi, berjalan tanpa internet untuk fungsi inti, dan memenuhi NFR-001 s.d. NFR-005.

Definition of Done (dari §13 dokumen spesifikasi):

1. Test case kritis lulus.
2. Aplikasi berjalan pada Android TV target.
3. Embedded server dapat diakses lewat LAN.
4. Dashboard dapat dipakai dari browser HP/tablet/laptop.
5. Data tersimpan di SQLite.
6. Display tetap berfungsi tanpa internet.
7. Sinkronisasi opsional tidak merusak data lokal.
8. Backup dan restore teruji.
9. Countdown dan jadwal terverifikasi.
10. Soak test 168 jam lulus.
11. UAT takmir disetujui.

Kriteria engineering tambahan:

- `assembleDebug`, `testDebugUnitTest`, `lintDebug` hijau; `assembleRelease` lolos shrinker.
- API P95 < 500 ms di LAN; dashboard load < 5 detik; perubahan data tampil di TV < 2 detik; countdown ±1 detik.
- Tidak ada migrasi destruktif; tidak ada secret di log; restore memiliki rollback.

## 3. Baseline dan fakta environment

| Item | Nilai |
|---|---|
| Package | `com.alhikmah.smms` (repo) — berbeda dari contoh `com.alsyakam.smms` di dokumen; repo dipertahankan |
| Build | AGP 9.5.3, Gradle 9.6.0, JDK 17, compileSdk/targetSdk 37, minSdk awal 36 (akan diturunkan) |
| Dependency awal | `core-ktx`, `leanback`, `glide` — semua sample |
| SDK lokal | platform android-34 dan android-37.0, build-tools 34/36 |
| Emulator | `Television_4K` AVD tersedia; `emulator-5554` aktif |
| Node | Node 26.13, npm 11.20, pnpm 12.21 |
| Git | Belum ada; diinisialisasi pada Phase 0 |
| Gradle user home | `~/.gradle` di luar workspace; build memakai `GRADLE_USER_HOME` di workspace atau approval sandbox |

## 4. Keputusan teknis

| Area | Keputusan | Alasan |
|---|---|---|
| Struktur | Satu modul `:app`, package berlapis `platform/`, `data/`, `domain/`, `feature/`, `server/`, `sync/`, `security/`, `ui/`; `dashboard-web/` terpisah | Sesuai saran dokumen, menghindari kompleksitas toolchain multi-modul |
| minSdk | 28 (Android 9) | TV yang beredar; `java.time` native; Compose/Room/WorkManager mendukung |
| UI TV | Compose for TV (`androidx.tv:tv-material`), fullscreen | Mandat dokumen |
| DI | Manual `AppContainer` | Graph kecil, tanpa codegen tambahan |
| Database | Room 2.8.5 + KSP, WAL, schema diekspor, versi 3 | NFR-002; v3 menambah cache sync EQuran |
| Server | Ktor 3.3.3 engine CIO di foreground service `specialUse` | Kompatibel Kotlin 2.2.10 (metadata 2.2) |
| Hosting dashboard | Vite dist disalin ke `app/src/main/assets/dashboard`, disajikan handler Ktor | Kontrol MIME/cache/SPA fallback |
| Auth | bcrypt cost 12 + opaque session 256-bit (SHA-256 di DB), cookie HttpOnly/SameSite=Strict, CSRF double-submit, rate limit login | NFR-003, Java murni |
| Otorisasi | Satu peran ADMIN | Dokumen V1 hanya Takmir |
| Waktu | `java.time`, timezone profil masjid, `Clock` di-inject | Countdown absolut, DST aman |
| Sync | Provider EQuran.id (HTTPS, opt-in, cache 30 hari, approval admin); default NONAKTIF; SIHAT ditunda | FR-014; EQuran terverifikasi Phase 2.5, bukan SIHAT |
| Backup | ZIP `.smmsbackup` + manifest/checksum; enkripsi AES-GCM opsional via passphrase | FR-015 |
| Bahasa | Indonesia | Target pengguna |

### 4.1 Versi yang di-pin

| Komponen | Versi |
|---|---|
| AGP / Gradle / JDK | 9.5.3 / 9.6.0 / 17 |
| Kotlin (built-in AGP) | 2.2.10 |
| KSP | 2.2.10-2.0.2 |
| Compose compiler plugin | 2.2.10 |
| Compose BOM | 2026.02.01 (Compose 1.10.4) |
| Compose for TV | 1.1.0 |
| Activity / Lifecycle | 1.13.0 / 2.11.1 |
| Room | 2.8.5 |
| Ktor | 3.3.3 |
| Coroutines / Serialization | 1.10.2 / 1.9.0 |
| WorkManager | 2.12.0 |
| ZXing / bcrypt | 3.5.4 / 0.10.2 |

Kenaikan versi (KGP/Ktor/KSP) hanya dilakukan setelah build dan test pada stack ini stabil; Ktor 3.4+ memakai Kotlin 2.3 sehingga tidak dipakai selama KGP built-in 2.2.10.

## 5. Arsitektur dan struktur proyek

```text
Android TV (single APK, satu proses)
┌──────────────────────────────────────────────────────────┐
│ MainActivity (Compose for TV, fullscreen, keep screen)   │
│   └─ DisplayScreen + RotationEngine + PriorityPolicy     │
│                                                          │
│ WebServerService (foreground, specialUse)                │
│   └─ Ktor CIO :8080 → REST /api/v1, static dashboard     │
│                                                          │
│ Room / SQLite (satu sumber kebenaran, Flow)              │
│   └─ repositories ← dashboard & display                  │
│                                                          │
│ WorkManager (sync opsional saja)                         │
│ NetworkAddressProvider → URL + QR                        │
└──────────────────────────────────────────────────────────┘
              ▲ HTTP LAN (HP/laptop, browser)
```

Struktur package:

```text
app/src/main/java/com/alhikmah/smms/
├── SmmsApp.kt
├── MainActivity.kt
├── platform/        AppContainer, Clock, NetworkMonitor, BootReceiver
├── data/
│   ├── db/          AppDatabase, entity/, dao/, converter/
│   └── repository/  implementasi Room
├── domain/          model/, time/, schedule/, display/, security/, backup/
├── server/          WebServer, routes/, dto/, DashboardAssets, auth/
├── sync/            provider/, worker/
├── security/        PasswordHasher, SessionManager, Csrf, RateLimiter
└── feature/display/ DisplayScreen, slides, theme
```

## 6. Model data (skema v1)

Semua ID `TEXT` UUID; tanggal `TEXT YYYY-MM-DD`; jam `TEXT HH:mm`; waktu operasional `INTEGER` epoch millis.

| Tabel | Field kunci | Constraint/Index |
|---|---|---|
| `mosques` | name, address, village, district, regency, province, latitude, longitude, timezone, logo_path, contact, hijri_offset_days | satu baris `id="default"` |
| `admins` | username, password_hash, is_active, last_login_at | username unik |
| `admin_sessions` | token_hash (PK), admin_id, created_at, expires_at, last_seen_at, ip, user_agent | index expires_at |
| `officers` | name, category, phone, notes, is_active, archived_at | kategori deskriptif |
| `prayer_schedules` | prayer_date, prayer_name, prayer_time, source, is_approved, updated_by | UNIQUE(prayer_date, prayer_name); index tanggal |
| `auxiliary_times` | prayer_date, time_name, prayer_time, source | UNIQUE(prayer_date, time_name); opsional |
| `audio_markers` | marker_slot, asset_id, enabled | 5 penanda azan + 1 iqamah |
| `friday_config` | audio Jumat, lead, loop, durasi khutbah/shalat | satu baris |
| `friday_inspiration_flags` | inspiration_id | konten Jumat-saja |
| `iqamah_rules` | prayer_name, interval_minutes | prayer_name unik |
| `iqamah_overrides` | prayer_date, prayer_name, interval_minutes, note | UNIQUE(date, prayer) |
| `officer_assignments` | assignment_date, prayer_name, imam_id, muazin_id, notes | UNIQUE(date, prayer); FK RESTRICT |
| `friday_services` | service_date, khutbah_topic, notes | service_date unik; waktu memakai jadwal Zuhur |
| `friday_assignments` | friday_service_id, officer_id, role | UNIQUE(service, role); CASCADE/RESTRICT |
| `announcements` | title, content, priority, start_at, end_at, is_active, archived_at | index aktif + waktu |
| `display_configs` | slide_type, duration_seconds, is_enabled, display_order | slide_type unik |
| `app_settings` | key, value, updated_at | key-value bertipe |
| `audit_logs` | admin_id, action, entity_type, entity_id, change_summary, ip, created_at | append-only; index waktu/entity |
| `sync_metadata` | provider, last_attempt_at, last_success_at, last_imported_date, status, error_message | per provider |
| `sync_candidates` | prayer_date, prayer_name, old_time, old_source, new_time, provider, status, fetched_at | status index; `old_source` untuk NEW/UPDATE/CONFLICT |
| `sync_month_cache` | provider, province, kabkota, year_month, payload, fetched_at, expires_at | PK wilayah+bulan; TTL 30 hari |

Detail konvensi:

- WAL aktif; foreign key aktif; semua tulis dalam transaksi; audit dalam transaksi yang sama.
- Data pembacaan dikembalikan sebagai `Flow`; data tulis mengembalikan `DomainError` bertipe.
- Jadwal manual/CSV adalah prioritas tertinggi; sync hanya menulis setelah approval admin.
- Seed first-run: iqamah default (20/10/10/5/10 menit), display config default (30/15/15/20 detik), belum ada admin/jadwal.
- Migrasi tidak destruktif; schema diekspor ke `app/schemas/` dan diuji dengan `room-testing`.

## 7. Domain dan display engine

- `PrayerTimelineResolver`: jadwal + iqamah → event azan/iqamah; mendukung Subuh besok setelah Isya; tidak meminjam data hari sebelumnya; data hilang ditandai `MISSING`.
- `PrayerPriorityPolicy`: `NORMAL_ROTATION → PRE_AZAN → AZAN_TIME → PRE_IQAMAH → IQAMAH_TIME → RECOVERY → NORMAL_ROTATION`. Default PRE_AZAN 10 menit, AZAN 2 menit, PRE_IQAMAH sampai instant iqamah, IQAMAH 5 menit, RECOVERY 5 menit; dapat diubah lewat setting.
- `RotationEngine`: memilih slide; Prayer Dashboard selalu ada; Petugas/Jumat/Pengumuman dilewati bila tidak ada data; prioritas menghentikan rotasi; setelah recovery mulai dari Prayer Dashboard.
- Countdown dari `eventInstant - now`, tick 500 ms, tanpa decrement counter; target lewat → event berikutnya.
- Hijriah: `IslamicCalendar` Umm al-Qura + offset; fallback `HijrahDate`; dihilangkan bila tidak tersedia.
- `TimeSync` + `TimeTrustPolicy`: verifikasi NTP/HTTP, trusted app clock, mode aman saat jam terbukti salah; sinkronisasi manual dari dashboard.
- Dua jadwal Jumat berikutnya tampil sebagai slide rotasi setiap hari; petugas kosong → "Belum ditentukan".
- Overlay TV (remote OK/Info): URL, QR, status server/jaringan, port, peringatan jam, PIN setup.

## 8. Server dan keamanan

- `WebServerService` foreground `specialUse`, `START_STICKY`, retry + port fallback 8081–8090.
- Ktor plugin: JSON, StatusPages, CallLogging, DefaultHeaders, Compression, IP allowlist, session auth, CSRF, rate limit, request size limit.
- Allowlist default: loopback + private IPv4/IPv6; publik ditolak.
- Login bcrypt cost 12; sesi 12 jam absolut + 4 jam idle; cookie `HttpOnly; SameSite=Strict`; CSRF header untuk metode mutasi; 5 kegagalan login/15 menit → 429.
- Setup first-run via PIN 6 digit yang ditampilkan di TV; hanya bisa membuat admin pertama.
- Password 8–128 karakter; tidak pernah dilog; rehash saat login bila parameter berubah.
- Error envelope `{"error":{"code","message","fields"}}`; pesan Indonesia; tanpa stack trace.
- Static dashboard: `index.html` no-store, aset ber-hash immutable, fallback SPA untuk non-API.
- `/system/status`, `/system/network`, `/system/version`, `/system/qr.png`, `/health`.
- Logging tanpa body, password, token, atau data sensitif.

## 9. API v1

Base `/api/v1`.

| Grup | Endpoint |
|---|---|
| Auth | `POST /auth/login`, `POST /auth/logout`, `GET /auth/session`, `POST /auth/password` |
| Setup | `GET /setup/status`, `POST /setup` |
| Mosque | `GET /mosque/profile`, `PATCH /mosque/profile` |
| Prayers | `POST /prayers`, `GET /prayers?date=`, `GET /prayers/month?month=`, `PUT /prayers/{id}`, `POST /prayers/import`, `POST /prayers/import/preview`, `GET /prayers/import/template` |
| Iqamah | `GET /iqamah-rules`, `PUT /iqamah-rules`, `GET/POST/DELETE /iqamah-overrides` |
| Officers | `GET /officers`, `POST /officers`, `PATCH /officers/{id}`, `DELETE /officers/{id}` (arsip) |
| Assignments | `GET /assignments?date=`, `POST /assignments`, `PUT /assignments/{id}`, `DELETE /assignments/{id}` |
| Friday | `GET /friday-services`, `POST /friday-services`, `PUT /friday-services/{id}`, `DELETE /friday-services/{id}`, `GET/PUT /friday/config` |
| Audio markers | `GET/PUT /audio-markers` |
| Waktu tambahan | `GET /auxiliary-times/month`, `POST/PUT/DELETE /auxiliary-times`, `GET/PUT /display/auxiliary-times` |
| Announcements | `GET /announcements`, `POST /announcements`, `PUT /announcements/{id}`, `DELETE /announcements/{id}` |
| Display | `GET /display/config`, `PUT /display/config`, `GET/PUT /display/low-power` |
| System | `GET /system/status`, `GET /system/network`, `GET /system/version`, `GET /system/qr.png`, `GET /health` |
| Sync | `GET/PUT /sync/config`, `GET /sync/status`, `GET /sync/equran/provinces`, `POST /sync/equran/kabkota`, `POST /sync/schedules`, `GET /sync/preview`, `POST /sync/approve`, `POST /sync/reject` |
| Backup | `POST /backup`, `GET /backup/list`, `GET /backup/download/{name}`, `POST /backup/restore` |
| Audit | `GET /audit-logs?page=&type=` |

Kode error: `VALIDATION_ERROR`, `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`, `CONFLICT`, `DUPLICATE`, `INACTIVE_OFFICER`, `RATE_LIMITED`, `SETUP_REQUIRED`, `RESTORE_IN_PROGRESS`, `PROVIDER_NOT_CONFIGURED`, `BACKUP_INVALID`, `UNSUPPORTED_SCHEMA_VERSION`, `INTERNAL_ERROR`, serta kode sync `PROVIDER_UNAVAILABLE`, `PROVIDER_DATA_UNAVAILABLE`, `PROVIDER_PROTOCOL_ERROR`, `INVALID_SYNC_DATA`, `TIMEZONE_MISMATCH`, `SYNC_NOT_CONFIGURED`, `SYNC_IN_PROGRESS`, `SOURCE_ACK_REQUIRED`, `CONFLICT_REQUIRES_CONFIRMATION`, `CANDIDATE_NOT_FOUND`, `PAYLOAD_TOO_LARGE`.

## 10. Dashboard web

React 19 + TypeScript + Vite (custom History API router + hook data fetching). Halaman: `/setup`, `/login`, `/` overview, `/mosque`, `/prayers`, `/iqamah`, `/officers`, `/assignments`, `/friday`, `/announcements`, `/display`, `/sync`, `/backup`, `/system`, `/account`.

- API client memakai cookie sesi + header CSRF; 401 → login; 409/422 → error per field.
- Format tanggal/jam memakai timezone masjid (`Intl`, `id-ID`).
- Responsif 360–1440 px; tanpa CDN/aset eksternal; teks pengumuman di-escape React.
- QR di overview dari endpoint server; refresh saat jaringan berubah.
- Test: Vitest + React Testing Library, `tsc --noEmit`, ESLint.

## 11. Backup, restore, CSV, audit

- Backup: gate tulis → WAL checkpoint → ZIP (manifest, database.db, files, checksums) → metadata → retensi 10 → audit.
- Restore: validasi ZIP/checksum/versi/integrity → safety backup → gate eksklusif → tutup Room → swap atomik → buka & verifikasi → rollback bila gagal; konfirmasi eksplisit; 503 selama proses.
- CSV: header `prayer_date,prayer_name,prayer_time`, ≤ 2 MB/1000 baris, all-or-nothing default, preview/dry-run, laporan baris, audit.
- Audit: login/logout/gagal login, perubahan jadwal/petugas/assignment/Jumat/pengumuman/konfigurasi, import, backup, restore, sync; ringkasan JSON; tanpa secret.

## 12. Sinkronisasi opsional — EQuran.id

- Provider `EquranScheduleProvider` (API v2) + `EquranSyncService`; default `NONE`, opt-in admin.
- Provinsi/kota dari daftar API; timezone dipetakan per provinsi dan harus sama dengan profil masjid.
- Fetch bulan berjalan + berikutnya (maksimal 3 bulan) → cache 30 hari → validasi ketat → `sync_candidates`.
- Preview `NEW/UPDATE/CONFLICT`; approve/reject per kandidat; apply dalam transaksi + audit.
- Data manual/CSV prioritas; auto-approve hanya baris baru bila diaktifkan; konflik selalu perlu konfirmasi.
- WorkManager periodik 24 jam hanya bila `autoSync=true`, constraint jaringan, backoff; tidak dipakai untuk countdown/server.
- Halaman `/sync` dashboard tersedia sejak Phase 4; config tetap dapat diakses via API.
- Detail kontrak, batasan, dan atribusi: [EQURAN_INTEGRATION.md](EQURAN_INTEGRATION.md).
- SIHAT tetap ditunda; EQuran bukan API resmi Kemenag.

## 13. Roadmap dan estimasi

| Fase | Fokus | Estimasi | Exit criteria |
|---|---|---:|---|
| 0. Foundation | Hapus sample, git, toolchain, skeleton Compose/Room/Ktor/dashboard, build pipeline | 3–4 hari | build/test/lint hijau; Compose dan Ktor berjalan; dashboard dimuat dari aset; Room+KSP dan release shrinker lolos |
| 1. Data core | Skema lengkap, DAO, repository, seed, migrasi, clock, auth store | 6–8 hari | semua DAO/repository teruji; constraint berfungsi; audit dasar |
| 2. Server & auth | FGS, Ktor, static, auth/CSRF/rate limit/allowlist, CRUD API | 8–10 hari | endpoint §9 teruji; SRV-001..009; login dari HP |
| 2.5. Sync EQuran | Provider EQuran, cache, preview/approve, WorkManager, API, migrasi v3 | 5–7 hari | live smoke 310 kandidat; konflik/timezone/cache/idempotensi; SYN-001..007 |
| 3. TV display | Compose TV, timeline, countdown, rotasi, prioritas, Hijriah, slide, overlay | 8–10 hari | DSP-001..010; < 2 detik; ±1 detik; 1080p/4K; offline |
| 4. Dashboard | Semua halaman, setup/login, QR, sync `/sync`, responsif, audit | 10–14 hari | AUTH/MOS/PRY/IQA/OFF/FRI/ANN lulus; sync page; UI responsif |
| 5. Reliability | Backup/restore, CSV import, audit lengkap, boot/recovery | 6–8 hari | BAK/OFFL/PRY-004..005; restore rollback |
| 6. Hardening | Security/perf, 168 jam, device compatibility, UAT, signing | 8–10 hari | DoD §2; APK release; UAT |

Total ± 50–67 dev-days (termasuk Phase 2.5); TV/server dan dashboard dapat paralel setelah Phase 1.

## 14. Risiko dan mitigasi

| Risiko | Mitigasi |
|---|---|
| Kompatibilitas AGP 9.5.3/Kotlin 2.2.10/KSP/Compose | Versi di-pin; Phase 0 membuktikan build debug/release |
| Ktor tidak stabil di Android TV | FGS `specialUse`, retry/port fallback, uji di emulator/perangkat; Ktor 3.3.3 dipilih agar metadata Kotlin cocok |
| minSdk 36 tidak kompatibel perangkat | Turunkan ke 28; uji hardware final |
| Sandbox Gradle | `GRADLE_USER_HOME` workspace atau approval |
| HTTP LAN polos | Cookie flags, allowlist private, rate limit, opsi HTTPS di masa depan |
| Jam perangkat tidak akurat | Trusted app clock + NTP/HTTP, mode aman saat `INVALID`, sinkronisasi manual dari dashboard; panduan di [TIME_SYNC.md](TIME_SYNC.md) |
| Auto-start/FGS berbeda per OEM | Uji perangkat; dokumentasi best-effort |
| SIHAT belum terverifikasi | Sync default NONAKTIF; EQuran opt-in; adapter pluggable |
| EQuran.id pihak ketiga, tanpa SLA, cakupan 34 provinsi/2026–2028 | Cache, opt-in, preview/approval, fallback manual, atribusi, validasi ketat |
| Restore merusak data | Gate, safety backup, integrity check, rollback, test BAK-006 |
| Dashboard asset tidak ikut | Gradle task buildDashboard + cek aset; release gagal bila kosong |

## 15. Keputusan terbuka (default diusulkan)

1. Perangkat TV final dan minSdk (default 28).
2. Metode auth (default bcrypt + session cookie + CSRF).
3. Sumber sync (default NONAKTIF; EQuran.id opt-in; CSV import manual; SIHAT ditunda).
4. Auto-start (best-effort BOOT_COMPLETED).
5. Enkripsi backup (default opsional).
6. Durasi prioritas (default 10/2/interval/5/5 menit).
7. Screen blanking (default tidak pernah; opsi dim/pixel shift).
8. Retensi backup (10 file, manual).
9. HTTPS LAN (tidak termasuk V1).
10. Multi-admin/RBAC (tidak termasuk V1).

## 16. Di luar ruang lingkup

Audio azan/amplifier, absensi QR, pembayaran/donasi, streaming video, multi-masjid/SaaS, aplikasi Android admin terpisah, sinkronisasi antar-TV, perhitungan waktu shalat astronomis lokal, integrasi SIHAT tanpa verifikasi.

## 17. Checklist Phase 0

- [x] Inisialisasi git dan baseline commit.
- [x] Dokumentasi rencana dan test plan.
- [x] Version catalog, build config, Gradle properties.
- [x] Hapus kode/resource sample Leanback.
- [x] Skeleton `SmmsApp`, `MainActivity`, Compose TV hello.
- [x] Room minimal + KSP.
- [x] Ktor CIO `/api/v1/health` + static dashboard.
- [x] Foreground service, boot receiver, manifest.
- [x] Network address provider + QR endpoint.
- [x] Dashboard React/Vite shell + Gradle asset pipeline.
- [x] Unit test domain + Ktor test.
- [x] `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleRelease`.
- [x] Verifikasi di emulator TV dan laporan Phase 0.

Hasil lengkap, termasuk bug yang ditemukan dan penyimpangan teknis, ada di
[PHASE_0_REPORT.md](PHASE_0_REPORT.md).

## 18. Checklist Phase 1 — Data Core

- [x] Skema Room v2 lengkap (16 tabel, FK, unique index) + schema export.
- [x] Migrasi 1→2 dengan validasi Room `MigrationTestHelper`.
- [x] DAO untuk masjid, jadwal, iqamah, petugas, penugasan, Jumat, pengumuman,
      display, admin/session, audit, sync.
- [x] Model domain, validator, mapper, `DomainError`/`Outcome`.
- [x] Repository Room + audit dalam transaksi.
- [x] Seeder idempotent (masjid, iqamah, display, settings).
- [x] `PrayerTimelineResolver`, `PrayerPriorityPolicy`, `RotationEngine`.
- [x] Unit test domain 53 test + instrumented test 10 test.
- [x] Build debug/release/lint lulus.
- [x] Verifikasi database v2 dan seed pada emulator TV.

Hasil lengkap ada di [PHASE_1_REPORT.md](PHASE_1_REPORT.md).

## 19. Checklist Phase 2 — Server & Auth

- [x] bcrypt password hashing + password policy.
- [x] Session opaque (SHA-256 di DB), cookie HttpOnly/SameSite, expiry absolut + idle.
- [x] CSRF double-submit untuk seluruh mutasi terautentikasi.
- [x] Rate limit login/setup + audit login gagal.
- [x] Setup first-run dengan PIN TV (bcrypt hash, hilang setelah setup).
- [x] IP allowlist LAN + error envelope DomainError.
- [x] API v1 auth, masjid, jadwal, iqamah/override, petugas, penugasan, Jumat,
      pengumuman, display, system, audit.
- [x] Test Ktor auth/CSRF/rate limit/session/CRUD + security primitives.
- [x] Build debug/release/lint + runtime debug & release R8 di emulator TV.

Hasil lengkap ada di [PHASE_2_REPORT.md](PHASE_2_REPORT.md).

## 20. Checklist Phase 2.5 — Sync EQuran.id

- [x] Catatan API, batasan, timezone, terms/atribusi (`EQURAN_INTEGRATION.md`).
- [x] Room v3: `sync_candidates.old_source`, `sync_month_cache`, migrasi 2→3.
- [x] Provider Ktor EQuran: provinsi/kota/bulan, validasi echo/hari/waktu, cache 30 hari.
- [x] SyncEngine: config, fetch/stage, preview, approve/reject, audit, idempotensi, konflik.
- [x] Endpoint `/sync/*` dengan auth/CSRF.
- [x] WorkManager periodic 24 jam + scheduler dari config.
- [x] Test provider, API sync, migrasi v1→v3/v2→v3, SyncEngine instrumented.
- [x] Live smoke: 310 kandidat, approve, 155+155 baris SYNC, cache, konflik, timezone mismatch.
- [x] Build debug/release/lint dan release R8.

Hasil lengkap ada di [PHASE_2_5_REPORT.md](PHASE_2_5_REPORT.md).

## 21. Checklist Phase 3 — TV Display

- [x] DisplayViewModel menghubungkan Room Flow ke frame TV.
- [x] Timeline lima shalat, shalat berikutnya, countdown absolut 500 ms.
- [x] Hijriah Umm al-Qura + offset profil.
- [x] Rotasi slide + skip data kosong + priority overlay pre-azan/azan/pre-iqamah/iqamah/recovery.
- [x] Petugas, Jumat (setting Jumat/Kamis), pengumuman aktif, atribusi sumber sync.
- [x] Overlay QR/URL/status jaringan dari remote OK/Info.
- [x] Sinkronisasi waktu NTP/HTTP + mode aman saat jam perangkat terbukti salah.
- [x] Verifikasi 4K + 1080p dan rotasi live.
- [x] `DisplayFrameBuilderTest`, `TimeTrustPolicyTest`, `SystemAppClockTest`, seluruh test lama; build debug/release/lint.

Hasil lengkap ada di [PHASE_3_REPORT.md](PHASE_3_REPORT.md).

## 22. Checklist Phase 4 — Dashboard Web

- [x] Setup PIN TV, login/logout, ubah password, sesi + CSRF.
- [x] Ringkasan operasional, QR, status server, jadwal, sync, pengumuman.
- [x] Data masjid, jadwal bulanan CRUD, iqamah/override.
- [x] Petugas CRUD/arsip, penugasan harian imam/muazin.
- [x] Jumat + peran, pengumuman + periode/prioritas/arsip.
- [x] Display config: aktif, durasi, urutan slide.
- [x] Halaman `/sync`: lokasi, persetujuan sumber, fetch, preview, approve/reject/konflik.
- [x] Sistem, jaringan, QR, audit; akun.
- [x] Responsif mobile; SPA fallback untuk refresh route langsung.
- [x] `pnpm typecheck`, `pnpm build`, Gradle test/lint/debug/release.

Catatan: backup/restore dan CSV masuk Phase 5; halaman `/backup` masih status.

Hasil lengkap ada di [PHASE_4_REPORT.md](PHASE_4_REPORT.md).

## 23. Checklist background TV

- [x] Mode tema, warna solid, dan gambar unggahan.
- [x] Batas 8 MB, JPEG/PNG/WebP, EXIF, downscale, crop tengah, peredup.
- [x] Penyimpanan privat berversi tanpa migrasi Room.
- [x] API background + auth/CSRF + caching versi.
- [x] Dashboard `/display` preview, upload, hapus, simpan.
- [x] TV background layer + fallback tema.
- [x] Test unit/instrumented/API; build debug/release/lint.

Detail: [DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md).

## 24. Checklist Phase 5 — Reliability, Backup, CSV

- [x] Backup `.smmsbackup` (manifest, SQLite snapshot, file background, checksum).
- [x] Enkripsi AES-GCM opsional + PBKDF2; passphrase tidak disimpan.
- [x] Restore validasi, safety backup, transaksi ATTACH, foreign key check, rollback.
- [x] Sesi dihapus setelah restore; dashboard login ulang.
- [x] Retensi 10 backup; `backup.last_created_at`.
- [x] CSV dry-run/import all-or-nothing/export bulanan.
- [x] Audit backup/restore/import.
- [x] BootReceiver/foreground service tetap tersedia.
- [x] 136 unit + 25 instrumented test; lint 0 error; debug/release R8.

Detail: [PHASE_5_REPORT.md](PHASE_5_REPORT.md).
