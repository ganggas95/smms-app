# Fitur Pengajian

**Status:** Selesai (SMMS 1.7.0)  
**Database:** Room v9 (31 tabel)  
**Halaman dashboard:** `/pengajian` — **Pengajian & Banner Digital**  
**Endpoint:** `/api/v1/pengajian*`, `/api/v1/system/display`  
**TV:** slide full-screen `PENGAJIAN`, mode fokus pengajian, override audio/fokus shalat/daya

## 1. Konsep

Banner digital menggantikan banner fisik (spanduk/cetak) untuk momen hari besar Islam dan
kegiatan rutin masjid. Takmir mengunggah satu gambar banner per acara; TV menampilkannya
full-screen pada tanggal acara, dan menjadikannya fokus utama selama rentang acara berlangsung.

| Momen | Contoh pemakaian |
|---|---|
| Isra' Mi'raj | banner peringatan + fokus selama kajian malam |
| Maulid Nabi | banner peringatan + fokus selama acara |
| Pengajian/kajian bulanan | banner jadwal pengajian rutin |
| Nuzulul Qur'an, Muharram, hari besar lain | banner sesuai tema acara |

Pengajian tidak terikat pada perhitungan Ramadhan atau jadwal shalat: tanggal dan jam diisi
manual, dan perilaku khusus hanya berlaku pada tanggal serta rentang jam tersebut.

## 2. Data acara

Satu acara terdiri dari:

| Field | Keterangan |
|---|---|
| Judul | nama acara pada daftar dashboard; wajib diisi, maksimal 120 karakter |
| Tanggal | tanggal Masehi acara (satu hari) |
| Waktu mulai | awal rentang acara dan fokus, `HH:mm` |
| Waktu selesai | akhir rentang acara dan fokus, `HH:mm` |
| Mode fokus | bila dicentang, banner menjadi fokus utama pada rentang waktu acara |
| Aktifkan | acara nonaktif disimpan tanpa ditayangkan |
| Banner | satu gambar banner per acara (JPEG/PNG/WebP, maksimal 8 MB) |

Aturan:

- **Waktu selesai harus setelah waktu mulai**; rentang yang sama atau terbalik ditolak saat
  disimpan (pesan `Waktu selesai harus setelah waktu mulai.`).
- Satu acara hanya punya **satu gambar banner**; mengunggah gambar baru menimpa banner lama.
- Slide `PENGAJIAN` tampil dengan gambar banner acara; acara tanpa banner belum dapat ditampilkan
  (TV hanya memakai acara yang file bannernya masih ada).
- Beberapa acara dapat disimpan sekaligus. Bila beberapa acara jatuh pada tanggal yang sama, TV
  memilih satu banner secara tetap: acara yang sedang berjalan dan ber-mode fokus lebih dulu,
  lalu acara yang sedang berjalan paling awal, lalu acara berikutnya pada hari itu.

## 3. Perilaku di TV

### 3.1 Slide `PENGAJIAN` di rotasi

- Pada **tanggal acara**, banner menjadi slide full-screen bertipe `PENGAJIAN` (label
  **Banner Pengajian**) dan ikut rotasi normal seperti slide lain.
- Durasi, urutan, dan aktif/nonaktif slide `PENGAJIAN` diatur di halaman **Tampilan TV** →
  tab **Rotasi Slide**; slide yang dinonaktifkan tidak pernah tampil meski ada acara. Durasi
  bawaan slide adalah 20 detik.
- Banner dirender penuh tanpa teks tambahan (lihat §8).
- Di luar tanggal acara, slide tidak masuk rotasi.

### 3.2 Mode fokus pengajian

Bila acara aktif pada tanggal berjalan, **Mode focus** dicentang, dan waktu sekarang berada di
dalam rentang **waktu mulai–waktu selesai** (mulai inklusif, waktu selesai eksklusif):

- banner menjadi fokus utama layar penuh dan **mengalahkan semua slide rotasi lain**, termasuk
  slide jadwal shalat, petugas, Jumat, dan media;
