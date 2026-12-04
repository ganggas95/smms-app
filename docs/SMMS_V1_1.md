# SMART MOSQUE MANAGEMENT SYSTEM (SMMS)
## Software Requirements Specification, Technical Design & QA Test Specification

**Versi:** 1.1  
**Status:** Draft untuk Engineering  
**Platform:** Android TV  
**Arsitektur:** Standalone Android TV Host / Local-First  
**Timezone awal:** Asia/Makassar (WITA)  
**Target implementasi:** Satu masjid

---

# DOKUMEN 1 — SOFTWARE REQUIREMENTS SPECIFICATION (SRS)

## 1. Pendahuluan

### 1.1 Tujuan

Smart Mosque Management System (SMMS) adalah sistem informasi masjid yang berjalan secara mandiri pada perangkat Android TV.

Sistem menggabungkan fungsi:

- Digital signage untuk informasi masjid.
- Pengelolaan jadwal shalat.
- Pengelolaan petugas shalat.
- Pengelolaan jadwal Jumat.
- Pengumuman masjid.
- Dashboard administrasi berbasis web.
- Sinkronisasi jadwal shalat melalui internet secara opsional.

Seluruh fungsi utama berjalan secara lokal tanpa membutuhkan VPS, cloud backend, atau koneksi internet.

### 1.2 Konsep Sistem

Android TV bertindak sebagai:

1. Perangkat display.
2. Host aplikasi.
3. Embedded HTTP server.
4. Penyimpan database lokal.
5. Pusat pengelolaan data masjid.

Takmir mengelola sistem melalui browser HP atau laptop yang terhubung ke jaringan lokal yang sama.

### 1.3 Ruang Lingkup

Termasuk dalam V1:

- Profil masjid.
- Koordinat geografis.
- Zona waktu.
- Jadwal lima waktu shalat.
- Konfigurasi iqamah.
- Master data petugas.
- Penugasan petugas shalat.
- Jadwal dan petugas Jumat.
- Pengumuman.
- Pengaturan rotasi tampilan.
- Tampilan countdown.
- Dashboard intranet.
- QR Code untuk akses dashboard.
- Database lokal.
- Backup dan restore.
- Sinkronisasi jadwal opsional.
- Monitoring status jaringan dan server.

Tidak termasuk dalam V1:

- Audio azan.
- Kontrol amplifier.
- Absensi QR Code.
- Pembayaran dan donasi.
- Streaming video.
- Multi-masjid.
- SaaS multi-tenant.
- Aplikasi Android khusus untuk admin.
- Sinkronisasi antarperangkat Android TV.

## 2. User Roles

### 2.1 Takmir / Administrator

Administrator dapat:

- Login ke dashboard.
- Mengubah profil masjid.
- Mengatur koordinat.
- Mengatur jadwal shalat.
- Mengelola petugas.
- Membuat penugasan.
- Mengelola pengumuman.
- Mengatur tampilan TV.
- Mengelola backup dan restore.
- Melihat status perangkat dan koneksi.

### 2.2 Pengunjung Masjid

Pengunjung hanya dapat melihat informasi yang ditampilkan oleh Android TV.

Tidak membutuhkan akun.

## 3. Functional Requirements

### FR-001 — Mosque Profile

Sistem harus menyediakan pengaturan:

- Nama masjid.
- Alamat.
- Desa/kelurahan.
- Kecamatan.
- Kabupaten/kota.
- Provinsi.
- Latitude.
- Longitude.
- Zona waktu.
- Logo masjid.
- Kontak masjid.

Zona waktu awal menggunakan `Asia/Makassar`.

### FR-002 — Prayer Schedule

Sistem harus mendukung jadwal:

- Subuh.
- Zuhur.
- Asar.
- Magrib.
- Isya.

Fitur:

- Input jadwal manual.
- Edit jadwal.
- Import jadwal melalui CSV.
- Melihat jadwal harian.
- Melihat jadwal bulanan.
- Validasi duplikasi tanggal dan jenis shalat.
- Riwayat perubahan jadwal.

Setiap perubahan jadwal harus dicatat dalam audit log.

### FR-003 — Iqamah Configuration

Waktu azan dan iqamah merupakan dua data berbeda.

Sistem harus mendukung konfigurasi:

- Interval iqamah setelah azan untuk setiap shalat.
- Jadwal iqamah khusus berdasarkan tanggal jika diperlukan.
- Penyesuaian manual oleh administrator.

Contoh konfigurasi:

| Shalat | Interval Iqamah |
|---|---:|
| Subuh | 20 menit |
| Zuhur | 10 menit |
| Asar | 10 menit |
| Magrib | 5 menit |
| Isya | 10 menit |

Nilai tersebut hanya contoh awal dan dapat diubah oleh takmir.

