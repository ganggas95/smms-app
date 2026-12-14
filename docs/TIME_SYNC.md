# Sinkronisasi Waktu TV (NTP/HTTP) & Mode Aman

## 1. Masalah yang diselesaikan

Android TV tanpa RTC/baterai dapat kehilangan waktu setelah listrik mati. Saat TV menyala
kembali, jam sistem bisa mundur jauh (mis. 1970 atau tanggal firmware lama). SMMS memakai jam
tersebut untuk menentukan tanggal jadwal, sehingga jadwal hari itu tidak ditemukan dan TV
menampilkan **"Jadwal shalat belum tersedia"** walaupun data jadwal ada.

SMMS tidak dapat mengubah jam sistem Android tanpa privilege sistem. Karena itu SMMS memakai
**jam aplikasi sendiri (trusted clock)** yang diverifikasi lewat jaringan:

1. SNTP/NTP (UDP 123) ke tiga server publik; hasil diambil berdasarkan median/quorum.
2. Fallback HTTP `Date` header dari endpoint `generate_204` (HTTPS dulu, HTTP bila TLS gagal
   karena jam sistem salah).
3. Fallback manual dari dashboard LAN (browser mengirim `Date.now()`).

Jam aplikasi disimpan sebagai anchor `(instant, elapsedRealtime)`. Setelah anchor ada, SMMS
maju dari jam monotonik, sehingga lompatan jam sistem tidak menggeser jadwal. Seluruh repository,
display, audio, prioritas, low power, auth, dan sync memakai `AppClock` yang sama.

## 2. Status kepercayaan jam

| Status | Arti | Perilaku TV |
|---|---|---|
| `SYNCING` | Baru mulai, belum ada keputusan | Display normal |
| `TRUSTED` | Anchor valid dari NTP/HTTP/manual | Display normal |
| `UNVERIFIED` | Sync gagal, tidak ada bukti jam salah | Display normal, status amber di dashboard |
| `INVALID` | Jam terbukti salah | **Mode aman**: jadwal, countdown, prioritas, audio, media, pengumuman, low power, dan Hijriah ditahan; muncul peringatan |

Jam dianggap `INVALID` bila:

- waktu sistem lebih awal dari `2026-01-01`, atau
- waktu sistem lebih awal lebih dari 1 jam dari sinkronisasi terpercaya terakhir
  (`time.sync.last_success_at`).

Mode aman sengaja tidak menampilkan jadwal "terdekat" atau hasil tebakan. Menampilkan waktu
shalat yang salah lebih berbahaya daripada tidak menampilkannya. Setelah waktu berhasil
disinkronkan, jadwal muncul kembali dalam ±5 detik.

## 3. Trafik keluar

Sinkronisasi otomatis hanya mengirim permintaan waktu, tanpa data masjid atau data pribadi:

- NTP/SNTP: `id.pool.ntp.org`, `time.google.com`, `time.cloudflare.com` (UDP 123).
- HTTP `Date`: `www.google.com`, `cp.cloudflare.com`, `connectivitycheck.gstatic.com`
  (HTTPS/HTTP 80/443).

Saat `TRUSTED` SMMS menyegarkan setiap 6 jam; saat `UNVERIFIED` setiap 2 menit; saat `INVALID`
setiap 60 detik. Sinkronisasi juga dipicu saat jaringan tersedia.

## 4. Dashboard

Buka **Sistem & Audit**. Kartu **Sinkronisasi waktu** menampilkan jam TV, status, sumber,
sinkron terakhir, dan kendala terakhir. Dua tombol tersedia:

- **Sinkronkan otomatis** — memaksa percobaan NTP/HTTP sekarang.
- **Gunakan jam perangkat ini** — memakai jam HP/PC yang membuka dashboard. Pastikan jam
  perangkat tersebut benar. Ini berguna saat TV hanya terhubung ke LAN tanpa internet.

Sinkronisasi manual hanya mengoreksi jam aplikasi SMMS, bukan jam sistem Android. Sesi dashboard
yang dibuat dengan jam lama bisa menjadi tidak valid; login ulang bila diminta.

## 5. Troubleshooting

| Gejala | Tindakan |
|---|---|
| Status `SYNCING` terus | Periksa koneksi internet TV; coba **Sinkronkan otomatis**. |
| Status `UNVERIFIED` | Internet/NTP mungkin diblokir. Coba tombol manual dari HP yang jamnya benar. |
| Status `INVALID` | Jam TV terbukti mundur. Sambungkan internet atau gunakan tombol manual. |
| TV menampilkan "Waktu perangkat belum benar" | Sama seperti `INVALID`; jadwal ditahan agar tidak salah. |
| Sync EQuran gagal karena sertifikat | Jam sistem Android masih salah. Aktifkan tanggal/jam otomatis di Settings TV; sinkronisasi SMMS tidak mengubah jam sistem. |

Jika jaringan memblokir UDP 123, fallback HTTP tetap bekerja. Jika keduanya diblokir, gunakan
sinkronisasi manual dari dashboard.

## 6. Pengujian

1. Matikan waktu otomatis TV, set tanggal salah (mis. 2025-01-01), nyalakan internet, jalankan
   SMMS. `/api/v1/health` (`serverTime`) dan layar TV harus menunjukkan waktu/jadwal yang benar
   dalam ≤20 detik.
2. Cabut listrik TV, nyalakan kembali; ulangi pemeriksaan.
3. Dengan internet diblokir dan jam salah, TV harus menampilkan peringatan waktu, bukan jadwal
   yang salah. Gunakan sinkronisasi manual dari dashboard; jadwal harus pulih ≤5 detik.
4. Pastikan tidak ada warning palsu saat jam sistem benar dan perangkat offline (status
   `UNVERIFIED`, bukan `INVALID`).

## 7. Batasan

- SMMS tidak mengubah jam sistem Android; aplikasi lain dan validasi TLS tetap memakai jam sistem.
- Jam yang salah ke arah depan secara ekstrem dan belum pernah sinkron bisa lolos sebagai
  `UNVERIFIED`; gunakan sinkronisasi manual.
- Anchor hilang saat proses aplikasi/reboot; SMMS memverifikasi ulang setiap start.
- Sinkronisasi manual tidak memperbaiki sesi dashboard yang sudah dibuat dengan jam lama.
