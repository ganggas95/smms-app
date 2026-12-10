# Countdown Azan & Iqamah

**Status:** Selesai<br>
**Sejak:** 2026-12-11<br>
**Halaman dashboard:** `/display` → tab **Countdown**<br>
**Endpoint:** `/api/v1/display/countdown-wording`

## 1. Ringkasan

Saat TV memasuki state priority `PRE_AZAN` atau `PRE_IQAMAH`, layar menampilkan kartu
countdown penuh bergaya ornamen:

- countdown besar `-MM:SS` (tanda minus dekoratif);
- pembatas ornamen;
- judul, isi/pesan, dan sumber kutipan opsional;
- dua ikon mode senyap untuk countdown iqamah (dapat dimatikan).

Wording untuk kedua countdown dapat diubah dari dashboard tanpa rebuild APK. Warna mengikuti
tema TV yang aktif dan layar memakai latar **solid** dari tema, bukan background gambar global.

![Countdown azan](assets/countdown-azan.png)

![Countdown iqamah](assets/countdown-iqamah.png)

## 2. State yang Memakai Layar Ini

| State | Copy | Target `{jam}` |
|---|---|---|
| `PRE_AZAN` | `preAzan` | Waktu azan (`priority.windowEnd`) |
| `PRE_IQAMAH` | `preIqamah` | Waktu iqamah (`priority.windowEnd`) |

Layar lain tidak berubah:

- `AZAN_TIME`, `IQAMAH_TIME`, `RECOVERY`, `FRIDAY_KHUTBAH`, dan `FRIDAY_SHALAT` tetap memakai
  `PriorityView` lama (header tetap terlihat).
- Pada hari Jumat, `PRE_AZAN` memakai copy azan dengan `{shalat}` = `Jumat`; tidak ada `PRE_IQAMAH`.
- Media takeover, low power, running text, dan overlay QR mengikuti aturan lama; priority menang
  atas media/low power dan overlay QR tetap bisa dibuka dari remote.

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

- Header, chip mode, banner, bar jadwal, dan running text **tidak dirender** pada layar ini.
- Kartu memakai path ornamen ternormalisasi (`countdownFramePath`) dengan border tebal dan
  konten di area tengah (±74% lebar kartu).
- Ukuran menyesuaikan tinggi layar: compact di 1080p, ukuran besar di 4K.
- Tema terang (`MINIMALIS_SIANG`, `SINEMATIK`) menghasilkan kartu terang dengan teks gelap;
  tema gelap menghasilkan kartu gelap dengan teks terang.

## 4. Default Wording

| Field | Countdown azan | Countdown iqamah |
|---|---|---|
| Judul | `Menjelang {shalat} - {jam}` | `Menjelang Iqamah` |
| Isi | `"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat."` | `Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih` |
| Sumber | `HR. Bukhari` | kosong |
| Ikon senyap | nonaktif | aktif |

### Placeholder

| Placeholder | Nilai |
|---|---|
| `{shalat}` | Nama shalat; hari Jumat menjadi `Jumat` |
| `{jam}` | Waktu target dalam `HH:mm`; azan untuk pre-azan, iqamah untuk pre-iqamah |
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

Tab **Countdown** di `/display` berisi dua editor:

- **Countdown azan**
- **Countdown iqamah**

Field per editor: Judul (≤ 80 karakter), Isi/pesan (≤ 400), Sumber (≤ 120), dan checkbox
“Tampilkan ikon mode senyap”. Tombol **Kembalikan default** mengembalikan copy ke nilai bawaan.
Pratinjau di sisi kanan memakai warna tema aktif dan dapat berganti antara azan/iqamah. Bentuk
ornamen final hanya terlihat di TV.

Perubahan disimpan dengan tombol **Simpan wording** dan langsung tampil di TV tanpa restart.

## 6. API

Semua endpoint memerlukan sesi admin, IP allowlist, dan CSRF untuk mutasi.

### Baca

```http
GET /api/v1/display/countdown-wording
```

```json
{
  "preAzan": {
    "title": "Menjelang {shalat} - {jam}",
    "body": "\"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat.\"",
    "source": "HR. Bukhari",
    "silentIcons": false
  },
  "preIqamah": {
    "title": "Menjelang Iqamah",
    "body": "Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih",
    "source": "",
    "silentIcons": true
  }
}
```

### Simpan

```http
PUT /api/v1/display/countdown-wording
Content-Type: application/json

{"preAzan":{...},"preIqamah":{...}}
```

`PUT` mengganti kedua objek sekaligus. Respons berisi konfigurasi yang sudah dinormalisasi.

### Validasi

- `title` ≤ 80, `body` ≤ 400, `source` ≤ 120 karakter.
- CRLF/CR dinormalisasi ke LF; field di-trim.
- Judul dan sumber harus satu baris.
- Body boleh multi-baris; karakter kontrol selain newline ditolak.
- Field kosong diizinkan sesuai §4.

## 7. Penyimpanan & Backup

- Disimpan di `app_settings` dengan key `display.countdown_wording` sebagai JSON.
- Tidak ada tabel/kolom Room baru.
- Backup/restore `.smmsbackup` otomatis membawa key ini.
- JSON rusak/tidak dikenal saat dibaca → fallback ke default; aplikasi tidak crash.
- Audit mencatat `DISPLAY_COUNTDOWN_WORDING_UPDATE`.

## 8. Edge Case

| Kasus | Perilaku |
|---|---|
| `windowEnd` null | `{jam}` = `--:--`, countdown 0 |
| Countdown mencapai 0 | State berganti ke `AZAN_TIME`/`IQAMAH_TIME`; layar lama muncul |
| Teks terlalu panjang | Ditolak API; UI membatasi input |
| Ganti tema saat layar aktif | Warna langsung berubah |
| Konfigurasi lama tanpa key | Default dipakai |
| Restore backup versi lama | Default dipakai untuk key yang tidak ada |
| Dua tab menyimpan bersamaan | Last write wins seperti setting lain |
| Teks Arab | Font Amiri otomatis untuk segmen Arab |

## 9. Pengujian

- `CountdownWordingConfigTest` — default, JSON rusak, round-trip, field parsial, normalisasi.
- `CountdownWordingResolverTest` — placeholder, fallback judul, isi kosong, ikon, token tidak dikenal.
- `DisplayFrameBuilderTest` — wording diteruskan ke frame.
- `DisplayCountdownWordingRoutesTest` — default, simpan/baca, audit, validasi judul, auth/CSRF.
- Verifikasi visual: tema gelap/terang, wording kustom, body kosong, teks panjang, azan/iqamah,
  transisi ke layar waktu azan/iqamah, dan regresi layar priority lain.