### FR-004 — Officer Management

Master petugas mencakup:

- Imam.
- Muazin.
- Khatib.
- Bilal.

Data petugas:

- Nama.
- Kategori petugas.
- Nomor kontak (opsional).
- Status aktif.
- Catatan.

Petugas yang tidak aktif tidak boleh digunakan untuk penugasan baru.

### FR-005 — Officer Assignment

Sistem harus mendukung penugasan petugas berdasarkan:

- Tanggal.
- Jenis shalat.
- Imam.
- Muazin.

Sistem harus mencegah penugasan ganda yang tidak disengaja.

Jika terjadi penggantian, riwayat penugasan sebelumnya harus tetap tersimpan.

Jika belum ada penugasan, TV menampilkan:

`Belum ditentukan`

Sistem tidak boleh menampilkan nama petugas dari tanggal sebelumnya sebagai pengganti otomatis.

### FR-006 — Friday Service

Sistem harus mendukung pengaturan kegiatan Jumat:

- Tanggal.
- Khatib.
- Imam.
- Muazin.
- Bilal.
- Tema khutbah.
- Catatan tambahan.

Informasi Jumat hanya tampil pada periode yang dikonfigurasi.

### FR-007 — Announcement Management

Administrator dapat:

- Membuat pengumuman.
- Mengedit pengumuman.
- Menghapus atau mengarsipkan pengumuman.
- Mengatur tanggal mulai.
- Mengatur tanggal berakhir.
- Mengatur prioritas.
- Mengaktifkan atau menonaktifkan pengumuman.

Pengumuman yang melewati tanggal berakhir tidak boleh ditampilkan.

### FR-008 — Android TV Display

Display berjalan fullscreen.

Informasi utama:

- Jam digital.
- Tanggal Hijriah (jika tersedia).
- Tanggal Masehi.
- Jadwal lima waktu shalat.
- Shalat berikutnya.
- Countdown.
- Informasi petugas.
- Informasi Jumat.
- Pengumuman.

Tampilan harus dapat dibaca dari jarak beberapa meter.

### FR-009 — Automatic Display Rotation

Sistem mendukung rotasi otomatis.

Jenis slide:

1. Prayer Dashboard.
2. Informasi Petugas.
3. Informasi Jumat.
4. Pengumuman.

Durasi awal yang disarankan:

| Slide | Durasi |
|---|---:|
| Prayer Dashboard | 30 detik |
| Informasi Petugas | 15 detik |
| Informasi Jumat | 15 detik |
| Pengumuman | 20 detik |

Durasi dapat dikonfigurasi oleh administrator.

### FR-010 — Prayer Priority Display

Sistem memiliki prioritas tampilan berdasarkan kondisi waktu shalat.

Status:

- NORMAL_ROTATION
- PRE_AZAN
- AZAN_TIME
- PRE_IQAMAH
- IQAMAH_TIME
- RECOVERY

Audio azan tidak termasuk ruang lingkup.

Prioritas hanya mengubah tampilan visual.

Setelah periode prioritas selesai, sistem kembali ke rotasi normal.

### FR-011 — Local Web Dashboard

Dashboard dapat diakses melalui browser pada jaringan lokal.

Contoh:

`http://192.168.1.20:8080`

Dashboard harus menyediakan:

- Login.
- Dashboard overview.
- Pengaturan masjid.
- Jadwal shalat.
- Petugas.
- Penugasan.
- Jadwal Jumat.
- Pengumuman.
- Konfigurasi display.
- Backup dan restore.
- Informasi jaringan.
- QR Code akses dashboard.

Dashboard harus responsif untuk HP, tablet, dan laptop.

### FR-012 — QR Code Access

Aplikasi Android harus menghasilkan QR Code berdasarkan alamat IP dan port server aktif.

Jika IP berubah, QR Code harus diperbarui.

### FR-013 — Offline Operation

Seluruh fungsi inti harus berjalan tanpa internet.

Ketika internet terputus:

- Jadwal lokal tetap digunakan.
- Display tetap aktif.
- Dashboard lokal tetap dapat digunakan.
- Countdown tetap berjalan.
- Pengumuman tetap ditampilkan.
- Data tetap dapat diubah.

### FR-014 — Optional Schedule Synchronization

Jika internet tersedia, sistem dapat mengambil jadwal dari sumber eksternal yang telah diverifikasi.

Prioritas data:

1. Data lokal yang disetujui administrator.
2. Data hasil sinkronisasi yang telah divalidasi.
3. Input manual atau import CSV.

Sistem tidak boleh mengganti jadwal lokal secara diam-diam.

Setiap perubahan dari sumber eksternal harus melalui validasi dan kebijakan persetujuan yang dapat dikonfigurasi.