- banner juga **mengalahkan layar mode fokus shalat**: pra-azan, azan, iqamah, recovery, dan
  rangkaian Jumat — lihat [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md);
- **audio otomatis** pra-azan, azan, iqamah, dan Imsak tidak dipicu selama fokus berlangsung;
- **mode hemat daya malam** tidak mengambil alih layar — lihat [LOW_POWER.md](LOW_POWER.md).

Di luar rentang waktu tersebut, TV kembali ke rotasi normal meski acara masih berjalan pada
tanggal yang sama. Bila mode fokus tidak dicentang, banner hanya tampil sebagai slide biasa
di rotasi.

### 3.3 Override otomatisasi daya sound system

- Selama fokus pengajian, TV **tidak mengirim perintah ON/OFF otomatis** ke relay ESP32
  ([ESP32_SOUND_SWITCH.md](ESP32_SOUND_SWITCH.md)); relay dibiarkan pada kondisi terakhir.
- Bila relay sudah ON sebelum fokus (mis. dipicu sesi shalat), relay **tetap ON**, sehingga sound
  system tetap dapat dipakai untuk pengajian.
- Bila relay OFF sebelum fokus, TV tidak menyalakannya; operator dapat menyalakan manual dari
  halaman **Daya & Sound System** atau sakelar fisik.
- **Konsekuensi:** setelah fokus berakhir, otomatisasi daya kembali berjalan dan dapat memicu ON
  ulang bila sesi shalat masih berjalan pada saat itu. Relay tidak dikembalikan ke kondisi
  sebelum fokus.

## 4. Resolusi banner

Banner harus **beresolusi sama persis** dengan resolusi TV Android yang terdeteksi. Kelipatan
resolusi maupun sekadar rasio 16:9 tidak diterima; banner 4K ditolak pada TV 1080p, bukan
diperkecil diam-diam.

| Aturan | Contoh |
|---|---|
| Cocok persis | TV 1920×1080 → banner 1920×1080 diterima |
| Kelipatan tidak diterima | TV 1920×1080 → banner 3840×2160 ditolak |
| Rasio 16:9 saja tidak cukup | TV 1920×1080 → banner 1600×900 atau 2560×1440 ditolak |

Daftar resolusi umum:

| Resolusi | Sebutan |
|---|---|
| 1280×720 | HD |
| 1920×1080 | Full HD |
| 3840×2160 | 4K UHD |

Batas dan pemrosesan gambar:

- Format: JPEG, PNG, WebP; ukuran unggah maksimal **8 MB**.
- Resolusi sumber maksimal **32 MP**; resolusi TV di atas 3840 piksel sisi terpanjang belum
  didukung untuk banner.
- Orientasi EXIF diperbaiki sebelum pencocokan ukuran, sehingga foto yang diputar tidak salah
  dihitung.
- Hasil disimpan sebagai JPEG kualitas 90; tidak ada pengubahan ukuran (crop/downscale) banner.

Cara TV melaporkan resolusi:

- Saat aplikasi berjalan, TV membaca `resources.displayMetrics` dan menyimpan lebar × tinggi ke
  `app_settings`.
- Dashboard membacanya lewat `GET /api/v1/system/display` dan memakainya untuk memvalidasi
  unggahan banner; halaman Pengajian menampilkan badge **Resolusi TV** dan waktu pelaporan
  terakhir.
- Bila resolusi **belum terdeteksi**, unggah banner dinonaktifkan dan server menolak dengan pesan
  `Resolusi TV belum terdeteksi.`; buka aplikasi SMMS di TV sekali agar resolusi terkirim, lalu
  muat ulang halaman dan ulangi unggah.
- Bila resolusi sudah terdeteksi, unggahan dengan ukuran berbeda ditolak dengan pesan
  `Resolusi gambar W×H tidak sesuai dengan resolusi TV X×Y. Unggah banner X×Y piksel.`

## 5. Alur admin

