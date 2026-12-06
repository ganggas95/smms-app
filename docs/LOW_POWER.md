# Mode Hemat Daya Malam

**Status:** Selesai (SMMS 1.2.0)  
**Halaman dashboard:** `/display`  
**Endpoint:** `/api/v1/display/low-power`

## 1. Ringkasan

Mode Hemat Daya membuat TV menampilkan slide sederhana yang diredupkan pada jendela waktu
malam. Default mulai **00:00** selama **6 jam**, tetapi waktu mulai, durasi, dan tingkat
peredupan dapat diubah.

Ini adalah **peredupan visual** (overlay Compose), bukan perubahan brightness/backlight panel
TV. Penghematan berasal dari slide statis tanpa rotasi, video, YouTube, ticker, atau animasi
berat. API brightness panel Android TV tidak universal dan tidak dipakai.

## 2. Perilaku di TV

Saat aktif:

- Slide sederhana menampilkan:
  - label `MODE HEMAT DAYA`;
  - nama masjid;
  - jam besar;
  - tanggal Masehi + Hijriah;
  - shalat berikutnya, jam, dan countdown;
  - waktu mode berakhir;
  - PIN setup bila instalasi belum selesai.
- Tidak ada header, footer, running text, rotasi slide, video, atau YouTube.
- Seluruh konten diredupkan sesuai `dimPercent` (0–60%, default 30%).
- Remote OK/Info tetap membuka overlay QR/status.
- Audio penanda azan/iqamah, audio sebelum shalat, dan audio Jumat tetap berjalan.
- Priority azan/iqamah/recovery selalu menang atas mode hemat daya.
- Setelah mode berakhir, rotasi kembali ke Prayer Dashboard.

## 3. Pengaturan

Disimpan di `app_settings`:

| Key | Default | Keterangan |
|---|---|---|
| `display.low_power.enabled` | `false` | Aktif/nonaktif |
| `display.low_power.start` | `00:00` | Waktu mulai, zona masjid |
| `display.low_power.duration_minutes` | `360` | 1–720 menit |
| `display.low_power.dim_percent` | `30` | 0–60% |

Window boleh melewati tengah malam (mis. 23:00 + 8 jam). Tepat di waktu mulai aktif; tepat
di waktu akhir tidak aktif.

## 4. API

```http
GET /api/v1/display/low-power
```

```json
{
  "enabled": true,
  "startTime": "00:00",
  "durationMinutes": 360,
  "dimPercent": 30
}
```

`PUT` dengan body yang sama. Validasi: `startTime` `HH:mm`, durasi 1–720, peredupan 0–60.
Audit: `DISPLAY_LOW_POWER_UPDATE`.

## 5. Batasan

- Tidak mengubah brightness panel/backlight TV.
- Tidak mematikan TV atau masuk standby.
- Tidak menggantikan fitur hemat energi bawaan TV.
- Tidak ada penjadwalan per hari kerja/hari libur.
- Tidak menghentikan server, dashboard, atau audio.