Integrasi SIHAT Kemenag harus diverifikasi terlebih dahulu. Ketersediaan API, autentikasi, dan izin penggunaan tidak boleh diasumsikan.

### FR-015 — Backup and Restore

Administrator dapat:

- Membuat backup.
- Mengunduh file backup.
- Memulihkan database dari backup.
- Melihat tanggal backup terakhir.

Backup harus mencakup data konfigurasi dan operasional yang diperlukan.

Restore harus memvalidasi format, versi, dan integritas file.

### FR-016 — Audit Log

Sistem mencatat aktivitas penting:

- Login.
- Perubahan jadwal.
- Perubahan petugas.
- Perubahan penugasan.
- Perubahan konfigurasi.
- Backup.
- Restore.

Audit log menyimpan waktu, administrator, tindakan, dan ringkasan perubahan.

## 4. Non-Functional Requirements

### NFR-001 — Performance

Target awal:

- Dashboard API P95 kurang dari 500 ms pada LAN normal.
- Dashboard dapat dibuka dalam waktu kurang dari 5 detik pada perangkat yang memadai.
- Perubahan data tampil pada display maksimal 2 detik setelah berhasil disimpan.
- Countdown memiliki akurasi target ±1 detik ketika jam perangkat tervalidasi.

Target harus diverifikasi pada perangkat Android TV yang dipilih.

### NFR-002 — Reliability

- Database tidak boleh rusak akibat penghentian aplikasi normal.
- Perubahan data menggunakan transaksi database.
- Aplikasi harus dapat pulih setelah restart.
- Sistem harus menyediakan backup dan restore.

### NFR-003 — Security

- Dashboard wajib menggunakan autentikasi.
- Password disimpan menggunakan password hashing yang aman.
- Session memiliki masa berlaku.
- API memvalidasi seluruh input.
- Dashboard hanya boleh diakses melalui jaringan yang diizinkan.
- Server tidak boleh diekspos langsung ke internet.
- Proteksi CSRF diterapkan jika menggunakan cookie-based authentication.
- Secret tidak boleh ditulis ke log.

### NFR-004 — Maintainability

Kode harus memiliki pemisahan:

- Presentation.
- Domain.
- Data.
- Server.
- Synchronization.

### NFR-005 — Compatibility

Aplikasi harus diuji pada perangkat Android TV yang benar-benar dipilih.

Kompatibilitas boot receiver, auto-start, background execution, dan kiosk mode tidak boleh diasumsikan universal.

---

# DOKUMEN 2 — TECHNICAL DESIGN DOCUMENT (TDD)

## 1. Architecture Overview

### 1.1 Architecture Decision

SMMS V1 menggunakan:

**Single Android TV Host + Embedded Server + Local Database + Web Dashboard.**

Android TV menjadi pusat seluruh sistem.

Tidak ada backend eksternal.

### 1.2 Logical Architecture

```text
              LOCAL NETWORK
                    |
          +---------+---------+
          |                   |
      Admin Phone         Admin Laptop
          |                   |
          +---------+---------+
                    |
             HTTP / REST API
                    |
       +--------------------------+
       |       ANDROID TV         |
       |                          |
       |  +--------------------+  |
       |  | Embedded Ktor      |  |
       |  | HTTP Server        |  |
       |  +--------------------+  |
       |           |              |
       |  +--------------------+  |
       |  | Application Layer  |  |
       |  +--------------------+  |
       |           |              |
       |  +--------------------+  |
       |  | Room / SQLite      |  |
       |  +--------------------+  |
       |                          |
       |  +--------------------+  |
       |  | Native TV Display  |  |
       |  +--------------------+  |
       +--------------------------+
                    |
              Optional Internet
                    |
             Schedule Provider
```

## 2. Technology Stack

| Layer | Technology |
|---|---|
| Native Application | Kotlin |
| TV Interface | Jetpack Compose for TV |
| Embedded HTTP Server | Ktor |
| Local Database | Room / SQLite |
| Web Dashboard | React |
| Frontend Build | Vite |
| API | REST |
| Background Sync | WorkManager |
| QR Code | Android QR library |
| Local Network | Wi-Fi / Ethernet |

## 3. Application Modules

### 3.1 TV Module

Tanggung jawab:

- Render tampilan fullscreen.
- Menampilkan jadwal shalat.
- Menampilkan countdown.
- Menampilkan informasi petugas.
- Mengatur rotasi slide.
- Menjalankan priority display.

### 3.2 Embedded Server Module

Tanggung jawab:

- Menjalankan HTTP server.
- Menyediakan REST API.
- Menyajikan React static assets.
- Mengelola autentikasi.
- Mengelola endpoint backup dan restore.
- Menyediakan informasi jaringan.

