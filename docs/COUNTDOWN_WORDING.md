# Mode Fokus Priority (Azan, Iqamah, Khutbah, Shalat Jumat)

**Status:** Pre-release 1.4.0-pre<br>
**Sejak:** 2026-12-11<br>
**Halaman dashboard:** `/display` → tab **Countdown**<br>
**Endpoint:** `/api/v1/display/countdown-wording`

## 1. Ringkasan

Semua state priority TV memakai satu desain **mode fokus full-screen**:

- latar solid dari tema aktif, dengan opsi gambar fokus unggahan + opacity;
- kartu ornamen dengan border tebal;
- countdown besar `-MM:SS` (tanda minus dekoratif);
- pembatas ornamen;
- judul, isi/pesan, dan sumber kutipan opsional;
- dua ikon mode senyap bila diaktifkan.

Header, chip mode, banner, bar jadwal, ticker, dan running text **tidak dirender** selama mode
fokus. Overlay QR/status dari remote tetap dapat dibuka.

Wording setiap state dapat diubah dari dashboard tanpa rebuild APK.

![Countdown azan](assets/countdown-azan.png)

![Countdown iqamah](assets/countdown-iqamah.png)

![Mode fokus khutbah Jumat](assets/mode-fokus-khutbah.png)

![Mode fokus shalat Jumat](assets/mode-fokus-shalat-jumat.png)

## 2. State yang Memakai Layar Ini

| State | Copy | Target `{jam}` | Angka countdown |
|---|---|---|---|
| `PRE_AZAN` | `preAzan` | `windowEnd` (waktu azan) | Menuju azan |
| `AZAN_TIME` | `azan` | `windowStart` (azan) | Sisa jendela azan |
| `PRE_IQAMAH` | `preIqamah` | `windowEnd` (waktu iqamah) | Menuju iqamah |
| `IQAMAH_TIME` | `iqamah` | `windowStart` (iqamah) | Sisa jendela iqamah |
| `RECOVERY` | `recovery` | `windowStart` | Sisa jendela shalat/recovery |
| `FRIDAY_KHUTBAH` | `fridayKhutbah` | `windowStart` (mulai khutbah) | Sisa khutbah |
| `FRIDAY_SHALAT` | `fridayShalat` | `windowStart` (mulai shalat) | Sisa shalat Jumat |

- Pada hari Jumat, `{shalat}` menjadi `Jumat` untuk `PRE_AZAN`, `AZAN_TIME`, dan `RECOVERY`;
  `PRE_IQAMAH`/`IQAMAH_TIME` tidak aktif.
- `RECOVERY` Jumat memakai copy `recovery`, sehingga judul default `Shalat Jumat Berjamaah`.
- `FRIDAY_KHUTBAH` dan `FRIDAY_SHALAT` memakai copy khusus Jumat.
- Media takeover dan low power kalah dari priority; overlay QR tetap di atas layar fokus.

### Alur Jumat

| Fase | Durasi | Petugas |
|---|---|---|
| Pre-Azan | 30–60 detik | Muazin |
| Azan | 5–30 menit | Muazin |
| Khutbah | 15–20 menit | Khatib |
| Shalat Jumat | 5–10 menit | Imam |

- Pre-Azan menampilkan countdown ke azan.
- Azan tetap satu slide (tidak ada sub-slide azan pertama/ba’diah/azan kedua).
- Setelah shalat langsung kembali ke rotasi normal; tidak ada recovery Jumat.
- Durasi diatur di tab **Pengaturan Jumat** `/friday`.

### Nama petugas otomatis

- Pre-Azan dan Azan normal/Jumat → Muazin.
- Khutbah Jumat → Khatib.
- Shalat Jumat dan recovery normal → Imam.
- Hanya petugas yang ada yang ditampilkan; tidak ada placeholder.
- Petugas Jumat diambil dari layanan Jumat **hari ini**, bukan Jumat berikutnya.

### Tombol tes preview

- Tab **Countdown**: tombol **Tes di TV** memakai state dropdown dan copy form saat itu, termasuk yang belum disimpan.
- Tab **Latar Fokus**: tombol **Tes di TV** memakai state `PRE_AZAN` dan copy `preAzan` tersimpan, dengan opacity gambar/panel saat itu.
- TV menampilkan sampel 10 detik lalu kembali ke layar sebelumnya.
- Tidak ada setting yang disimpan atau diubah.

