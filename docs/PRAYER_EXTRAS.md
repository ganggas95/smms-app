# Audio Penanda, Waktu Tambahan, dan Mode Jumat

**Status:** Selesai (SMMS 1.1.0)  
**Database:** Room v8 / backup schema 8 (playlist audio pre-azan menambah tabel `audio_playlist_tracks`)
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
Penanda iqamah > Penanda azan > Audio hitung mundur Imsak (Ramadhan) > Audio prioritas Jumat (tarhim)
> Audio utama Jumat > Audio prioritas global > Audio utama
```

## 2. Waktu tambahan: Imsak, Terbit, Dhuha

- Disimpan terpisah dari lima shalat pada tabel `auxiliary_times`.
- **Hanya informasi.** Tidak memengaruhi countdown shalat berikutnya, priority azan/iqamah, atau audio.
  Pengecualian: fitur Ramadhan dapat memakai waktu Imsak untuk audio hitung mundur (lihat
  [RAMADHAN.md](RAMADHAN.md)); jadwal shalat dan priority tetap tidak berubah.
- Default **nonaktif**; admin mengaktifkan per jenis di halaman **Jadwal Shalat**.
- Baris yang aktif tetapi belum punya waktu untuk hari itu tidak ditampilkan.
- Tampil sebagai strip kecil di bawah lima jadwal shalat: `Imsak 04:08 · Terbit 05:36 · Dhuha 06:05`.
- Sync EQuran sekarang ikut mengambil Imsak, Terbit, dan Dhuha melalui preview/approval yang sama.
- CSV tetap untuk lima shalat; waktu tambahan non-sync diisi manual.

## 2a. Audio prioritas global

- Audio prioritas yang menggantikan audio utama sebelum azan memakai **satu konfigurasi**:
  satu atau beberapa file, satu offset, satu opsi loop, satu toggle aktif.
- Jika lebih dari satu file dipilih, urutannya diacak dan file berikutnya diputar otomatis
  sampai azan; opsi loop mengulang playlist sampai azan.
- Dashboard hanya menampilkan satu form di `/audio`; konfigurasi diterapkan ke semua shalat.
- Backend tetap menyimpan lima baris `audio_priority_events` (satu per shalat) agar kontrak API,
  backup, dan scheduler lama tetap kompatibel. UI selalu menulis kelima baris dengan nilai sama.
- Jika konfigurasi lama berbeda per shalat, form memilih nilai representatif dan menampilkan
  notice; menyimpan akan menyeragamkan semuanya.
- Audio utama tetap diatur per shalat; hanya audio prioritas yang global.

## 2b. Wording mode fokus semua state priority

- Tujuh state priority (`PRE_AZAN`, `AZAN_TIME`, `PRE_IQAMAH`, `IQAMAH_TIME`, `RECOVERY`,
  `FRIDAY_KHUTBAH`, `FRIDAY_SHALAT`) memakai kartu fokus penuh dengan warna tema aktif dan latar
  solid. Header, banner, dan bar jadwal tidak tampil selama fokus.
- Judul, isi/pesan, sumber kutipan, dan ikon mode senyap per state dapat diubah dari tab
  **Countdown** di dashboard `/display`.
- Placeholder yang tersedia: `{shalat}`, `{jam}`, `{masjid}`, `{hijriah}`.
- `RECOVERY` Jumat memakai copy recovery dengan `{shalat}` = `Jumat`; khutbah/shalat Jumat memakai
  copy khusus Jumat.

Detail desain, API, dan batasan ada di [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md).

## 2c. Pratinjau audio di TV atau perangkat

- Di tab **Daftar & Unggah Audio**, setiap file punya checkbox **Putar di TV**.
- Jika tidak dicentang, tombol Putar memutar audio di browser/perangkat pengguna.
- Jika dicentang, tombol Putar mengirim audio ke Android TV.
- Hanya satu audio yang diputar; preview TV ditolak saat audio terjadwal aktif.
- Detail ada di [AUDIO_PREVIEW.md](AUDIO_PREVIEW.md).

## 3. Mode Jumat

Hari Jumat memakai jadwal **Zuhur** sebagai waktu azan Jumat.

- **Tanpa iqamah** untuk Zuhur Jumat.
- Alur prioritas: `PRE_AZAN` → `AZAN_TIME` → `FRIDAY_KHUTBAH` → `FRIDAY_SHALAT`.
- Tidak ada `RECOVERY` Jumat; setelah durasi shalat kembali ke rotasi normal.
- Durasi dapat diatur di tab **Pengaturan Jumat** `/friday`:
  - Pre-Azan 30–60 detik (default 60);
  - Azan 5–30 menit (default 15; satu slide untuk azan pertama + ba’diah + azan kedua);
  - Khutbah 15–20 menit (default 20);
  - Shalat Jumat 5–10 menit (default 10).
- Nama petugas tampil otomatis di kartu fokus:
  - Pre-Azan/Azan → Muazin;
  - Khutbah → Khatib;
  - Shalat Jumat → Imam.
- **Audio utama Jumat** opsional: satu atau beberapa file (mis. Qur'an/tilawah), mulai X menit
  sebelum azan; beberapa file diputar acak dan berlanjut otomatis.
  Audio ini diputar lebih awal dan berhenti saat window audio prioritas dimulai.
- **Audio prioritas Jumat (tarhim)** opsional: satu atau beberapa file, mulai Y menit sebelum azan,
  menggantikan audio utama, dan berhenti tepat saat azan. Beberapa file diputar acak dan berlanjut
  otomatis; loop mengulang playlist sampai azan. Jika keduanya aktif, X harus lebih besar dari Y.
- Keduanya dikonfigurasi di tab **Pengaturan Jumat** pada halaman `/friday`. Audio utama disimpan
  di `app_settings` (`friday.main_audio.*`); audio prioritas tetap di `friday_config.audio*`.
  Jika salah satu audio Jumat aktif, audio global Zuhur ditekan agar tidak bentrok.
- Master switch Jumat default aktif; dapat dimatikan untuk kembali ke perilaku iqamah biasa.
- Latar full-screen fokus dapat memakai gambar unggahan dengan opacity 0–100; opacity panel tengah juga 0–100 (default solid).
  Lihat [DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md).

## 4. Running text khusus Jumat

- Setiap konten di `/inspirations` memiliki centang **“Hanya tampilkan di hari Jumat”**.
- Konten biasa tetap tampil setiap hari.
- Konten Jumat-saja hanya muncul pada hari Jumat; pada hari Jumat keduanya digabung.
- TV menampilkan **3 konten acak per hari** dari data aktif, bukan seluruh database.
- Bila ketiga kategori tersedia, dipilih satu dari masing-masing kategori (Mutiara, Hadis, Qur'an)
  lalu sisa slot diisi acak; jika kategori tidak lengkap, tetap diisi dari data yang ada.
- Pilihan stabil sepanjang hari (seed tanggal) dan berubah saat tanggal berganti.
- Batas tampilan teks tetap 8.000 karakter.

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

Tabel baru pada v6/v8:

| Tabel | Fungsi |
|---|---|
| `audio_playlist_tracks` | playlist audio utama, prioritas global, audio utama Jumat, dan tarhim |
| `audio_markers` | 5 penanda azan + 1 iqamah |
| `auxiliary_times` | Imsak/Terbit/Dhuha per tanggal |
| `friday_config` | audio prioritas Jumat (tarhim), durasi khutbah/shalat, master switch |
| `friday_inspiration_flags` | penanda konten Jumat-saja |

Backup schema menjadi **8**. Backup v3–v7 tetap dapat direstore; tabel baru dibersihkan lalu
default marker/Friday config dibuat ulang.

## 7. Batasan

- Tidak ada transcode audio; format harus didukung ExoPlayer.
- Marker memakai durasi file; file yang sangat panjang dipotong 5 menit.
- Audio prioritas Jumat bersifat global (satu playlist untuk semua Jumat), bukan per tanggal.
- Urutan acak stabil per window; aplikasi yang restart di tengah window memulai playlist dari awal.
- Marker azan/iqamah dan audio Imsak tetap satu file karena bersifat satu momen.
- Label overlay khutbah/shalat adalah teks bawaan; yang dapat diedit adalah running text Jumat.