### 3.3 Database Module

Menggunakan Room dan SQLite.

Database hanya memiliki satu sumber kebenaran lokal.

Dashboard dan display mengakses data melalui repository yang sama.

### 3.4 Synchronization Module

Tanggung jawab:

- Memeriksa koneksi internet.
- Mengambil jadwal dari provider yang disetujui.
- Memvalidasi hasil.
- Membandingkan data.
- Meminta persetujuan jika diperlukan.
- Menyimpan data hasil sinkronisasi.

WorkManager digunakan untuk pekerjaan sinkronisasi berkala, bukan untuk menjalankan HTTP server atau countdown per detik.

## 4. Suggested Project Structure

```text
smart-mosque/
|
+-- android-app/
|   |
|   +-- src/main/
|       |
|       +-- java/com/alsyakam/smms/
|       |   |
|       |   +-- tv/
|       |   |   +-- DisplayScreen.kt
|       |   |   +-- PrayerScreen.kt
|       |   |   +-- RotationEngine.kt
|       |   |
|       |   +-- server/
|       |   |   +-- EmbeddedServer.kt
|       |   |   +-- ApiRoutes.kt
|       |   |   +-- DashboardRoutes.kt
|       |   |   +-- NetworkAddressProvider.kt
|       |   |
|       |   +-- database/
|       |   |   +-- AppDatabase.kt
|       |   |   +-- dao/
|       |   |   +-- entity/
|       |   |
|       |   +-- domain/
|       |   |   +-- PrayerEngine.kt
|       |   |   +-- ScheduleEngine.kt
|       |   |   +-- AnnouncementEngine.kt
|       |   |
|       |   +-- repository/
|       |   |
|       |   +-- sync/
|       |   |   +-- ScheduleSyncWorker.kt
|       |   |   +-- ScheduleProvider.kt
|       |   |
|       |   +-- security/
|       |       +-- AdminAuth.kt
|       |
|       +-- assets/dashboard/
|
+-- dashboard-web/
    |
    +-- src/
    |   +-- pages/
    |   +-- components/
    |   +-- services/
    |
    +-- package.json
```

## 5. Database Design

### 5.1 mosques

| Field | Type |
|---|---|
| id | UUID |
| name | TEXT |
| address | TEXT |
| latitude | REAL |
| longitude | REAL |
| timezone | TEXT |
| logo_path | TEXT |
| created_at | INTEGER |
| updated_at | INTEGER |

### 5.2 admins

| Field | Type |
|---|---|
| id | UUID |
| username | TEXT |
| password_hash | TEXT |
| is_active | BOOLEAN |
| created_at | INTEGER |

### 5.3 officers

| Field | Type |
|---|---|
| id | UUID |
| name | TEXT |
| category | TEXT |
| phone | TEXT |
| is_active | BOOLEAN |
| created_at | INTEGER |

### 5.4 prayer_schedules

| Field | Type |
|---|---|
| id | UUID |
| prayer_date | TEXT |
| prayer_name | TEXT |
| prayer_time | TEXT |
| source | TEXT |
| is_approved | BOOLEAN |
| updated_at | INTEGER |

Unique constraint:

`prayer_date + prayer_name`

### 5.5 iqamah_rules

| Field | Type |
|---|---|
| id | UUID |
| prayer_name | TEXT |
| interval_minutes | INTEGER |
| updated_at | INTEGER |

### 5.6 officer_assignments

| Field | Type |
|---|---|
| id | UUID |
| assignment_date | TEXT |
| prayer_name | TEXT |
| imam_id | UUID |
| muazin_id | UUID |
| notes | TEXT |

### 5.7 friday_services

| Field | Type |
|---|---|
| id | UUID |
| service_date | TEXT |
| khutbah_topic | TEXT |
| notes | TEXT |

### 5.8 friday_assignments

| Field | Type |
|---|---|
| id | UUID |
| friday_service_id | UUID |
| officer_id | UUID |
| role | TEXT |

### 5.9 announcements

| Field | Type |
|---|---|
| id | UUID |
| title | TEXT |
| content | TEXT |
| priority | INTEGER |
| start_at | INTEGER |
| end_at | INTEGER |
| is_active | BOOLEAN |

### 5.10 display_configs

| Field | Type |
|---|---|
| id | UUID |
| slide_type | TEXT |
| duration_seconds | INTEGER |
| is_enabled | BOOLEAN |
| display_order | INTEGER |

### 5.11 app_settings

Menyimpan:

- Server port.
- Display configuration.
- Last successful schedule sync.
- Schedule provider configuration.
- Backup metadata.
- Application version.

### 5.12 audit_logs

| Field | Type |
|---|---|
| id | UUID |
| admin_id | UUID |
| action | TEXT |
| entity_type | TEXT |
| entity_id | TEXT |
| change_summary | TEXT |
| created_at | INTEGER |

