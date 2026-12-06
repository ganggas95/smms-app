# Laporan Phase 4 — Dashboard Web

**Tanggal:** 2026-12-05  
**Status:** Selesai (dashboard operasional; backup/restore tetap Phase 5)  
**Acuan:** [Rencana pengembangan](SMMS_DEVELOPMENT_PLAN.md), [Test plan](TEST_PLAN.md), [Phase 3](PHASE_3_REPORT.md)

## 1. Ruang lingkup

Dashboard yang sebelumnya hanya halaman status sekarang menjadi panel takmir lengkap:

- Setup pertama dengan PIN TV, login/logout, ubah password, sesi cookie + CSRF.
- Ringkasan operasional: jadwal hari ini, shalat berikutnya, status server, QR, sync, pengumuman.
- Data masjid (identitas, alamat, koordinat, timezone, offset Hijriah).
- Jadwal shalat bulanan: lihat, tambah, ubah, hapus lima waktu per hari.
- Iqamah: interval default lima shalat + override per tanggal.
- Petugas: tambah, ubah, arsipkan, cari, kategori imam/muazin/khatib/bilal.
- Penugasan: imam/muazin per shalat untuk tanggal tertentu.
- Jumat: jadwal, tema khutbah, khatib/imam/muazin/bilal.
- Pengumuman: prioritas, periode tayang, aktif/nonaktif, arsip.
- Tampilan TV: aktif/nonaktif, durasi, dan urutan empat slide.
- Sinkronisasi EQuran.id: konfigurasi lokasi, persetujuan sumber, fetch, preview kandidat,
  approve/reject, konfirmasi konflik.
- Sistem & audit: status, jaringan, QR, versi, uptime, audit log dengan filter.
- Akun: informasi admin, logout, ubah password.
- Navigasi responsif 390 px sampai desktop, termasuk menu lipat di mobile.

## 2. Arsitektur dashboard

```text
App (bootstrap setup/session)
  ├── SetupPage / LoginPage
  └── Layout + custom router
        ├── OverviewPage
        ├── MosquePage, PrayersPage, IqamahPage
        ├── OfficersPage, AssignmentsPage
        ├── FridayPage, AnnouncementsPage, DisplayPage
        ├── SyncPage
        ├── SystemPage, BackupPage, AccountPage
        └── lib/api (cookie + CSRF) / useAsyncData / format
```

Keputusan:

- Tidak menambah dependency runtime. Router memakai History API; data fetching memakai hook
  `useAsyncData`; tidak memakai React Router/TanStack Query agar bundle tetap kecil dan
  toolchain tidak berubah.
- Semua mutasi memakai `X-CSRF-Token`; 401 pada halaman terproteksi memicu logout otomatis.
- API tetap satu-satunya jalur data; dashboard tidak menyimpan salinan data masjid.
- Halaman backup sengaja menampilkan status “Phase 5” dan tidak menampilkan tombol palsu.

## 3. Tampilan

Login:

![Login dashboard](assets/phase4-login.png)

Setup pertama dengan PIN TV:

![Setup dashboard](assets/phase4-setup.png)

Ringkasan:

![Ringkasan dashboard](assets/phase4-overview.png)

Jadwal bulanan:

![Jadwal shalat](assets/phase4-prayers.png)

Sinkronisasi + hasil fetch:

![Sinkronisasi](assets/phase4-sync.png)

Petugas, tampilan TV, sistem, dan mobile:

![Petugas](assets/phase4-officers.png)
![Tampilan TV](assets/phase4-display.png)
![Sistem](assets/phase4-system.png)
![Mobile](assets/phase4-mobile.png)

## 4. Verifikasi runtime

Dijalankan dengan Chrome headless terhadap release APK di emulator TV:

| Skenario | Hasil |
|---|---|
| Login akun takmir | Berhasil, cookie + CSRF dipakai untuk mutasi |
| Refresh langsung `/prayers`, `/sync`, `/system` | SPA fallback dan bootstrap sesi berhasil |
| Tambah petugas lewat modal | Berhasil; notifikasi dan baris baru muncul |
| Fetch EQuran dari halaman sync | Berhasil: 0 baru, 0 update, 0 konflik, 2 bulan dari cache |
| Logout | Sesi dihapus, kembali ke halaman login |
| Setup pertama pada instalasi debug bersih | PIN TV diterima, akun dibuat, dashboard langsung terbuka |
| Layout mobile 390×844 | Sidebar menjadi menu, kartu dan form tetap terbaca |
| Jadwal 155 slot Desember | Tampil lengkap, sumber SYNC terlihat |
| Audit log | 334 entri, login dan perubahan data tercatat |

## 5. Gate

| Gate | Hasil |
|---|---|
| `pnpm --dir dashboard-web run typecheck` | Lulus |
| `pnpm --dir dashboard-web run build` | Lulus; JS ~300 KB, CSS ~19 KB |
| `:app:testDebugUnitTest` | **124 test, 0 failure** |
| `:app:connectedDebugAndroidTest` | **21 test, 0 failure** |
| `:app:lintDebug` | Lulus — 25 warning, 0 error |
| `:app:assembleDebug` | 41 MB |
| `:app:assembleRelease` | 3,7 MB, R8 aktif |

Perubahan build: task `copyDashboardAssets` memakai `Sync` agar bundle Vite lama dengan hash
berbeda tidak tertinggal di APK.

## 6. Keterbatasan

- Backup/restore, unduh ZIP, dan restore belum diimplementasikan (Phase 5). Halaman `/backup`
  hanya menampilkan status dan rencana.
- Impor CSV belum memiliki UI; endpoint CSV belum ada (Phase 5).
- Logo masjid diunggah sebagai file gambar dan tampil di kiri nama/alamat pada header TV.
- Threshold priority display belum punya halaman pengaturan; nilai dibaca dari settings.
- Preview sync menampilkan seluruh kandidat dalam satu tabel; untuk 310 baris masih nyaman,
  tetapi virtualization belum diperlukan.
- Test otomatis browser tidak ditambahkan; verifikasi UI memakai Chrome headless + screenshot.
- Dashboard memakai custom router, bukan React Router/TanStack Query seperti rencana awal.
- Release APK masih unsigned di workspace.

## 7. Langkah berikutnya

**Phase 5 — Reliability & data portability**:

- Backup ZIP + manifest/checksum + encryption optional.
- Restore tervalidasi dengan rollback.
- CSV import/export.
- Hardening sesi, rate limit, audit, soak test, dan pemulihan setelah reboot.

## 8. Tambahan: background TV yang dapat diatur

Fitur background global TV ditambahkan setelah dashboard: mode tema, warna solid, atau gambar
unggahan dengan peredup. Detail kontrak dan batasannya ada di
[DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md).

- Endpoint: `GET/PUT /display/background`, `POST/DELETE /display/background/image`,
  `GET /display/background/image`.
- Penyimpanan file privat + versi, tanpa migrasi Room.
- Dashboard `/display` memiliki preview, upload, hapus, dan pengaturan peredup.
- Test bertambah menjadi 124 unit + 21 instrumented.