### Background fokus

- Default solid warna tema.
- Tab **Latar Fokus** di `/display` menyediakan upload JPEG/PNG/WebP (maksimal 8 MB).
- Opacity gambar 0–100 (default 40); opacity panel tengah 0–100 (default 100).
- Tanpa gambar atau opacity gambar 0 → solid tema.
- Opacity panel mengatur tembusnya kartu ke background; 100 = kartu solid.
- Detail ada di [DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md).

## 3. Desain & Warna

| Elemen | Token tema |
|---|---|
| Latar layar penuh | `backgroundTop` (solid) |
| Fill kartu | `card` |
| Border ornamen | `highlight` |
| Countdown & judul | `primaryText` |
| Isi/pesan | `secondaryText` |
| Sumber | `mutedText` |
| Divider ornamen | `highlight` |
| Ikon mode senyap | `primaryText` |

- Kartu memakai path ornamen ternormalisasi (`countdownFramePath`) dengan border tebal dan
  konten di area tengah (±74% lebar kartu).
- Ukuran menyesuaikan tinggi layar: compact di 1080p, ukuran besar di 4K.
- Tema terang (`MINIMALIS_SIANG`, `SINEMATIK`) menghasilkan kartu terang dengan teks gelap;
  tema gelap menghasilkan kartu gelap dengan teks terang.

## 4. Default Wording

| Field | Judul default | Isi default | Sumber | Ikon senyap |
|---|---|---|---|---|
| `preAzan` | `Menjelang {shalat} - {jam}` | `"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat."` | `HR. Bukhari` | nonaktif |
| `azan` | `Azan {shalat}` | `Seruan azan dikumandangkan` | kosong | nonaktif |
| `preIqamah` | `Menjelang Iqamah` | `Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih` | kosong | aktif |
| `iqamah` | `Waktu Iqamah {shalat}` | `Iqamah dikumandangkan` | kosong | aktif |
| `recovery` | `Shalat {shalat} Berjamaah` | `Mohon tenang, shalat {shalat} sedang berlangsung` | kosong | aktif |
| `fridayKhutbah` | `Khutbah Jumat` | `Mohon tenang, khutbah sedang berlangsung` | kosong | aktif |
| `fridayShalat` | `Shalat Jumat` | `Marilah menunaikan shalat Jumat` | kosong | aktif |

### Placeholder

| Placeholder | Nilai |
|---|---|
| `{shalat}` | Nama shalat; hari Jumat menjadi `Jumat` |
| `{jam}` | Waktu target dalam `HH:mm`; pre state memakai waktu event, state lain memakai awal fase |
| `{masjid}` | Nama masjid |
| `{hijriah}` | Tanggal Hijriah, atau kosong bila belum tersedia |

- Placeholder tidak peka huruf besar/kecil.
- Token yang tidak dikenal dibiarkan apa adanya.
- Tidak ada escape untuk kurung kurawal literal.

### Aturan field kosong

- Judul kosong → memakai judul default state, lalu placeholder tetap di-resolve.
- Isi kosong → isi, sumber, dan ikon disembunyikan.
- Sumber kosong → baris sumber disembunyikan.
- `silentIcons` aktif tetapi isi kosong → ikon tetap disembunyikan.

## 5. Dashboard

Tab **Countdown** di `/display` berisi pemilih **Layar fokus** dengan tujuh state:

- Menjelang Azan
- Waktu Azan
- Menjelang Iqamah
- Waktu Iqamah
- Shalat Berjamaah
- Khutbah Jumat
- Shalat Jumat

Satu form dan satu pratinjau ditampilkan untuk state terpilih. Field per state: Judul (≤ 80
karakter), Isi/pesan (≤ 400), Sumber (≤ 120), dan checkbox “Tampilkan ikon mode senyap”.
Tombol **Kembalikan default** mengembalikan copy state terpilih. Pratinjau memakai warna tema
aktif; bentuk ornamen final hanya terlihat di TV.

Perubahan disimpan dengan tombol **Simpan wording** dan langsung tampil di TV tanpa restart.

## 6. API

Semua endpoint memerlukan sesi admin, IP allowlist, dan CSRF untuk mutasi.