### 5.13 sync_metadata

Menyimpan:

- Provider.
- Last sync attempt.
- Last successful sync.
- Last imported schedule date.
- Sync status.
- Error message.
- Provider version jika tersedia.

## 6. API Design

Base URL:

`http://{android-tv-ip}:8080/api/v1`

### Authentication

```http
POST /auth/login
POST /auth/logout
GET  /auth/session
```

### Mosque

```http
GET   /mosque/profile
PATCH /mosque/profile
```

### Prayer Schedule

```http
GET  /prayers?date=YYYY-MM-DD
GET  /prayers/month?month=YYYY-MM
PUT  /prayers/:id
POST /prayers/import
```

### Iqamah

```http
GET /iqamah-rules
PUT /iqamah-rules
```

### Officers

```http
GET    /officers
POST   /officers
PATCH  /officers/:id
DELETE /officers/:id
```

### Assignments

```http
GET  /assignments?date=YYYY-MM-DD
POST /assignments
PUT  /assignments/:id
```

### Friday

```http
GET  /friday-services
POST /friday-services
PUT  /friday-services/:id
```

### Announcements

```http
GET    /announcements
POST   /announcements
PUT    /announcements/:id
DELETE /announcements/:id
```

### Display Configuration

```http
GET /display/config
PUT /display/config
```

### Device and Network

```http
GET /system/status
GET /system/network
GET /system/version
```

### Schedule Synchronization

```http
GET  /sync/status
POST /sync/schedules
GET  /sync/preview
POST /sync/approve
```

### Backup

```http
POST /backup
GET  /backup/list
POST /backup/restore
```

Endpoint harus menerapkan autentikasi dan validasi sesuai tingkat akses.

## 7. Embedded Server Design

Ktor dijalankan sebagai embedded server dalam aplikasi Android.

Server memiliki tiga tanggung jawab utama:

1. REST API.
2. Static dashboard hosting.
3. Authentication and session management.

Dashboard React dibuild menggunakan Vite.

Output build ditempatkan dalam assets Android dan disajikan oleh Ktor.

Contoh:

```text
GET /
GET /assets/*
GET /api/v1/*
```

Server menggunakan port awal `8080`, tetapi harus dapat dikonfigurasi jika terjadi konflik.

Server hanya melayani jaringan lokal yang diizinkan.

Jangan membuka port server ke internet secara langsung.

## 8. Display Engine

### 8.1 Normal Rotation

```text
NORMAL_ROTATION
      |
      v
Prayer Dashboard
      |
      v
Officer Information
      |
      v
Friday Information
      |
      v
Announcements
      |
      +------> Repeat
```

Slide yang tidak memiliki data aktif harus dilewati.

### 8.2 Prayer Priority

```text
NORMAL_ROTATION
      |
      v
PRE_AZAN
      |
      v
AZAN_TIME
      |
      v
PRE_IQAMAH
      |
      v
IQAMAH_TIME
      |
      v
RECOVERY
      |
      v
NORMAL_ROTATION
```

Durasi dan ambang waktu harus dapat dikonfigurasi.

Prayer scheduler harus terpisah dari rotation engine.

### 8.3 Countdown

Countdown dihitung dari waktu target absolut.

Formula:

`remaining = eventInstant - trustedNow`

Jangan menggunakan decrement counter sebagai sumber waktu utama.

Aplikasi harus menangani:

- Perubahan jam sistem.
- Perubahan zona waktu.
- Perangkat restart.
- Pergantian tanggal.
- Waktu event yang sudah lewat.

Jika waktu perangkat tidak dapat dipercaya, sistem harus menampilkan status peringatan dan tidak memberikan kesan akurasi palsu.

## 9. Local Network and Dashboard Access

### 9.1 Network Discovery

Aplikasi mendeteksi alamat IPv4 lokal.

Contoh:

`192.168.1.20`

Dashboard dapat diakses melalui:

`http://192.168.1.20:8080`

### 9.2 QR Code

QR Code berisi URL dashboard.

Jika alamat IP berubah, aplikasi memperbarui URL dan QR Code.

### 9.3 Network Changes

Aplikasi harus mendeteksi:

- Wi-Fi terhubung.
- Wi-Fi terputus.
- IP berubah.
- Ethernet terhubung.
- Server tidak dapat diakses.

Ketika jaringan berubah, aplikasi harus memperbarui informasi akses dashboard.

## 10. Security Design

