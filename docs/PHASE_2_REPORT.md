# Laporan Phase 2 — Server & Auth

**Tanggal:** 2026-12-05  
**Status:** Selesai (gate Phase 2 lulus)  
**Acuan:** [SMMS_DEVELOPMENT_PLAN.md](SMMS_DEVELOPMENT_PLAN.md), [TEST_PLAN.md](TEST_PLAN.md), [PHASE_1_REPORT.md](PHASE_1_REPORT.md)  
**Device uji:** Emulator Android TV `Television_4K` (API 36, arm64), debug + release R8

## 1. Ruang lingkup yang diselesaikan

- **Password hashing** bcrypt cost 12 (cost 4 hanya untuk unit test).
- **Session** opaque 256-bit, disimpan sebagai SHA-256; cookie `HttpOnly`, `SameSite=Strict`;
  expiry absolut 12 jam + idle 4 jam.
- **CSRF double-submit** untuk semua mutasi terautentikasi (`smms_csrf` + `X-CSRF-Token`).
- **Rate limit login/setup** 5 percobaan / 15 menit per IP+username (in-memory, reset saat sukses).
- **IP allowlist** loopback/private IPv4/IPv6, publik ditolak di level aplikasi.
- **Setup first-run** dengan PIN 6 digit yang ditampilkan di TV; disimpan sebagai hash bcrypt;
  PIN hilang dari layar setelah setup selesai.
- **API v1** untuk auth/setup, masjid, jadwal, iqamah + override, petugas, penugasan, Jumat,
  pengumuman, display config, system, dan audit.
- **Error envelope** terpusat dari `DomainError` (`VALIDATION_ERROR`, `UNAUTHORIZED`, `FORBIDDEN`,
  `DUPLICATE`, `INACTIVE_OFFICER`, `RATE_LIMITED`, dll) dengan status HTTP yang sesuai.
- **Audit** login sukses/gagal, setup, logout, perubahan data, dan password.
- Test Ktor untuk auth, CSRF, rate limit, session expiry/idle, setup, dan CRUD.
- Verifikasi runtime di debug dan release (R8) pada emulator TV.

## 2. Alur keamanan

```text
TV menampilkan PIN 6 digit (hanya di memori)
        │
HP ── POST /api/v1/setup {pin, username, password}
        │  bcrypt verify PIN + policy password/username
        ▼
admin dibuat + session token + CSRF token
        │  Set-Cookie: smms_session(HttpOnly), smms_csrf
        ▼
POST /api/v1/auth/login → session + CSRF
        │
GET  /api/v1/**   → cookie session
POST/PUT/PATCH/DELETE → cookie session + X-CSRF-Token
```

- Token sesi 32 byte acak (base64url); DB hanya menyimpan SHA-256.
- Password 8–72 byte UTF-8; bcrypt cost 12.
- PIN setup diverifikasi dengan bcrypt; setup ditolak jika admin sudah ada.
- Session dihapus saat logout, password berubah, kedaluwarsa absolut, atau idle > 4 jam.
- `last_seen_at` diperbarui maksimal sekali per menit agar tidak membebani DB.
- Cookie `Secure=false` karena V1 berjalan di HTTP LAN; batasan ini didokumentasikan.

## 3. Endpoint v1 yang aktif

| Grup | Endpoint |
|---|---|
| Health | `GET /health` (publik) |
| Setup | `GET /setup/status` (publik), `POST /setup` (publik, PIN) |
| Auth | `POST /auth/login` (publik), `GET /auth/session`, `POST /auth/logout`, `POST /auth/password` |
| Mosque | `GET /mosque/profile`, `PATCH /mosque/profile` |
| Prayers | `POST /prayers`, `GET /prayers?date=`, `GET /prayers/month?month=`, `PUT /prayers/{id}`, `DELETE /prayers/{id}` |
| Iqamah | `GET/PUT /iqamah-rules`, `GET/POST /iqamah-overrides`, `DELETE /iqamah-overrides/{id}` |
| Officers | `GET/POST /officers`, `PATCH/DELETE /officers/{id}` |
| Assignments | `GET/POST /assignments`, `PUT/DELETE /assignments/{id}` |
| Friday | `GET/POST /friday-services`, `GET/PUT/DELETE /friday-services/{id}` |
| Announcements | `GET/POST /announcements`, `PUT/DELETE /announcements/{id}` |
| Display | `GET/PUT /display/config` |
| System | `GET /system/status`, `/system/network`, `/system/version`, `/system/qr.png` |
| Audit | `GET /audit-logs?limit=&offset=&type=` |

