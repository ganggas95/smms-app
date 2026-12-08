# Fitur Ramadhan

**Status:** Selesai (SMMS 1.3.0)  
**Database:** Room v7 (29 tabel) / backup schema 7  
**Dashboard:** `/ramadhan`  
**TV:** slide Petugas Tarawih, chip Imsak, running text Ramadhan, audio Imsak

## 1. Ringkasan

Fitur Ramadhan mengaktifkan perilaku khusus pada rentang tanggal yang diatur admin:

- **Petugas Tarawih** untuk setiap malam selama satu bulan penuh.
- **Audio hitung mundur Imsak** pada 20, 10, 5 menit sebelum Imsak dan tepat waktu Imsak.
- **Running text Ramadhan** yang dicentang pada setiap konten inspirasi.
- **Slide Petugas Tarawih** di rotasi TV, menampilkan malam ini dan malam berikutnya.

## 2. Tanggal acuan

Admin mengisi **tanggal malam pertama Tarawih** (`D`) dan **jumlah malam** (`N`, 29 atau 30,
default 30).

| Istilah | Rumus |
|---|---|
| Malam ke-1 | `D` |
| Malam ke-N | `D + (N-1)` |
| Imsak pertama | pagi `D + 1` |
| Imsak terakhir | pagi `D + N` |
| Ramadhan aktif (running text) | `D` sampai `D + N` inklusif |
| Slide Tarawih | malam `D` sampai `D + (N-1)` |

Malam pertama adalah malam sebelum hari puasa pertama. Karena itu Imsak baru mulai pagi
berikutnya. Fitur otomatis nonaktif setelah hari puasa terakhir.

## 3. Tab Petugas Tarawih

- Tabel berisi N malam; setiap malam punya empat peran:
  - **Imam**
  - **Bilal**
  - **Do'a**
  - **Kultum/Pidato**
- Semua petugas aktif dari halaman **Petugas** dapat dipilih untuk peran apa pun.
- Menyimpan tabel akan mengganti seluruh assignment bulan dalam satu transaksi.
- Mengubah tanggal/jumlah malam akan membuang assignment yang berada di luar rentang baru;
  assignment yang tanggalnya masih cocok dipertahankan.
- Di TV, slide menampilkan dua malam ke depan (malam ini dan malam berikutnya) dengan kartu
  bergaya Jumat. Slide dilewati bila tidak ada petugas pada dua malam tersebut.

## 4. Tab Countdown Imsak

### 4.1 Waktu Imsak

Waktu Imsak diambil dari `auxiliary_times` (hasil sync EQuran atau input manual). Jika data
Imsak belum tersedia, TV memakai fallback:

```text
Imsak = waktu Subuh - imsakOffsetMinutes (default 10 menit)
```

Offset fallback dapat diatur 1–30 menit di dashboard.

### 4.2 Audio

Empat slot audio:

| Slot | Titik putar |
|---|---|
| Imsak − 20 menit | `imsakAt - 20 menit` |
| Imsak − 10 menit | `imsakAt - 10 menit` |
| Imsak − 5 menit | `imsakAt - 5 menit` |
| Waktu Imsak tiba | `imsakAt` |

- Setiap slot diunggah sebagai aset media kategori **IMSAK**.
- Audio diputar sekali; durasi mengikuti file (maksimal 5 menit).
- Bila beberapa audio masih aktif, audio dengan titik mulai paling baru menang.
- Aset hilang/tidak valid → titik tersebut dilewati tanpa crash.
- Urutan prioritas audio:

```text
Penanda iqamah > Penanda azan > Audio Imsak > Audio prioritas Jumat
> Audio utama Jumat > Audio prioritas global > Audio sebelum shalat
```

- Menghapus aset yang masih dipakai config Ramadhan ditolak (409).

### 4.3 Hitung mundur visual

- Chip **Imsak** tampil di strip waktu tambahan pada slide jadwal shalat.
- Hitung mundur live muncul selama 20 menit terakhir sebelum Imsak.
- Mode hemat daya tetap menampilkan baris hitung mundur Imsak, tetapi tidak menampilkan
  slide/running text penuh.

## 5. Running text Ramadhan

- Setiap konten inspirasi punya checkbox **“Hanya tampilkan selama Ramadhan”**.
- Teks biasa tetap tampil setiap hari; teks Ramadhan ditambahkan hanya saat fitur aktif.
- Di luar Ramadhan, teks bercentang Ramadhan tidak masuk kandidat ticker.
- TV tetap memilih 3 konten acak per hari dari kandidat yang lolos.
- Checkbox tersedia di halaman `/inspirations` dan di tab Countdown Imsak.

## 6. API

| Method | Path | Fungsi |
|---|---|---|
| GET | `/api/v1/ramadhan/config` | konfigurasi Ramadhan |
| PUT | `/api/v1/ramadhan/config` | simpan tanggal, jumlah malam, offset Imsak, empat asset audio |
| GET | `/api/v1/ramadhan/officers` | seluruh assignment petugas |
| PUT | `/api/v1/ramadhan/officers` | ganti seluruh assignment bulan |
| POST | `/api/v1/media/assets` | upload audio (`kind=AUDIO`, `category=IMSAK`) |
| PUT | `/api/v1/inspirations/{id}` | menyertakan `ramadhanOnly` |

Contoh body officers:

```json
{
  "assignments": [
    { "date": "2027-02-17", "role": "IMAM", "officerId": "officer-1" },
    { "date": "2027-02-17", "role": "BILAL", "officerId": "officer-2" }
  ]
}
```

Semua endpoint mengikuti sesi admin, CSRF, dan IP allowlist yang sudah ada.

## 7. Database dan backup

Tabel baru pada v7:

| Tabel | Fungsi |
|---|---|
| `ramadhan_config` | satu baris config: tanggal, malam, offset, empat audio Imsak |
| `ramadhan_officers` | assignment petugas per tanggal dan peran |
| `ramadhan_inspiration_flags` | penanda running text Ramadhan |

Backup schema menjadi **7**. Backup v3–v6 tetap dapat direstore; tabel Ramadhan dibersihkan
karena tidak ada di manifest lama. Display config baru `TARAWIH` ditambahkan otomatis saat
warm-up/restore.

## 8. Batasan

- Satu konfigurasi Ramadhan aktif pada satu waktu; tidak ada histori multi-tahun.
- Tanggal diisi manual (Masehi); tidak ada deteksi Hijriah otomatis.
- Jumlah malam 29 atau 30; default 30.
- Audio memakai aset media yang diunggah; tidak ada transcode.
- TV menampilkan maksimal dua malam Tarawih dan satu baris Imsak.
- Fitur tidak mengubah jadwal shalat lima waktu, iqamah, atau prioritas azan/iqamah.