- Password menggunakan Argon2id atau bcrypt dengan parameter yang sesuai.
- Session memiliki expiry.
- Token/session tidak disimpan dalam plaintext yang tidak perlu.
- Android Keystore digunakan untuk material kunci yang sesuai.
- Input API divalidasi.
- Proteksi CSRF digunakan untuk session berbasis cookie.
- Rate limiting login diterapkan.
- Audit log mencatat aktivitas penting.
- Backup dapat dilindungi dengan enkripsi.
- Tidak menyimpan password atau token pada log.
- Tidak membuka server langsung ke internet.

HTTP pada LAN memiliki keterbatasan enkripsi. Untuk lingkungan yang membutuhkan perlindungan lebih tinggi, pertimbangkan HTTPS lokal dengan pengelolaan sertifikat yang tepat.

## 11. Backup and Recovery

Backup harus:

1. Mengambil snapshot database yang konsisten.
2. Menyimpan versi schema.
3. Memvalidasi integritas file.
4. Menyediakan ekspor ke perangkat administrator.
5. Mendukung restore dengan konfirmasi eksplisit.

Restore harus:

- Memvalidasi format.
- Memvalidasi versi.
- Membuat backup sebelum restore.
- Menghindari database setengah terpulihkan.
- Memastikan aplikasi dapat membaca data hasil restore.

## 12. Deployment

### 12.1 Installation

1. Install APK pada Android TV.
2. Berikan izin yang diperlukan.
3. Hubungkan Android TV ke LAN.
4. Jalankan aplikasi.
5. Buat akun administrator awal.
6. Scan QR Code.
7. Login dashboard.
8. Konfigurasi profil dan jadwal masjid.

### 12.2 Hardware Baseline

Spesifikasi perangkat harus ditentukan melalui pengujian.

Rekomendasi awal:

- Android TV dengan versi Android yang masih didukung.
- RAM minimal 2 GB, lebih baik 4 GB.
- Storage internal yang memadai.
- Wi-Fi stabil atau Ethernet.
- Resolusi minimal Full HD.

Jangan memilih perangkat hanya berdasarkan spesifikasi pemasaran. Uji kompatibilitas aplikasi, auto-start, server lifecycle, dan stabilitas jangka panjang.

---

# DOKUMEN 3 — QA TEST SPECIFICATION

## 1. Tujuan Pengujian

Memastikan SMMS:

- Berjalan secara mandiri pada Android TV.
- Dapat dikelola melalui dashboard lokal.
- Tetap berfungsi tanpa internet.
- Menampilkan jadwal secara akurat.
- Menyimpan data dengan aman.
- Pulih setelah restart.
- Menyediakan backup dan restore.

## 2. Test Environment

Perangkat:

- Android TV target.
- Router Wi-Fi.
- Laptop administrator.
- Smartphone administrator.

Software:

- SMMS APK.
- Browser modern.
- Database SQLite.
- Dashboard build.

## 3. Functional Test Cases

### 3.1 Authentication

| ID | Test Case | Expected Result |
|---|---|---|
| AUTH-001 | Login dengan kredensial benar | Login berhasil |
| AUTH-002 | Login dengan password salah | Ditolak |
| AUTH-003 | Session expired | Diminta login kembali |
| AUTH-004 | Login berulang gagal | Rate limit aktif |
| AUTH-005 | Logout | Session berakhir |

### 3.2 Mosque Profile

| ID | Test Case | Expected Result |
|---|---|---|
| MOS-001 | Membuat profil masjid | Data tersimpan |
| MOS-002 | Mengubah koordinat | Data diperbarui |
| MOS-003 | Mengubah timezone | Jadwal menggunakan timezone baru |
| MOS-004 | Input koordinat tidak valid | Validasi gagal |

### 3.3 Prayer Schedule

| ID | Test Case | Expected Result |
|---|---|---|
| PRY-001 | Input jadwal harian | Berhasil |
| PRY-002 | Edit jadwal | Perubahan tampil |
| PRY-003 | Duplikasi tanggal dan shalat | Ditolak |
| PRY-004 | Import CSV valid | Data terimpor |
| PRY-005 | Import CSV invalid | Ditolak dengan pesan kesalahan |
| PRY-006 | Pergantian bulan | Jadwal tanggal berikutnya benar |
| PRY-007 | Data jadwal tidak tersedia | Menampilkan status data belum tersedia |

### 3.4 Iqamah

| ID | Test Case | Expected Result |
|---|---|---|
| IQA-001 | Mengatur interval iqamah | Tersimpan |
| IQA-002 | Mengubah interval Subuh | Hanya aturan Subuh berubah |
| IQA-003 | Override iqamah tanggal tertentu | Aturan khusus digunakan |
| IQA-004 | Interval tidak valid | Ditolak |

### 3.5 Officer Management