1. Buka aplikasi SMMS di TV sekali (bila baru dipasang) agar resolusi layar terdeteksi.
2. Buka halaman **Pengajian** di dashboard (grup **Konten**).
3. Isi **Judul acara**, **Tanggal**, **Waktu mulai**, dan **Waktu selesai** pada kartu
   **Tambah acara pengajian**.
4. Centang **Mode focus** bila banner harus menjadi fokus utama selama acara; biarkan kosong bila
   banner cukup tampil di rotasi.
5. Pastikan **Aktifkan** dicentang.
6. Siapkan gambar banner dengan resolusi **sama persis** dengan resolusi TV (lihat §4).
7. Pilih file banner (JPEG/PNG/WebP, maksimal 8 MB), lalu tekan **Tambah acara**. Unggahan
   ditolak bila resolusi tidak cocok atau belum terdeteksi.
8. Untuk acara yang sudah ada, gunakan **Unggah banner**/**Ganti banner**, **Hapus banner**,
   **Edit**, dan **Hapus acara** pada daftar acara.
9. Buka **Tampilan TV** → tab **Rotasi Slide**, pastikan slide **Banner Pengajian** aktif, lalu
   atur durasi dan urutannya.
10. Pada tanggal dan rentang waktu acara, periksa TV: banner tampil full-screen dan menjadi fokus
    bila mode fokus aktif.
11. Setelah acara selesai, nonaktifkan acara atau hapus bila tidak dipakai lagi. Acara lama tidak
    berulang otomatis tahun berikutnya.

## 6. API

Semua endpoint mengikuti sesi admin, CSRF, dan IP allowlist yang sudah ada.

| Method | Path | Fungsi |
|---|---|---|
| GET | `/api/v1/pengajian` | daftar acara (`items`) |
| POST | `/api/v1/pengajian` | tambah acara |
| PUT | `/api/v1/pengajian/{id}` | ubah acara |
| DELETE | `/api/v1/pengajian/{id}` | hapus acara |
| POST | `/api/v1/pengajian/{id}/image` | unggah banner acara (satu file, `file`) |
| DELETE | `/api/v1/pengajian/{id}/image` | hapus banner acara |
| GET | `/api/v1/pengajian/{id}/image` | ambil gambar banner acara |
| GET | `/api/v1/system/display` | resolusi TV yang terdeteksi |

Body acara memakai field `title`, `date`, `startTime`, `endTime`, `focusMode`, dan `isEnabled`.
Gambar diambil lewat `GET /api/v1/pengajian/{id}/image?v=<imageVersion>`.

## 7. Penyimpanan dan backup

- Acara disimpan di tabel Room `pengajian_events` (`event_date` terindeks); banner hanya menyimpan
  `image_version`, bukan path file.
- File banner disimpan di penyimpanan privat TV (`filesDir/pengajian/pengajian-<id>-<versi>.jpg`)
  dan disajikan lewat `GET /api/v1/pengajian/{id}/image`. Versi baru ditulis sebagai file temporer
  lalu di-rename; file versi lama dihapus.
- Backup `.smmsbackup` membawa data acara **dan** file banner, sehingga setelah restore acara
  beserta bannernya kembali tanpa unggah ulang.
- Menghapus acara menghapus bannernya; mengganti banner membuat versi baru.

## 8. Batasan

- Tidak ada pengulangan tahunan otomatis dan tidak ada kalender Hijriah; acara hari besar
  ditambahkan manual setiap tahun.
- Banner tidak memiliki teks overlay: seluruh teks (judul, tanggal, jam) harus menjadi bagian dari
  gambar banner yang diunggah.
- Satu banner per acara; bila beberapa acara berbagi tanggal, hanya satu banner dipilih TV.
- Waktu selesai harus setelah waktu mulai; rentang yang sama atau terbalik ditolak.
- Resolusi banner wajib sama persis dengan resolusi TV; gambar dengan rasio 16:9 saja tidak
  diterima, dan TV harus pernah melaporkan resolusinya.
- Banner ikut backup/restore `.smmsbackup`.
- Fokus pengajian hanya berlaku pada tanggal acara dan di dalam rentang waktu yang diisi; di luar
  itu TV kembali ke rotasi normal.
