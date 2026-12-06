# Audio Penanda, Waktu Tambahan, dan Mode Jumat

**Status:** Selesai (SMMS 1.1.0)  
**Database:** Room v6 / backup schema 6  
**Dashboard:** `/audio`, `/prayers`, `/friday`, `/inspirations`

## 1. Audio penanda azan dan iqamah

- **Penanda azan** memiliki lima slot terpisah: Subuh, Zuhur, Asar, Magrib, Isya. Setiap slot
  dapat memakai file audio sendiri.
- **Penanda iqamah** memakai satu file yang sama untuk semua shalat.
- Marker berbunyi **tepat pada instant azan/iqamah**, sekali, tanpa loop. Durasi mengikuti metadata
  file dengan batas aman 5 menit.
- Marker selalu mengalahkan audio sebelum shalat, audio prioritas global, audio prioritas Jumat, dan video.
- Pada hari Jumat, penanda azan Zuhur tetap berbunyi; penanda iqamah Zuhur tidak diputar karena
  Jumat tidak memakai iqamah.
- Jika file hilang, marker disabled, atau jadwal tidak tersedia, marker dilewati tanpa crash.

Urutan prioritas audio:

```text
Penanda iqamah > Penanda azan > Audio prioritas Jumat > Audio prioritas global > Audio sebelum shalat
```

## 2. Waktu tambahan: Imsak, Terbit, Dhuha

- Disimpan terpisah dari lima shalat pada tabel `auxiliary_times`.
- **Hanya informasi.** Tidak memengaruhi countdown shalat berikutnya, priority azan/iqamah, atau audio.
- Default **nonaktif**; admin mengaktifkan per jenis di halaman **Jadwal Shalat**.
- Baris yang aktif tetapi belum punya waktu untuk hari itu tidak ditampilkan.
- Tampil sebagai strip kecil di bawah lima jadwal shalat: `Imsak 04:08 · Terbit 05:36 · Dhuha 06:05`.
- Sync EQuran sekarang ikut mengambil Imsak, Terbit, dan Dhuha melalui preview/approval yang sama.
- CSV tetap untuk lima shalat; waktu tambahan non-sync diisi manual.

## 2a. Audio prioritas global

- Audio prioritas yang menggantikan audio utama sebelum azan memakai **satu konfigurasi**:
  satu file, satu offset, satu opsi loop, satu toggle aktif.
- Dashboard hanya menampilkan satu form di `/audio`; konfigurasi diterapkan ke semua shalat.
- Backend tetap menyimpan lima baris `audio_priority_events` (satu per shalat) agar kontrak API,
  backup, dan scheduler lama tetap kompatibel. UI selalu menulis kelima baris dengan nilai sama.
- Jika konfigurasi lama berbeda per shalat, form memilih nilai representatif dan menampilkan
  notice; menyimpan akan menyeragamkan semuanya.
- Audio utama tetap diatur per shalat; hanya audio prioritas yang global.

## 3. Mode Jumat

Hari Jumat memakai jadwal **Zuhur** sebagai waktu azan Jumat.

- **Tanpa iqamah** untuk Zuhur Jumat.
- Alur prioritas: `PRE_AZAN` → `AZAN_TIME` → `KHUTBAH JUMAT` → `SHALAT JUMAT` → `RECOVERY`.
- Durasi khutbah dan shalat dapat diatur (default 20 dan 15 menit).
- **Audio prioritas Jumat** opsional: satu file (umumnya tarhim), mulai X menit sebelum azan,
  berhenti tepat saat azan. Dikonfigurasi di tab **Pengaturan Jumat** pada halaman `/friday`;
  audio ini menggantikan audio utama dan audio prioritas global pada Zuhur Jumat.
- Master switch Jumat default aktif; dapat dimatikan untuk kembali ke perilaku iqamah biasa.

## 4. Running text khusus Jumat

- Setiap konten di `/inspirations` memiliki centang **“Hanya tampilkan di hari Jumat”**.
- Konten biasa tetap tampil setiap hari.
- Konten Jumat-saja hanya muncul pada hari Jumat; pada hari Jumat keduanya digabung.
- Filter dilakukan sebelum batas 20 item / 8.000 karakter.

## 5. API

| Method | Path | Fungsi |
|---|---|---|
| GET/PUT | `/api/v1/audio-markers` | 5 penanda azan + 1 penanda iqamah |
| GET | `/api/v1/auxiliary-times/month?month=YYYY-MM` | daftar waktu tambahan |
| POST/PUT/DELETE | `/api/v1/auxiliary-times[/{id}]` | CRUD waktu tambahan |
| GET/PUT | `/api/v1/display/auxiliary-times` | visibilitas di TV |
| GET/PUT | `/api/v1/friday/config` | konfigurasi Jumat |
| GET/PUT | `/api/v1/inspirations` | termasuk `fridayOnly` |

Semua endpoint mengikuti sesi admin, CSRF, dan IP allowlist yang sudah ada.

## 6. Database dan backup

Tabel baru pada v6:

| Tabel | Fungsi |
|---|---|
| `audio_markers` | 5 penanda azan + 1 iqamah |
| `auxiliary_times` | Imsak/Terbit/Dhuha per tanggal |
| `friday_config` | audio prioritas Jumat (tarhim), durasi khutbah/shalat, master switch |
| `friday_inspiration_flags` | penanda konten Jumat-saja |

Backup schema menjadi **6**. Backup v3–v5 tetap dapat direstore; tabel baru dibersihkan lalu
default marker/Friday config dibuat ulang.

## 7. Batasan

- Tidak ada transcode audio; format harus didukung ExoPlayer.
- Marker memakai durasi file; file yang sangat panjang dipotong 5 menit.
- Audio prioritas Jumat bersifat global (satu file untuk semua Jumat), bukan per tanggal.
- Label overlay khutbah/shalat adalah teks bawaan; yang dapat diedit adalah running text Jumat.
