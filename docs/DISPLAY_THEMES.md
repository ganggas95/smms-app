# Tema & Template Tampilan TV

**Status:** Selesai  
**Sejak:** 2026-12-05 (tema Sinematik: 2026-12-10)<br>
**Halaman dashboard:** `/display`  
**Endpoint:** `/api/v1/display/theme`

## 1. Ringkasan

Takmir dapat memilih satu dari **7 template/tema** bawaan untuk layar utama TV tanpa rebuild APK. Setiap tema mengatur palet warna, gaya kartu, dan variasi tata letak slide utama agar tampilan masjid tidak membosankan namun tetap menjaga keterbacaan dari jarak jauh. Tema `SINEMATIK` menambahkan template **layar penuh** dengan penempatan komponen sendiri: header atas, banner informasi, ikon pengaturan, dan bar jadwal shalat di bawah.

## 2. Daftar Template / Tema

| ID | Nama | Karakteristik Visual | Tata Letak Slide Utama |
|---|---|---|---|
| `AL_HIKMAH` | Al-Hikmah Klasik (Default) | Dark Teal & Amber | Split 2 kolom (kiri: shalat berikutnya & countdown, kanan: daftar 5 waktu) |
| `ZAMRUD_NABAWI` | Zamrud Nabawi | Hijau zamrud gelap & aksen emas | Fokus kartu shalat berikutnya di atas + 5 kartu waktu berjajar horizontal di bawah |
| `NUSANTARA_HANGAT` | Nusantara Hangat | Cokelat kayu gelap & krem/oranye hangat | Kartu jadwal di kiri + panel ringkasan shalat berikutnya & countdown di kanan |
| `MINIMALIS_SIANG` | Minimalis Terang (Siang) | Latar terang lembut & teks gelap kontras tinggi | Split 2 kolom bersih dengan aksen biru/hijau untuk ruangan terang |
| `KUBAH_MALAM` | Kubah Malam (Royal Navy) | Biru malam tua & cyan/perak | Split 2 kolom dengan highlight penuh pada baris shalat berikutnya |
| `MONOKROM_KONTRAS` | Monokrom Kontras Tinggi | Hitam pekat, putih bersih & kuning kontras maksimal | Tipografi besar kontras tinggi untuk ruang utama yang luas |
| `SINEMATIK` | Sinematik Masjid | Foto layar penuh, panel kaca terang, aksen oranye | Header tiga zona + bar jadwal shalat bawah dengan shalat berikutnya disorot |

### 2.1 Template Sinematik / Layar Penuh

Tema `SINEMATIK` memakai `DisplayTemplate.HERO_OVERLAY` dan tidak memakai kartu split seperti enam tema lain.

| Komponen | Penempatan |
|---|---|
| Jam | Kiri atas: `HH:mm` besar + detik kecil; titik dua utama berkedip tiap detik |
| Chip mode | Di bawah jam, otomatis mengikuti status TV |
| Identitas masjid | Tengah atas: logo/ikon, nama, alamat |
| Tanggal | Kanan atas: Hijriah dan Masehi |
| Banner informasi | Kanan atas di bawah header, warna merah |
| Ikon pengaturan | Kanan tengah, penanda OK/Info membuka overlay QR |
| Foto | Layar penuh di belakang seluruh komponen |
| Bar jadwal | Bawah, berisi 5–8 waktu shalat dan waktu tambahan |
| Running text | Bar tipis di atas bar jadwal (bila ada konten) |

Pada panel terang (`SINEMATIK`, `MINIMALIS_SIANG`), label `JUMAT TERDEKAT`/`JUMAT BERIKUTNYA`
dan tanggal kartu Jumat memakai teks primer agar tetap terbaca di atas kartu kaca + foto.
Tema gelap tetap memakai aksen dan warna sorotan.

![Kartu Jumat tema Sinematik](assets/theme-sinematik-friday.png)

**Sumber data komponen dinamis (tanpa tabel baru):**

- **Chip mode** memakai urutan prioritas: priority azan/iqamah/Jumat → hari Jumat → Ramadhan → audio → normal.
  - Normal tanpa audio: `Mode Normal`.
  - Saat audio azan/tarhim/pra-shalat aktif: `Mode Muadzin`.
- **Banner** memakai pengumuman aktif pertama; bila tidak ada, Jumat terdekat dengan hitungan hari
  (`Jumat hari ini`, `Jumat besok`, atau `N hari menuju Jumat`). Banner disembunyikan bila tidak ada data.
- **Bar jadwal** menggabungkan 5 shalat + waktu tambahan aktif + Imsak Ramadhan, diurutkan berdasarkan jam.
  Shalat berikutnya disorot oranye dengan hitung mundur. Setelah Isya, item Subuh memakai waktu Subuh
  **besok** dan diberi badge `Besok` agar bar tetap memiliki sorotan.
- **Running text** tetap tampil pada slide jadwal sebagai bar tipis dan tetap disembunyikan pada media,
  priority, dan slide Jumat sesuai aturan lama.

**Perilaku slide lain:**

- Header, chip, dan banner tetap tampil pada slide Petugas, Jumat, Tarawih, Pengumuman, dan Media rotasi.
- Bar jadwal hanya tampil pada slide `PRAYER`.
- Media `TAKEOVER` tetap full-bleed tanpa header/bar.
- Semua state priority (menjelang azan, waktu azan, menjelang iqamah, waktu iqamah, recovery,
  khutbah Jumat, dan shalat Jumat) memakai layar fokus full-screen solid warna tema dan kartu
  ornamen (lihat [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md)). Header, chip mode, banner, dan
  bar jadwal tidak dirender selama fokus; overlay QR tetap tersedia.
- Media `TAKEOVER` dan mode hemat daya tetap memakai jalur lama, tetapi kalah dari priority.

![Jam header Sinematik dengan detik kecil](assets/theme-sinematik-clock.png)

**Batasan:** banner bukan kalender hari besar (mis. Maulid) — untuk momen hari besar gunakan fitur
[Pengajian](PENGAJIAN.md); label waktu tambahan tetap "Terbit"
(bukan "Syuruq") agar konsisten dengan dashboard. Foto diperoleh dari unggahan takmir; tidak ada
foto bawaan di APK.

## 3. Interaksi dengan Latar Belakang (Background)

- Jika mode latar belakang adalah `THEME`, layar TV otomatis menggunakan gradient/warna khas dari tema yang dipilih.
- Tema `SINEMATIK` paling optimal dengan mode `IMAGE` (foto masjid). Bila belum ada foto, gradient
  tema tetap dipakai dan komponen kaca terang tetap terbaca. Peredup gambar yang sudah ada tetap berlaku.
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

Contoh tema layar penuh:

```http
PUT /api/v1/display/theme
Content-Type: application/json

{"themeId":"SINEMATIK"}
```

## 5. Penyimpanan & Backup

- Disimpan di tabel `app_settings` dengan key `display.theme` (default: `AL_HIKMAH`).
- Nilai tidak dikenal saat dibaca akan otomatis fallback ke `AL_HIKMAH`.
- Audit log mencatat aksi `DISPLAY_THEME_UPDATE`.
- Otomatis ikut dalam backup/restore `.smmsbackup` karena seluruh `app_settings` di-backup.