| ID | Test Case | Expected Result |
|---|---|---|
| OFF-001 | Tambah petugas | Berhasil |
| OFF-002 | Edit petugas | Berhasil |
| OFF-003 | Nonaktifkan petugas | Status berubah |
| OFF-004 | Assign petugas nonaktif | Ditolak |
| OFF-005 | Penugasan ganda | Konflik terdeteksi |

### 3.6 Friday Service

| ID | Test Case | Expected Result |
|---|---|---|
| FRI-001 | Membuat jadwal Jumat | Berhasil |
| FRI-002 | Mengatur khatib | Tersimpan |
| FRI-003 | Mengatur imam dan bilal | Tersimpan |
| FRI-004 | Jadwal Jumat kedaluwarsa | Tidak tampil |
| FRI-005 | Tidak ada petugas | Menampilkan belum ditentukan |

### 3.7 Announcements

| ID | Test Case | Expected Result |
|---|---|---|
| ANN-001 | Membuat pengumuman | Tersimpan |
| ANN-002 | Pengumuman aktif | Ditampilkan |
| ANN-003 | Pengumuman kedaluwarsa | Tidak ditampilkan |
| ANN-004 | Mengubah prioritas | Urutan diperbarui |
| ANN-005 | Menonaktifkan pengumuman | Tidak ditampilkan |

## 4. Display Engine Tests

| ID | Test Case | Expected Result |
|---|---|---|
| DSP-001 | Aplikasi dibuka | Fullscreen |
| DSP-002 | Rotasi normal | Slide berganti otomatis |
| DSP-003 | Slide tidak memiliki data | Slide dilewati |
| DSP-004 | Countdown aktif | Nilai benar |
| DSP-005 | PRE_AZAN | Tampilan prioritas muncul |
| DSP-006 | AZAN_TIME | Tampilan visual muncul |
| DSP-007 | PRE_IQAMAH | Tampilan prioritas muncul |
| DSP-008 | IQAMAH_TIME | Tampilan prioritas muncul |
| DSP-009 | RECOVERY | Rotasi normal kembali |
| DSP-010 | Perubahan jadwal | Display diperbarui |

## 5. Embedded Server Tests

| ID | Test Case | Expected Result |
|---|---|---|
| SRV-001 | Aplikasi dibuka | Server berjalan |
| SRV-002 | Akses IP dari HP | Dashboard terbuka |
| SRV-003 | Akses API tanpa login | Ditolak untuk endpoint privat |
| SRV-004 | Akses API dengan session valid | Berhasil |
| SRV-005 | Port konflik | Error ditangani |
| SRV-006 | Wi-Fi terputus | Status jaringan berubah |
| SRV-007 | IP berubah | QR Code diperbarui |
| SRV-008 | Server berhenti | Dashboard tidak dapat diakses |
| SRV-009 | Server dimulai kembali | Dashboard dapat diakses |

## 6. Offline Tests

| ID | Test Case | Expected Result |
|---|---|---|
| OFFL-001 | Internet terputus | Display tetap berjalan |
| OFFL-002 | Internet terputus | Dashboard LAN tetap berjalan |
| OFFL-003 | Internet terputus | Data dapat diedit |
| OFFL-004 | Internet kembali | Sync dapat dijalankan |
| OFFL-005 | Sync gagal | Data lokal tidak rusak |
| OFFL-006 | Provider tidak tersedia | Jadwal lokal tetap digunakan |

## 7. Synchronization Tests

| ID | Test Case | Expected Result |
|---|---|---|
| SYN-001 | Sync berhasil | Data tervalidasi |
| SYN-002 | Provider mengirim data invalid | Data ditolak |
| SYN-003 | Jadwal lokal berbeda | Konflik ditampilkan |
| SYN-004 | Admin menolak perubahan | Jadwal lokal tetap |
| SYN-005 | Admin menyetujui perubahan | Jadwal diperbarui |
| SYN-006 | Sync terputus di tengah proses | Database tetap konsisten |
| SYN-007 | Sync berulang | Tidak membuat duplikasi |

## 8. Backup and Restore Tests

| ID | Test Case | Expected Result |
|---|---|---|
| BAK-001 | Membuat backup | File berhasil dibuat |
| BAK-002 | Download backup | File diterima |
| BAK-003 | Restore backup valid | Data pulih |
| BAK-004 | Restore file rusak | Ditolak |
| BAK-005 | Restore versi tidak didukung | Ditolak dengan pesan |
| BAK-006 | Restore gagal | Database sebelumnya tetap aman |

## 9. Android Device Tests

| ID | Test Case | Expected Result |
|---|---|---|
| AND-001 | Instalasi APK | Berhasil |
| AND-002 | Android TV restart | Perilaku auto-start sesuai kemampuan perangkat |
| AND-003 | Aplikasi dihentikan sistem | Recovery dapat dilakukan |
| AND-004 | Listrik mati mendadak | Database tetap konsisten |
| AND-005 | Remote TV digunakan | Navigasi tidak mengganggu display |
| AND-006 | Resolusi Full HD | Layout benar |
| AND-007 | Resolusi 4K | Layout benar |
| AND-008 | Aplikasi berjalan lama | Tidak mengalami memory leak kritis |

