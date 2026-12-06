# Integrasi EQuran.id — Catatan API & Operasional

**Status:** Terintegrasi sebagai provider sync opsional (Phase 2.5)  
**Diverifikasi:** 2026-12-05  
**Sumber:** [EQuran.id Jadwal Shalat API](https://equran.id/apidev/shalat), [API Overview](https://equran.id/apidev/overview), [Syarat Layanan](https://equran.id/terms)  
**Data source:** Bimas Islam Kementerian Agama RI, diagregasi EQuran.id

> EQuran.id bukan API resmi Kemenag/SIHAT. Data bersifat “as-is”, dapat berubah, dan wajib
> ditinjau takmir. Jadwal manual/CSV yang disetujui tetap menjadi prioritas.

## 1. Kontrak API yang dipakai

Base: `https://equran.id/api/v2/shalat` — tanpa API key.

| Endpoint | Method | Body | Fungsi |
|---|---|---|---|
| `/provinsi` | GET | — | Daftar provinsi |
| `/kabkota` | POST | `{"provinsi":"..."}` | Daftar kabupaten/kota |
| `/` | POST | `{"provinsi":"...","kabkota":"...","bulan":1-12,"tahun":YYYY}` | Jadwal satu bulan |

Contoh:

```bash
curl -s https://equran.id/api/v2/shalat/provinsi

curl -s -X POST https://equran.id/api/v2/shalat/kabkota \
  -H 'Content-Type: application/json' \
  -d '{"provinsi":"Sulawesi Selatan"}'

curl -s -X POST https://equran.id/api/v2/shalat \
  -H 'Content-Type: application/json' \
  -d '{"provinsi":"Sulawesi Selatan","kabkota":"Kota Makassar","bulan":12,"tahun":2026}'
```

Respons sukses:

```json
{
  "code": 200,
  "message": "Jadwal shalat berhasil diambil",
  "data": {
    "provinsi": "Sulawesi Selatan",
    "kabkota": "Kota Makassar",
    "bulan": 12,
    "tahun": 2026,
    "bulan_nama": "Desember",
    "jadwal": [{
      "tanggal": 1,
      "tanggal_lengkap": "2026-12-01",
      "hari": "Selasa",
      "imsak": "04:08",
      "subuh": "04:18",
      "terbit": "05:36",
      "dhuha": "06:05",
      "dzuhur": "11:55",
      "ashar": "15:19",
      "maghrib": "18:06",
      "isya": "19:21"
    }]
  }
}
```

SMMS memakai lima waktu utama: `subuh`, `dzuhur`, `ashar`, `maghrib`, `isya`. Sejak SMMS 1.2,
`imsak`, `terbit`, dan `dhuha` juga diambil dari API dan masuk ke kandidat sync/preview untuk
disetujui, lalu disimpan di tabel `auxiliary_times`.

## 2. Perilaku yang terverifikasi live

| Aspek | Hasil |
|---|---|
| Jumlah provinsi | 34 (belum termasuk 4 provinsi Papua hasil pemekaran) |
| Tahun tersedia | 2026–2028; 2025/2029 → HTTP 404 |
| Bulan tidak valid | `bulan` 0/13/14 **dinormalkan** server ke bulan berjalan; klien wajib menolak respons yang tidak echo |
| Wilayah tidak dikenal | HTTP 404 + `data:null` |
| Parameter kurang | HTTP 400 + pesan parameter wajib |
| Error internal | HTTP 200 + `code != 200` mungkin terjadi; harus ditolak |
| Timezone | **Tidak ada field timezone**; waktu adalah waktu lokal kota |
| Cache header | `public, max-age=2592000` (30 hari) |
| CORS | Preflight POST mengiklankan `GET, OPTIONS, HEAD`; jangan panggil dari browser |
| Ukuran respons | ±6 KB/bulan |
| Rate limit | Disebut di syarat layanan, tanpa header kuota yang terdokumentasi |

Contoh nama wilayah tidak seragam (`Kab. ...`, `Kota ...`, `DKI Jakarta` hanya punya
`Kab. Kepulauan Seribu` dan `Kota Jakarta`). SMMS selalu memakai daftar dari API, bukan input bebas.

## 3. Timezone provinsi

EQuran tidak mengirim timezone, jadi SMMS memetakan provinsi:

| Zona | Provinsi |
|---|---|
| `Asia/Jakarta` (WIB) | Seluruh Sumatra, Banten, DKI Jakarta, Jawa Barat/Tengah/Timur, D.I. Yogyakarta, Kalimantan Barat |
| `Asia/Makassar` (WITA) | Bali, NTB, NTT, Kalimantan Tengah/Selatan/Timur/Utara, seluruh Sulawesi |
| `Asia/Jayapura` (WIT) | Maluku, Maluku Utara, Papua, Papua Barat |

Config sync **ditolak** jika timezone kota tidak sama dengan `mosques.timezone`. Ini mencegah
jadwal bergeser satu jam. Jika provinsi tidak ada di daftar, sync tidak tersedia; gunakan
input manual/CSV.

## 4. Desain integrasi SMMS

```text
Dashboard (Phase 4) / API
        │ PUT /sync/config
        ▼
EquranSyncService
  ├── EquranScheduleProvider (Ktor client, HTTPS, timeout, retry)
  ├── sync_month_cache (30 hari)
  ├── validasi (echo bulan/wilayah, 28–31 hari, 5 waktu)
  ├── sync_candidates (NEW/UPDATE/CONFLICT)
  └── approve/reject → prayer_schedules (source=SYNC) + audit
```

- Fetch default: bulan berjalan + bulan berikutnya (±2 bulan ke depan).
- Cache 30 hari per provider/provinsi/kota/bulan; `forceRefresh` melewati cache.
- Semua hasil masuk preview; **tidak ada auto-overwrite** data manual/CSV.
- `autoApproveNew` hanya untuk baris baru bila admin mengaktifkan; konflik selalu butuh
  konfirmasi (`confirmConflicts=true`).
- WorkManager daily hanya jika `autoSync=true`; cache membuat pemakaian API tetap wajar.
- `source=SYNC`, `updatedBy=equran`; audit mencatat nilai lama/baru dan sumber lama.
- Atribusi ditampilkan di status sync dan disiapkan untuk dashboard/TV:
  “Sumber data: EQuran.id — Bimas Islam Kemenag”.

## 5. Konfigurasi via API (sementara sebelum halaman dashboard Phase 4)

Login dulu, simpan cookie dan CSRF:

```bash
BASE=http://IP_TV:8080/api/v1
curl -c cookies.txt -H 'Content-Type: application/json' \
  -d '{"username":"takmir","password":"password123"}' \
  $BASE/auth/login
```

Ambil `csrfToken` dari respons, lalu:

```bash
# Aktifkan EQuran + setujui sumber
curl -b cookies.txt -H "X-CSRF-Token: $CSRF" -H 'Content-Type: application/json' \
  -X PUT -d '{"provider":"EQURAN","province":"Sulawesi Selatan",
             "kabkota":"Kota Makassar","autoSync":false,
             "autoApproveNew":false,"acceptSource":true}' \
  $BASE/sync/config

# Fetch bulan ini + bulan depan (stage saja)
curl -b cookies.txt -H "X-CSRF-Token: $CSRF" -H 'Content-Type: application/json' \
  -X POST -d '{"monthsAhead":1,"forceRefresh":true}' $BASE/sync/schedules

# Lihat diff
curl -b cookies.txt $BASE/sync/preview

# Setujui kandidat (isi daftar id dari preview)
curl -b cookies.txt -H "X-CSRF-Token: $CSRF" -H 'Content-Type: application/json' \
  -X POST -d '{"candidateIds":["..."],"confirmConflicts":false}' $BASE/sync/approve
```

## 6. Endpoint sync

| Endpoint | Fungsi |
|---|---|
| `GET /sync/status` | status provider, lokasi, timezone, error, pending |
| `GET/PUT /sync/config` | baca/simpan konfigurasi |
| `GET /sync/equran/provinces` | proxy daftar provinsi |
| `POST /sync/equran/kabkota` | proxy daftar kabupaten/kota |
| `POST /sync/schedules` | fetch + validasi + stage |
| `GET /sync/preview` | kandidat `NEW`/`UPDATE`/`CONFLICT` |
| `POST /sync/approve` | apply kandidat terpilih dalam transaksi |
| `POST /sync/reject` | tandai kandidat ditolak |

## 7. Kode kesalahan yang perlu ditangani klien

| Kode | Arti |
|---|---|
| `SYNC_NOT_CONFIGURED` | provider/lokasi belum diatur |
| `SOURCE_ACK_REQUIRED` | admin belum menyetujui sumber data |
| `TIMEZONE_MISMATCH` | zona kota ≠ zona profil masjid |
| `PROVIDER_UNAVAILABLE` | jaringan/5xx/rate limit |
| `PROVIDER_DATA_UNAVAILABLE` | wilayah/bulan/tahun tidak tersedia |
| `PROVIDER_PROTOCOL_ERROR` | respons/echo provider tidak valid |
| `INVALID_SYNC_DATA` | hari/waktu tidak lengkap atau tidak valid |
| `SYNC_IN_PROGRESS` | fetch/approve lain sedang berjalan |
| `CONFLICT_REQUIRES_CONFIRMATION` | akan menimpa jadwal manual/CSV |
| `CANDIDATE_NOT_FOUND` | kandidat sudah tidak pending |

## 8. Batasan dan kepatuhan

- Data hanya 2026–2028 dan 34 provinsi saat verifikasi; cakupan dapat berubah.
- Tidak ada SLA/jaminan; provider “as-is”. Selalu sediakan input manual/CSV.
- Cache 30 hari, maksimal dua bulan per sync, WorkManager harian → penggunaan wajar.
- Jangan memanggil API langsung dari browser/TV; gunakan proxy server SMMS.
- Jangan menjual/mendistribusikan data sebagai produk terpisah.
- Tampilkan atribusi EQuran.id/Bimas Islam Kemenag saat menampilkan data hasil sync.
- `imsak`, `terbit`, dan `dhuha` termasuk sync (preview/approval), dan juga dapat diisi manual.

## 9. Referensi

- [https://equran.id/apidev/shalat](https://equran.id/apidev/shalat)
- [https://equran.id/apidev/overview](https://equran.id/apidev/overview)
- [https://equran.id/terms](https://equran.id/terms)
