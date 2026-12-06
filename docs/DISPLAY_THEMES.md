# Tema & Template Tampilan TV

**Status:** Selesai  
**Sejak:** 2026-12-05  
**Halaman dashboard:** `/display`  
**Endpoint:** `/api/v1/display/theme`

## 1. Ringkasan

Takmir dapat memilih satu dari **6 template/tema** bawaan untuk layar utama TV tanpa rebuild APK. Setiap tema mengatur palet warna, gaya kartu, dan variasi tata letak slide utama agar tampilan masjid tidak membosankan namun tetap menjaga keterbacaan dari jarak jauh.

## 2. Daftar Template / Tema

| ID | Nama | Karakteristik Visual | Tata Letak Slide Utama |
|---|---|---|---|
| `AL_HIKMAH` | Al-Hikmah Klasik (Default) | Dark Teal & Amber | Split 2 kolom (kiri: shalat berikutnya & countdown, kanan: daftar 5 waktu) |
| `ZAMRUD_NABAWI` | Zamrud Nabawi | Hijau zamrud gelap & aksen emas | Fokus kartu shalat berikutnya di atas + 5 kartu waktu berjajar horizontal di bawah |
| `NUSANTARA_HANGAT` | Nusantara Hangat | Cokelat kayu gelap & krem/oranye hangat | Kartu jadwal di kiri + panel ringkasan shalat berikutnya & countdown di kanan |
| `MINIMALIS_SIANG` | Minimalis Terang (Siang) | Latar terang lembut & teks gelap kontras tinggi | Split 2 kolom bersih dengan aksen biru/hijau untuk ruangan terang |
| `KUBAH_MALAM` | Kubah Malam (Royal Navy) | Biru malam tua & cyan/perak | Split 2 kolom dengan highlight penuh pada baris shalat berikutnya |
| `MONOKROM_KONTRAS` | Monokrom Kontras Tinggi | Hitam pekat, putih bersih & kuning kontras maksimal | Tipografi besar kontras tinggi untuk ruang utama yang luas |

## 3. Interaksi dengan Latar Belakang (Background)

- Jika mode latar belakang adalah `THEME`, layar TV otomatis menggunakan gradient/warna khas dari tema yang dipilih.
- Jika mode latar belakang adalah `COLOR` atau `IMAGE`, foto/warna kustom takmir tetap tampil di belakang dengan peredup, sementara warna kartu, teks, aksen, dan tata letak mengikuti tema yang dipilih.
- Mode prioritas (azan/iqamah/recovery) dan overlay status QR tetap menjaga kontras tinggi agar mudah dibaca.

## 4. API

Semua endpoint memerlukan sesi admin dan mengikuti IP allowlist. Mutasi memerlukan CSRF.

### Baca tema aktif

```http
GET /api/v1/display/theme
```

```json
{
  "themeId": "AL_HIKMAH"
}
```

### Simpan tema aktif

```http
PUT /api/v1/display/theme
Content-Type: application/json

{"themeId":"ZAMRUD_NABAWI"}
```

## 5. Penyimpanan & Backup

- Disimpan di tabel `app_settings` dengan key `display.theme` (default: `AL_HIKMAH`).
- Nilai tidak dikenal saat dibaca akan otomatis fallback ke `AL_HIKMAH`.
- Audit log mencatat aksi `DISPLAY_THEME_UPDATE`.
- Otomatis ikut dalam backup/restore `.smmsbackup` karena seluruh `app_settings` di-backup.