## 10. Security Tests

| ID | Test Case | Expected Result |
|---|---|---|
| SEC-001 | Login brute force | Rate limit bekerja |
| SEC-002 | SQL injection input | Tidak berhasil |
| SEC-003 | XSS pada pengumuman | Konten disanitasi |
| SEC-004 | CSRF pada session cookie | Request berbahaya ditolak |
| SEC-005 | Session kedaluwarsa | Akses ditolak |
| SEC-006 | Backup berisi data | File terlindungi sesuai kebijakan |
| SEC-007 | Port diakses dari jaringan tidak diizinkan | Akses ditolak |

## 11. Performance and Stability

Target pengujian awal:

| Metric | Target |
|---|---|
| API P95 LAN | < 500 ms |
| Dashboard load | < 5 detik |
| Display update setelah save | < 2 detik |
| Countdown accuracy | ±1 detik pada clock tervalidasi |
| Long-run test | 168 jam |
| Recovery setelah restart | Berhasil |
| Database integrity | Lulus pemeriksaan |

Angka di atas adalah target engineering yang harus divalidasi pada hardware final.

## 12. User Acceptance Testing

UAT dilakukan bersama pengurus masjid.

Checklist:

- Profil masjid benar.
- Koordinat benar.
- Zona waktu benar.
- Jadwal shalat benar.
- Interval iqamah sesuai keputusan takmir.
- Petugas sesuai jadwal.
- Informasi Jumat benar.
- Pengumuman tampil sesuai periode.
- Countdown benar.
- Dashboard dapat diakses melalui QR Code.
- Sistem tetap berfungsi tanpa internet.
- Backup dan restore berhasil.

## 13. Definition of Done

SMMS V1.1 dapat dinyatakan siap digunakan jika:

1. Semua test case kritis lulus.
2. Aplikasi berjalan pada Android TV target.
3. Embedded server dapat diakses melalui LAN.
4. Dashboard dapat digunakan melalui browser.
5. Data tersimpan pada SQLite.
6. Display tetap berfungsi tanpa internet.
7. Sinkronisasi opsional tidak merusak data lokal.
8. Backup dan restore teruji.
9. Countdown dan jadwal telah diverifikasi.
10. Pengujian stabilitas 168 jam lulus.
11. UAT disetujui pengurus masjid.

---

# OPEN DECISIONS — HAL YANG PERLU DIPUTUSKAN SEBELUM IMPLEMENTASI

Beberapa keputusan berikut belum boleh dianggap final:

1. Merek dan model Android TV.
2. Versi Android minimum.
3. RAM dan storage minimum.
4. Router yang digunakan.
5. Metode autentikasi dashboard.
6. Kebijakan auto-start setelah reboot.
7. Jadwal sinkronisasi eksternal.
8. Sumber resmi jadwal shalat dan akses API.
9. Metode penanganan konflik jadwal lokal dan eksternal.
10. Kebijakan backup otomatis.
11. Durasi priority display.
12. Kebijakan screen blanking untuk mencegah burn-in.

---

# IMPLEMENTATION ROADMAP

## Phase 1 — Foundation

- Setup Android project.
- Setup Kotlin dan Compose for TV.
- Setup Room database.
- Setup embedded Ktor server.
- Setup React dashboard.
- Implementasi local network discovery.

## Phase 2 — Core Management

- Mosque profile.
- Prayer schedule.
- Iqamah configuration.
- Officer management.
- Officer assignment.
- Friday service.
- Announcement management.

## Phase 3 — TV Display

- Prayer dashboard.
- Countdown.
- Automatic rotation.
- Prayer priority engine.
- Friday information.
- Announcement display.

## Phase 4 — Dashboard Integration

- Authentication.
- REST API.
- Dashboard pages.
- QR Code.
- Network status.

## Phase 5 — Reliability

- Offline operation.
- Backup and restore.
- Schedule synchronization.
- Database migration.
- Recovery handling.

## Phase 6 — Testing and Release

- Functional testing.
- Security testing.
- Hardware compatibility.
- Long-run testing.
- Mosque UAT.
- APK release.

---

**Dokumen:** SMMS V1.1  
**Arsitektur:** Single Android TV Host  
**Operating Model:** Local-First / Offline-First  
**Backend:** Embedded Ktor Server  
**Database:** Room / SQLite  
**Dashboard:** React + Vite  
**External Internet:** Optional  
**Deployment:** Single Android APK