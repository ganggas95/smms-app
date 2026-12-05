# Laporan Phase 5 — Reliability, Backup, dan CSV

**Tanggal:** 2026-12-05  
**Status:** Selesai  
**Acuan:** [Rencana pengembangan](SMMS_DEVELOPMENT_PLAN.md), [Test plan](TEST_PLAN.md)

## 1. Ruang lingkup

- Backup ZIP `.smmsbackup` berisi manifest, database SQLite, dan file background TV.
- Enkripsi AES-GCM opsional dengan passphrase; tanpa passphrase menghasilkan ZIP biasa.
- Restore tervalidasi: format, versi skema, checksum, integritas SQLite, foreign key check.
- Safety backup otomatis sebelum restore; retensi 10 backup terbaru.
- Restore menyalin seluruh tabel operasional, menghapus sesi agar login ulang, dan mengembalikan
  file background.
- CSV import/export jadwal shalat: header tetap, batas 2 MB/1000 baris, dry-run, all-or-nothing.
- Audit baru: `BACKUP_CREATE`, `BACKUP_RESTORE`, `PRAYER_CSV_IMPORT`.
- Boot/recovery tetap memakai `BootReceiver` + foreground service `START_STICKY`.

## 2. Backup

Format:

```text
smms-YYYYMMDD-HHmmss[-enc]-xxxxxx.smmsbackup
```

Isi ZIP:

```text
manifest.json
database.db
files/display/background-<version>.jpg   (jika ada)
```

Manifest memuat format/versi, versi skema, versi aplikasi, waktu, daftar tabel, ukuran, dan
SHA-256 setiap entri.

Proses:

1. `VACUUM INTO` membuat snapshot database yang konsisten.
2. File background dan database dimasukkan ke ZIP.
3. ZIP dapat dienkripsi PBKDF2-SHA256 + AES-GCM.
4. File ditulis atomik, metadata `backup.last_created_at` diperbarui, audit dicatat.
5. Hanya 10 backup terbaru disimpan.

Endpoint:

| Method | Path | Fungsi |
|---|---|---|
| POST | `/api/v1/backup` | Buat backup; body `{passphrase?}` |
| GET | `/api/v1/backup/list` | Daftar backup |
| GET | `/api/v1/backup/download/{name}` | Unduh file |
| POST | `/api/v1/backup/restore` | Upload multipart `file` + `passphrase` |

![Backup dashboard](assets/phase5-backup.png)

## 3. Restore

Urutan:

1. Batas ukuran file 64 MB; dekripsi bila perlu.
2. Ekstraksi ke staging dengan proteksi path traversal dan batas total 64 MB.
3. Validasi manifest, versi skema 3, checksum, `PRAGMA user_version`, dan `PRAGMA integrity_check`.
4. Buat safety backup.
5. `DatabaseGate.exclusive` + `ATTACH` database backup, salin 16 tabel data dalam satu transaksi.
6. `PRAGMA foreign_key_check`; jika gagal, transaksi rollback.
7. Hapus semua sesi dashboard; salin file background.
8. Audit `BACKUP_RESTORE`; respons berhasil.

Restore selalu memaksa login ulang. File backup terenkripsi yang salah passphrase ditolak
tanpa mengubah database.

## 4. CSV

Parser `CsvPrayerParser`:

- Header `prayer_date,prayer_name,prayer_time`.
- Tanggal `YYYY-MM-DD`, waktu `HH:mm`, nama shalat dikenal.
- Maksimal 1000 baris, ukuran request 2 MB, duplikat tanggal+shalat ditolak.
- Semua error dilaporkan dengan nomor baris.
- Dry-run menampilkan preview; apply memakai satu transaksi Room.
- Baris yang sudah ada pada tanggal+shalat yang sama diganti dengan sumber CSV.
- Audit `PRAYER_CSV_IMPORT`.

Endpoint:

```text
POST /api/v1/prayers/import       {"csv":"...","dryRun":true}
GET  /api/v1/prayers/export.csv?month=YYYY-MM
```

![CSV import](assets/phase5-csv.png)

## 5. Boot/recovery dan audit

- `BootReceiver` tetap memulai server setelah boot; OEM dapat membatasi start background.
- `WebServerService` memakai `START_STICKY`; server harus tetap berjalan selama TV hidup.
- Setelah restore, sesi dihapus sehingga dashboard kembali ke login.
- Audit baru tidak menyimpan passphrase, isi CSV, atau isi file backup.

## 6. Verifikasi runtime

- Backup nyata: ZIP 1,4 MB berisi `manifest.json`, `database.db`, dan background JPEG.
- Backup terenkripsi memiliki header `SMMSBK1` dan tidak dapat dibaca sebagai ZIP.
- Download backup melalui endpoint berhasil.
- CSV import 2 baris berhasil; export mengembalikan attachment `text/csv`.
- Restore backup: **16 tabel**, **1 file background**, sesi lama menjadi HTTP 401, data hasil import
  kembali hilang, login baru berhasil.
- `backup.last_created_at` tampil di halaman Backup dan System.

## 7. Gate

| Gate | Hasil |
|---|---|
| `pnpm typecheck` / `build` | Lulus |
| Unit test | **136 test, 0 failure** |
| Instrumented test | **25 test, 0 failure** |
| Lint | 29 warning, **0 error** |
| Debug / Release | 41 MB / 3,7 MB; R8 lulus |

Test baru:

- `CsvPrayerParserTest` (4).
- `PrayerCsvRoutesTest` (3).
- `BackupRoutesTest` (3).
- `BackupServiceImplTest` (4 instrumented): round-trip, enkripsi/passphrase, arsip rusak,
  daftar terenkripsi.
- CSV upsert atomik diuji lewat route/fake dan implementasi Room.

## 8. Keterbatasan

- Belum ada backup otomatis terjadwal; backup dilakukan manual dari dashboard.
- Retensi tetap 10 file, belum dapat dikonfigurasi.
- Restore hanya menerima skema versi 3; backup versi lama belum dimigrasikan.
- Belum ada backup cloud/offsite; file harus diunduh dan disimpan di luar perangkat.
- CSV memakai header tetap; belum ada pemetaan kolom kustom.
- Boot/recovery bergantung pada kebijakan OEM Android TV; tidak ada watchdog proses terpisah.
- Soak test otomatis jangka panjang belum dijalankan; runtime smoke dan test instrumented tersedia.
- Release APK masih unsigned di workspace.

## 9. Langkah berikutnya

Tidak ada fase roadmap tersisa. Kandidat peningkatan berikutnya: backup terjadwal, rotasi
retensi, verifikasi restore berkala, dan pemetaan CSV lanjutan.