Catatan: CSV import, backup/restore, dan sync belum aktif (Phase 5). `/system/*` kini memerlukan sesi.

## 4. Hasil pengujian

| Gate | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **86 test, 0 failure** |
| `:app:connectedDebugAndroidTest` | **10 test, 0 failure** (migrasi + repository) |
| `:app:lintDebug` | Lulus — 22 warning, 0 error |
| `:app:assembleDebug` | Lulus — 50 MB (debug) |
| `:app:assembleRelease` | Lulus — 3,1 MB, R8 aktif |
| Runtime debug | Setup + login + session + CSRF + CRUD + audit berhasil |
| Runtime release R8 | Setup + login + bcrypt + CRUD + system status berhasil |

Test auth/keamanan:

- `AuthRoutesTest` (12): login benar/salah, rate limit 429, setup PIN benar/salah, setup ganda 409,
  CSRF 403/200, logout, audit, expiry absolut, idle, ganti password + invalidasi sesi.
- `CrudRoutesTest` (8): profil, jadwal, petugas diarsipkan tidak bisa di-assign, pengumuman,
  display, Jumat, iqamah, 404.
- `PasswordHasherTest`, `TokenGeneratorTest`, `LoginRateLimiterTest`, `IpAllowlistTest`.
- Test Phase 0/1 tetap lulus.

## 5. Bukti runtime

**Debug (port 8080):**

- TV menampilkan PIN setup (contoh `839992`); PIN hanya ada di memori.
- `GET /setup/status` → `{"initialized":false}`.
- `POST /setup` → 201, admin `takmir`, cookie sesi + CSRF.
- `GET /auth/session` → 200; `GET /setup/status` → initialized true.
- PATCH masjid tanpa CSRF → 403; dengan CSRF → 200.
- POST jadwal → 201; GET jadwal → data; audit berisi `LOGIN_SUCCESS`, `MOSQUE_UPDATE`,
  `PRAYER_CREATE`.
- DB: `setup.completed=true`, `setup.pin_hash` kosong, 1 admin, 1 session, 5 audit.
- TV setelah setup: PIN hilang.

![Display setelah setup](assets/phase2-tv.png)

**Release (R8, port 8081):**

- Setup dengan PIN TV berhasil, login 200, login password salah 401.
- Create officer 201 dengan CSRF.
- `GET /system/status` → `databaseHealthy=true`, `setupCompleted=true`, `serverPort=8081`.
- Bcrypt, session, dan routing tetap utuh setelah R8.

## 6. Keputusan dan keterbatasan

- Session/rate limiter disimpan di memori/DB lokal; rate limiter reset saat proses restart
  (disengaja agar masjid tidak terkunci).
- PIN setup berubah jika aplikasi restart sebelum setup selesai; TV menampilkan PIN terbaru.
- Dashboard belum memiliki halaman login/setup; alur saat ini tersedia lewat TV PIN + API.
  Halaman React masuk Phase 4.
- `PATCH /mosque/profile` saat ini memerlukan `name` dan `timezone` (semantik update penuh,
  bukan patch parsial). Dashboard akan mengirim profil lengkap.
- `/system/qr.png` memerlukan sesi; QR pada dashboard akan ditampilkan setelah login di Phase 4.
- Satu peran admin; multi-admin/RBAC di luar V1.
- HTTP LAN tanpa TLS; cookie `Secure=false`. Opsi HTTPS tetap di luar V1.
- Lint 22 warning: 17 versi dependency yang sengaja dipin, sisanya resource/manifest minor.

## 7. Artefak

| Artefak | Lokasi |
|---|---|
| Auth/security | `app/src/main/java/com/alhikmah/smms/server/security/` |
| Password/token | `app/src/main/java/com/alhikmah/smms/security/` |
| Routes | `app/src/main/java/com/alhikmah/smms/server/routes/` |
| API module | `app/src/main/java/com/alhikmah/smms/server/ApiModule.kt` |
| DTO | `app/src/main/java/com/alhikmah/smms/server/dto/` |
| Test | `app/src/test/java/com/alhikmah/smms/server/` |
| Screenshot | `docs/assets/phase2-tv.png` |

## 8. Langkah berikutnya (Phase 3 — TV Display)

1. Hubungkan `DisplayScreen` ke repository + `PrayerTimelineResolver`.
2. Implementasi countdown, rotasi slide, priority overlay, dan Hijriah.
3. Tampilkan petugas/Jumat/pengumuman yang aktif; skip slide tanpa data.
4. Overlay QR/status jaringan dari remote.
5. Instrumented/Compose test untuk DSP-001..010 dan verifikasi 1080p/4K.
