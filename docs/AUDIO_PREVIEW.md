# Pratinjau Audio di TV atau Perangkat

**Status:** Selesai (kandidat rilis berikutnya)<br>
**Sejak:** 2026-12-11<br>
**Halaman dashboard:** `/audio` → tab **Daftar & Unggah Audio**

## 1. Ringkasan

Setiap file audio di perpustakaan memiliki checkbox **Putar di TV** dan tombol **Putar**:

- checkbox **tidak dicentang** → audio diputar di browser/perangkat yang membuka dashboard;
- checkbox **dicentang** → audio diputar di Android TV yang menjalankan server SMMS.

Checkbox hanya memilih target; audio baru berbunyi setelah tombol **Putar** ditekan. Tombol
berubah menjadi **Hentikan** saat file tersebut sedang diputar.

## 2. Perilaku

| Aspek | Perilaku |
|---|---|
| Target default | Perangkat pengguna (checkbox nonaktif) |
| Target per file | Checkbox terpisah untuk setiap asset |
| Jumlah pemutaran | Satu audio pada satu waktu |
| Browser | `<audio>` tersembunyi + stream terautentikasi `/media/assets/{id}/stream` |
| TV | ExoPlayer TV melalui endpoint preview |
| Pindah target | Browser dihentikan sebelum TV; TV dihentikan sebelum browser |
| Halaman ditutup | Browser berhenti; preview TV tetap berjalan sampai dihentikan |
| Status TV | Di-poll setiap ±3 detik selama tab library aktif |
| Persistensi | Tidak ada; pilihan target dan status preview bersifat sesi/in-memory |

## 3. Konflik dengan Audio Terjadwal

- Jika audio terjadwal (azan, iqamah, tarhim, audio pra-shalat, audio prioritas, audio Jumat,
  atau audio Imsak) sedang aktif, permintaan preview TV ditolak dengan **409 Conflict**.
- Jika audio terjadwal mulai saat preview TV berjalan, audio terjadwal **menggantikan** preview;
  status preview menjadi idle.
- Dashboard menampilkan pesan error dari server; audio tidak otomatis dialihkan ke browser.

## 4. API

Semua endpoint memerlukan sesi admin, IP allowlist, dan CSRF untuk mutasi.

### Mulai preview TV

```http
POST /api/v1/media/assets/{id}/play-on-tv
```

Respons sukses `202 Accepted`:

```json
{
  "state": "PLAYING",
  "assetId": "asset-1",
  "title": "Tarhim Subuh",
  "startedAt": 1797000000000,
  "message": null
}
```

Status error:

| Kode | Kondisi |
|---|---|
| `400` | Asset bukan audio |
| `404` | Asset/file tidak ditemukan |
| `409` | Audio terjadwal sedang aktif |
| `503` | Pemutar audio TV belum siap |

### Status preview

```http
GET /api/v1/media/audio-preview
```

```json
{"state":"IDLE","assetId":null,"title":null,"startedAt":null,"message":null}
```

### Hentikan preview

```http
DELETE /api/v1/media/audio-preview
```

Respons `204 No Content`; idempotent.

## 5. Keamanan & Audit

- Hanya asset dari database yang boleh diputar; path/URL tidak diterima dari request.
- Hanya `kind == AUDIO`; sumber harus file lokal yang ada atau URL `http(s)`.
- Audit:
  - `AUDIO_PREVIEW_TV_START` (asset id/title/source type);
  - `AUDIO_PREVIEW_TV_STOP` (asset id/title).
- Tidak ada endpoint streaming baru; browser tetap memakai endpoint stream yang sudah ada.

## 6. Batasan

- Tidak ada antrean/playlist; memulai audio lain menggantikan yang aktif.
- Tidak ada kontrol volume/seek di dashboard; hanya Putar/Hentikan.
- Preview TV tidak menampilkan overlay khusus di layar TV.
- State preview hilang jika aplikasi TV/server restart.
- Pilihan `Putar di TV` tidak disimpan dan kembali nonaktif saat halaman dimuat ulang.
- Perilaku video takeover/low power tidak diubah.

## 7. Pengujian

- `AudioPreviewRoutesTest` (4):
  - start/status/stop + audit;
  - 409 saat audio terjadwal aktif;
  - asset tidak ditemukan/bukan audio/sumber kosong;
  - auth/CSRF.
- Verifikasi manual:
  - browser play/stop;
  - TV play/stop;
  - perpindahan browser ↔ TV;
  - audio terjadwal memblokir/menggantikan preview;
  - file hilang dan server error.
- Gate: 247 unit test, 38 instrumented test, lint, build debug/release, dashboard typecheck/build.