### Baca

```http
GET /api/v1/display/countdown-wording
```

Respons memuat tujuh objek:

```json
{
  "preAzan": {"title": "Menjelang {shalat} - {jam}", "body": "...", "source": "HR. Bukhari", "silentIcons": false},
  "azan": {"title": "Azan {shalat}", "body": "Seruan azan dikumandangkan", "source": "", "silentIcons": false},
  "preIqamah": {"title": "Menjelang Iqamah", "body": "...", "source": "", "silentIcons": true},
  "iqamah": {"title": "Waktu Iqamah {shalat}", "body": "Iqamah dikumandangkan", "source": "", "silentIcons": true},
  "recovery": {"title": "Shalat {shalat} Berjamaah", "body": "Mohon tenang, shalat {shalat} sedang berlangsung", "source": "", "silentIcons": true},
  "fridayKhutbah": {"title": "Khutbah Jumat", "body": "Mohon tenang, khutbah sedang berlangsung", "source": "", "silentIcons": true},
  "fridayShalat": {"title": "Shalat Jumat", "body": "Marilah menunaikan shalat Jumat", "source": "", "silentIcons": true}
}
```

### Simpan

```http
PUT /api/v1/display/countdown-wording
Content-Type: application/json

{"preAzan":{...},"azan":{...},"preIqamah":{...},"iqamah":{...},
 "recovery":{...},"fridayKhutbah":{...},"fridayShalat":{...}}
```

`PUT` mengganti seluruh konfigurasi. Dashboard selalu mengirim tujuh objek. Respons berisi
konfigurasi yang sudah dinormalisasi.

### Validasi

- `title` ≤ 80, `body` ≤ 400, `source` ≤ 120 karakter.
- CRLF/CR dinormalisasi ke LF; field di-trim.
- Judul dan sumber harus satu baris.
- Body boleh multi-baris; karakter kontrol selain newline ditolak.
- Field kosong diizinkan sesuai §4.
- Validasi berlaku untuk ketujuh copy.

## 7. Penyimpanan & Backup

- Disimpan di `app_settings` dengan key `display.countdown_wording` sebagai JSON.
- Tidak ada tabel/kolom Room baru.
- Backup/restore `.smmsbackup` otomatis membawa key ini.
- JSON 1.3.1 yang hanya berisi `preAzan`/`preIqamah` tetap dibaca; lima copy baru memakai
  default.
- JSON rusak/tidak dikenal saat dibaca → fallback ke default; aplikasi tidak crash.
- Audit mencatat `DISPLAY_COUNTDOWN_WORDING_UPDATE` dengan judul/flag seluruh state.

## 8. Edge Case

| Kasus | Perilaku |
|---|---|
| `windowStart`/`windowEnd` null | `{jam}` = `--:--`; countdown 0 |
| Countdown mencapai 0 | State priority berganti sesuai timeline |
| Setting lama tanpa field baru | Copy baru memakai default |
| Teks terlalu panjang | Ditolak API; UI membatasi input |
| Ganti tema saat layar aktif | Warna langsung berubah |
| Restore backup versi lama | Default dipakai untuk key/field yang tidak ada |
| Dua tab menyimpan bersamaan | Last write wins seperti setting lain |
| Teks Arab | Font Amiri otomatis untuk segmen Arab |
| Overlay QR saat fokus | Tetap bisa dibuka dari remote |
| Media/low power saat priority | Priority full-screen menang |

## 9. Pengujian

- `CountdownWordingConfigTest` — default tujuh copy, JSON lama, round-trip, field parsial,
  normalisasi.
- `FocusScreenPolicyTest` — pemetaan state → copy/judul/target/label Jumat/petugas.
- `FocusBackgroundRepositoryTest` — default solid, opacity, upload, delete.
- `CountdownWordingResolverTest` — placeholder, fallback judul, isi kosong, ikon, token tidak dikenal.
- `DisplayFrameBuilderTest` — wording diteruskan ke frame.
- `DisplayCountdownWordingRoutesTest` — default, simpan/baca tujuh copy, audit, validasi field
  baru, auth/CSRF.
- Verifikasi visual: semua state fokus, alur Jumat, petugas, background/opacity, tema gelap/terang,
  wording kustom, body kosong, teks panjang, overlay QR, 1080p/4K.
