# Background Tampilan TV

**Status:** Selesai  
**Sejak:** 2026-12-05  
**Halaman dashboard:** `/display`  
**Endpoint:** `/api/v1/display/background*`

## 1. Ringkasan

Takmir dapat mengatur latar belakang layar TV tanpa rebuild APK:

| Mode | Perilaku |
|---|---|
| `THEME` | Gradient gelap bawaan; tampilan lama dipertahankan |
| `COLOR` | Warna solid pilihan, dengan peredup |
| `IMAGE` | Foto yang diunggah, dipotong tengah (cover), dengan peredup |

Background berlaku **global** di belakang semua slide normal. Semua layar fokus priority
(menjelang azan, waktu azan, menjelang iqamah, waktu iqamah, recovery, khutbah Jumat, dan shalat
Jumat) memakai latar solid warna tema dan tidak memakai background global. Header, chip mode,
banner, dan bar jadwal juga tidak dirender selama fokus; overlay QR/status tetap tersedia.

## 2. Batas dan pemrosesan gambar

- Format: JPEG, PNG, WebP.
- Ukuran upload maksimum: **8 MB**.
- Resolusi sumber maksimum: **32 MP**.
- Hasil disimpan sebagai JPEG kualitas 86, sisi terpanjang maksimum **3840 px**.
- Orientasi EXIF diperbaiki; foto portrait tidak tampil miring.
- Crop otomatis tengah; belum ada pemilihan fokus manual.
- Peredup 0–80% (default 40%). Peredup diterapkan pada mode gambar/warna; mode tema mempertahankan gradient asli.
- Gambar tidak dikirim ke internet; file dibaca dari penyimpanan privat TV.

## 3. Alur dashboard

1. Buka **Tampilan TV**.
2. Pilih **Tema bawaan**, **Warna solid**, atau **Gambar**.
3. Untuk gambar: pilih file, tekan **Unggah gambar**, lalu **Simpan latar**.
4. Untuk warna: pilih warna/kode hex dan atur peredup, lalu **Simpan latar**.
5. Preview 16:9 menunjukkan hasil perkiraan; TV berubah dalam < 2 detik.

Upload hanya menyimpan file. Mode `IMAGE` baru aktif setelah **Simpan latar** ditekan.
Tombol **Hapus** menghapus gambar dan mengembalikan TV ke tema bawaan.

![Dashboard background](assets/background-dashboard.png)

## 4. Tampilan TV

Gambar:

![TV image background](assets/background-tv-image.png)

Warna solid:

![TV color background](assets/background-tv-color.png)

## 4b. Background Full-Screen Mode Fokus

Layar fokus Pre-Azan, Azan, Khutbah, dan Shalat Jumat memakai background terpisah dari latar global.

- Default: solid `theme.backgroundTop`.
- Tab **Latar Fokus** di `/display` dapat mengunggah JPEG/PNG/WebP maksimal 8 MB.
- Gambar diperkecil/di-crop otomatis dan disimpan di `files/display/focus-background-*.jpg`.
- Slider opacity gambar 0–100 (default 40); 0 = solid, 100 = gambar penuh.
- Slider opacity panel tengah 0–100 (default 100); 100 = kartu solid, 0 = background tembus ke area kartu.
- Kartu ornamen memakai warna tema; opacity panel diatur terpisah dari opacity gambar.
- Hapus gambar → kembali solid.
- Gambar dan setting ikut backup `.smmsbackup` (`files/display` + `app_settings`).
- Tombol **Tes di TV** di tab Latar Fokus menampilkan sampel 10 detik memakai opacity saat itu.
- API:
  - `POST /api/v1/display/focus-preview`
  - `GET/PUT /api/v1/display/focus-background`
  - `POST/DELETE /api/v1/display/focus-background/image`
  - `GET /api/v1/display/focus-background/image`

## 5. API

Semua endpoint memerlukan sesi admin dan mengikuti IP allowlist. Mutasi memerlukan CSRF.

### Baca konfigurasi

```http
GET /api/v1/display/background
```

```json
{
  "mode": "IMAGE",
  "color": "#06131A",
  "dimPercent": 40,
  "imageVersion": 1796430610366,
  "imageUrl": "/api/v1/display/background/image?v=1796430610366"
}
```

`imageUrl` tidak ada jika belum ada file.

### Simpan mode/warna/dim

```http
PUT /api/v1/display/background
Content-Type: application/json

{"mode":"COLOR","color":"#2A1B3D","dimPercent":20}
```

Mode `IMAGE` tanpa file akan ditolak `400`.

### Upload gambar

```http
POST /api/v1/display/background/image
Content-Type: multipart/form-data
field: file
```

Respons memuat `imageVersion` dan `imageUrl`; mode tidak otomatis berubah.

### Hapus gambar

```http
DELETE /api/v1/display/background/image
```

Mengembalikan konfigurasi dengan mode `THEME`.

### Ambil gambar

```http
GET /api/v1/display/background/image?v=<version>
```

JPEG privat, `Cache-Control: public, max-age=31536000, immutable`, ETag versi.

## 6. Penyimpanan dan audit

- Konfigurasi disimpan di `app_settings`:
  - `display.background.mode`
  - `display.background.color`
  - `display.background.dim_percent`
  - `display.background.image_version`
- File: `filesDir/display/background-<version>.jpg`.
- Versi baru ditulis sebagai file temporer lalu di-rename; file lama dihapus setelah setting berhasil.
- Audit: `DISPLAY_BACKGROUND_UPDATE`, `DISPLAY_BACKGROUND_IMAGE_UPLOAD`,
  `DISPLAY_BACKGROUND_IMAGE_DELETE`.
- Tidak ada izin storage Android baru.

## 7. Fallback dan error

| Kondisi | Hasil |
|---|---|
| File gambar hilang/rusak | TV kembali ke gradient tema |
| Mode IMAGE tanpa file | API 400; data lama dibaca sebagai THEME |
| Upload > 8 MB | HTTP 413 |
| Format/isi bukan gambar | HTTP 400 |
| Warna tidak `#RRGGBB` | HTTP 400 |
| Dim di luar 0–80 | HTTP 400 |
| Dua upload bersamaan | Mutex; hanya satu versi aktif |
| Disk penuh | Error storage; file lama dipertahankan |

## 8. Pengujian

- `DisplayBackgroundTest` (4 unit): default, parsing mode, validasi warna, batas ukuran/dim.
- `DisplayBackgroundRoutesTest` (5 unit): GET/PUT, CSRF, upload/delete, 404 gambar.
- `DisplayBackgroundRepositoryTest` (6 instrumented): simpan warna, upload/hapus,
  downscale, file rusak, oversize, file hilang → fallback.
- Runtime: upload PNG 1920×1080 → tersimpan 1920×1080 JPEG 19 KB; TV menampilkan gambar;
  hapus → kembali ke tema.
- Total saat ini: **156 unit test**, **27 instrumented test**, lint 0 error (setelah Phase 6
  dan tema tampilan).

## 9. Catatan backup

File background dan setting terkait sudah ikut backup `.smmsbackup` Phase 5. Saat restore,
file background dipulihkan bersama database; jika file hilang, TV kembali ke tema.
