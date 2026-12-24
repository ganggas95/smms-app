# Pre-Production SMMS V1.7.1 — Google TV

**Tanggal:** 2026-12-24

**Target:** satu masjid, satu perangkat Google TV, local-first

**Status:** siap untuk uji perangkat. Automated gate hijau (412 unit test, lint 0 error, build
debug/release, dashboard typecheck/build, firmware ESP32 v1.3.0 dengan DS18B20). Aturan gambar
Pengajian berubah di 1.7.1: resolusi banner bebas, syaratnya rasio 16:9. Release APK 1.7.1 sudah
ditandatangani dan disalin ke `dist/`; instrumented test dan smoke upgrade perangkat belum
dijalankan ulang untuk 1.7.1. UAT dan soak test perangkat masih harus dilakukan.

Dokumen ini adalah panduan singkat untuk memasang, menguji, dan memutuskan kesiapan
pre-production di TV fisik. Spesifikasi lengkap ada di [SMMS_V1_1.md](SMMS_V1_1.md),
rencana fitur di [SMMS_DEVELOPMENT_PLAN.md](SMMS_DEVELOPMENT_PLAN.md), dan test plan di
[TEST_PLAN.md](TEST_PLAN.md).

---

## 1. Ringkasan kesiapan

| Aspek | Status | Bukti |
|---|---|---|
| Fitur inti FR-001 s.d. FR-016 | Selesai | Matriks §2 |
| Fitur tambahan Phase 6 + tema + SMMS 1.1/1.2/1.3/1.3.1 + 1.4/1.4.1/1.5/1.5.1/1.6/1.7/1.7.1 | Selesai | Matriks §2, [PRAYER_EXTRAS.md](PRAYER_EXTRAS.md), [LOW_POWER.md](LOW_POWER.md), [RAMADHAN.md](RAMADHAN.md), [PENGAJIAN.md](PENGAJIAN.md), [PHASE_6_REPORT.md](PHASE_6_REPORT.md), [DISPLAY_THEMES.md](DISPLAY_THEMES.md), [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md), [ESP32_SOUND_SWITCH.md](ESP32_SOUND_SWITCH.md) |
| Unit test JVM | **412 test, 0 gagal** | `:app:testDebugUnitTest` |
| Instrumented test | **Belum dijalankan ulang untuk 1.7.1** | 10 test Pengajian + migrasi 8→9 terkompilasi; terakhir lulus di 1.4.1 |
| Lint | **0 error** | `:app:lintDebug` |
| Build debug | Berhasil | `app-debug.apk` |
| Build release + R8 | Berhasil | `app-release.apk` (signed) |
| Dashboard typecheck + build | Berhasil | `pnpm build` (tsc + Vite) |
| Smoke test release di emulator TV 4K | **Belum** untuk 1.7.0 | Upgrade 1.4.0→1.4.1 lulus di 1.4.1 |
| Uji perangkat Google TV | **Belum** | Checklist §6 |
| Soak 168 jam | **Belum** | §7 |
| UAT takmir | **Belum** | §9 |

**Kesimpulan:** layak masuk pre-production di perangkat nyata. Jangan dianggap production
final sebelum UAT dan soak test selesai.

---

## 2. Matriks fitur

Legenda: **S** = selesai dan tervalidasi otomatis, **M** = selesai dan perlu validasi manual
di TV fisik.

| ID | Fitur | Status | Bukti / catatan |
|---|---|---|---|
| FR-001 | Profil masjid | S + M | Halaman `/mosque`, API `PATCH /mosque/profile` |
| FR-002 | Jadwal shalat, edit, CSV, riwayat | S + M | `/prayers`, import/export CSV, audit `PRAYER_*` |
| FR-003 | Iqamah + override tanggal | S + M | `/iqamah`, `iqamah_rules`/`iqamah_overrides` |
| FR-004 | Master petugas | S + M | `/officers`, arsip, petugas nonaktif ditolak |
| FR-005 | Penugasan imam/muazin | S + M | `/assignments`, unik per tanggal+shalat, "Belum ditentukan" |
| FR-006 | Jadwal Jumat | S + M | `/friday`, dua Jumat berikutnya di TV |
| FR-007 | Pengumuman | S + M | `/announcements`, periode + prioritas + arsip |
| FR-008 | Display TV | S + M | Jam, Masehi, Hijriah, 5 waktu, countdown, petugas, Jumat, pengumuman |
| FR-009 | Rotasi otomatis | S + M | `RotationEngine`, durasi/urutan di `/display` |
| FR-010 | Prioritas waktu shalat | S + M | PRE_AZAN/AZAN/PRE_IQAMAH/IQAMAH/RECOVERY, screenshot §4 |
| FR-011 | Dashboard LAN | S + M | 16 halaman terautentikasi + setup/login, responsif, sesi + CSRF |
| FR-012 | QR akses | S + M | QR dari IP/port aktif, berubah saat jaringan berubah |
| FR-013 | Offline | S + M | Semua data lokal; sync opsional; display tanpa internet |
| FR-014 | Sync EQuran.id | S + M | Opt-in, preview/approve, konflik, cache 30 hari |
| FR-015 | Backup/restore | S + M | ZIP `.smmsbackup`, checksum, enkripsi opsional, rollback |
| FR-016 | Audit log | S + M | Login, CRUD, backup, restore, sync, tema |
| Phase 6 | Running text, audio pra-shalat, audio prioritas, video/live, YouTube | S + M | `/inspirations`, `/audio`, `/media`; [PHASE_6_REPORT.md](PHASE_6_REPORT.md) |
| 1.1 | Audio penanda azan per shalat + satu penanda iqamah | S + M | `/audio`, `audio_markers`; screenshot §4 |
| 1.1 | Waktu tambahan Imsak/Terbit/Dhuha (opsional, info saja) | S + M | `/prayers`, `auxiliary_times`, toggle TV |
| 1.1 | Mode Jumat: audio sebelum azan, tanpa iqamah, fase khutbah/shalat | S + M | `/friday`, `friday_config`; uji di Jumat |
| 1.1 | Running text khusus Jumat | S + M | `/inspirations`, centang “Jumat saja” |
| 1.2 | Mode hemat daya malam | S + M | `/display`, jadwal mulai/durasi/peredupan, slide sederhana |
| 1.2 | Sync EQuran Imsak/Terbit/Dhuha | S + M | kandidat sync + `auxiliary_times`, preview/approval |
| 1.2 | Satu audio prioritas global | S + M | `/audio`, satu form; backend tetap 5 baris identik |
| Tema | 7 template tampilan, termasuk template layar penuh `SINEMATIK` | S + M | `/display`, `display.theme`, screenshot §4 |
| Countdown | Layar countdown pra-azan/pra-iqamah + wording kustom | S + M | `/display` tab Countdown, `/display/countdown-wording`; [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md) |
| Background | Tema/warna/gambar + peredup | S + M | [DISPLAY_BACKGROUND.md](DISPLAY_BACKGROUND.md) |
| 1.2.3 | Logo masjid upload file + tampil di header TV | S + M | `/mosque`, `POST/DELETE /mosque/logo`, `logo` files |
| 1.2.3 | Audio prioritas Jumat (tarhim) | S + M | `/friday` tab Pengaturan Jumat, `friday_config.audio*` |
| 1.2.3 | Perbaikan layout ticker, kartu Jumat, badge waktu tambahan | S + M | `DisplayScreen.kt`; uji visual TV |
| 1.2.4 | Auto-start lewat SMMS sebagai Home app + fallback boot | S + M | [AUTO_START.md](AUTO_START.md), `/system` status Home |
| 1.2.5 | Slide Jumat tanpa tema/wrapper, dua card vertikal, nama petugas besar | S + M | `DisplayScreen.kt`; uji visual TV |
| 1.2.6 | Audio utama Jumat sebelum tarhim | S + M | `/friday` tab Pengaturan Jumat, `friday.main_audio.*` |
| 1.2.7 | Running text 3 konten acak/hari; sidebar mobile hamburger/X | S + M | `InspirationFormatter.kt`, `Layout.tsx`, `styles.css` |
| 1.2.8 | Deklarasi izin Display over other apps agar SMMS muncul di special app access dan bisa di-allow (bantu fallback boot) | S + M | `AndroidManifest.xml`, [AUTO_START.md](AUTO_START.md) |
| 1.3.0 | Halaman `/ramadhan` dua tab: Petugas Tarawih + Countdown Imsak | S + M | [RAMADHAN.md](RAMADHAN.md), `RamadhanPage.tsx` |
| 1.3.0 | Petugas Tarawih per malam (Imam, Bilal, Do'a, Kultum/Pidato) untuk 29/30 malam | S + M | `/ramadhan`, `ramadhan_officers` |
| 1.3.0 | Slide TV `TARAWIH`: malam ini + malam berikutnya | S + M | `DisplayScreen.kt`, `RamadhanResolver.kt` |
| 1.3.0 | Audio Imsak 20/10/5/tepat waktu + hitung mundur visual | S + M | `/ramadhan`, `AudioEventScheduler.kt`, media kategori IMSAK |
| 1.3.0 | Running text bercentang Ramadhan (digabung dengan teks biasa) | S + M | `/inspirations`, `ramadhan_inspiration_flags` |
| 1.3.0 | Room v7 / backup schema 7 (migrasi 6→7, 29 tabel) | S + D | `DatabaseMigrations.kt`, `BackupTables.kt`, `MigrationTest` |
| 1.3.1 | Tema `SINEMATIK` layar penuh: header 3 zona, chip mode, banner, gear, bar jadwal | S + M | `/display`, [DISPLAY_THEMES.md](DISPLAY_THEMES.md) |
| 1.3.1 | Countdown pra-azan/pra-iqamah dengan wording kustom + placeholder | S + M | tab Countdown, `/display/countdown-wording`, [COUNTDOWN_WORDING.md](COUNTDOWN_WORDING.md) |
| 1.3.1 | Jam header detik + titik dua berkedip; kontras kartu Jumat | S + M | `HeroClock.kt`, `DisplayScreen.kt`, screenshot §4 |
| 1.7.0 | Halaman `/pengajian`: CRUD acara, unggah banner, mode focus | S + M | [PENGAJIAN.md](PENGAJIAN.md), `PengajianPage.tsx`, `/pengajian*` |
| 1.7.0 | Slide TV `PENGAJIAN` full-screen pada tanggal acara | S + M | `PengajianResolver.kt`, `DisplayFrame.kt`, `PengajianBannerScreen.kt` |
| 1.7.0 | Mode fokus pengajian mengalahkan rotasi, fokus shalat, audio otomatis, hemat daya, dan otomatisasi daya ESP32 | S + M | `DisplayViewModel.kt`, `PengajianResolverTest`, `DisplayFrameBuilderTest` |
| 1.7.0 | Validasi banner = resolusi TV persis (`GET /api/v1/system/display`) | S + D | `PengajianImageProcessor.kt`, `TvDisplayResolutionStore.kt` |
| 1.7.0 | Room v9 / backup schema 9 (migrasi 8→9, 31 tabel, tabel `pengajian_events`) | S + D | `DatabaseMigrations.kt`, `BackupTables.kt`, `MigrationTest` |
| 1.7.1 | Aturan gambar banner: resolusi bebas, wajib rasio 16:9 (±2%, min 320×180) | S + M | `PengajianBannerPolicy.kt`, `PengajianImageProcessor.kt`, `PengajianBannerPolicyTest` |
| 1.7.1 | Unggah tidak lagi diblokir saat resolusi TV belum dilaporkan; resolusi TV hanya info + batas pengecilan | S + M | `PengajianRoutes.kt`, `DtoMappers.kt`, `PengajianPage.tsx` |

Catatan: **S** berarti ada test otomatis dan build berhasil; tetap lakukan checklist manual
karena tampilan, audio, remote, dan jaringan hanya bisa divalidasi di perangkat.

---

## 3. Artefak release

| Item | Nilai |
|---|---|
| APK build | `app/build/outputs/apk/release/app-release.apk` |
| APK distribusi | `dist/smms-1.7.1-google-tv.apk` (salinan + `dist/release-info.txt`) |
| applicationId | `com.alhikmah.smms` |
| versionName / versionCode | `1.7.1` / `21` |
| Ukuran | 17.220.427 bytes (±17 MB) |
| SHA-256 APK | `36724f5fbaefa7fe06c0bb172d85ebce7bb9f2b1dd2e969ef0218f9966843d42` |
| Signature | APK Signature Scheme v2, RSA 4096 |
| Alias | `smms` |
| Keystore | `keystore/smms-release.jks` (git-ignored) |
| Properti signing | `keystore.properties` (git-ignored) |
| Certificate SHA-256 | `23:CB:6D:15:9F:B4:B4:75:28:40:AB:93:9D:E9:20:9B:86:C1:EB:31:D7:69:24:ED:EF:B3:2B:3F:ED:83:33:30` |
| Database | Room v9 / backup schema 9 |

Upgrade dari 1.7.0: data, jadwal, audio, pengajian, tema, dan background tetap; database tetap
Room v9 / backup schema 9 tanpa migrasi baru. Upgrade dari 1.6.0 atau lebih lama: database naik ke
Room v9 (migrasi 8→9 hanya menambah tabel `pengajian_events`, tanpa mengubah tabel lama) dan backup
schema menjadi 9 (backup lama schema 3–8 tetap dapat di-restore). APK 1.7.1 kompatibel dengan
firmware ESP32 lama; untuk monitor suhu, flash firmware ESP32 v1.3.0 dan pasang DS18B20 + pull-up
4,7 kΩ. Banner pengajian (rasio 16:9) ikut serta dalam backup `.smmsbackup`, dan banner 16:9 yang
sudah tersimpan tetap tampil tanpa unggah ulang. Tetap buat backup dashboard sebelum memasang APK.

> **PENTING — amankan keystore.** Salin `keystore/smms-release.jks` dan password di
> `keystore.properties` ke tempat aman (password manager + backup offline). Tanpa kunci ini,
> update APK berikutnya tidak bisa dipasang di atas aplikasi yang sudah ada. Jangan commit
> ke git dan jangan gunakan `keystore/debug.keystore` untuk release.

Verifikasi artefak sebelum dipasang:

```bash
$ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
shasum -a 256 app/build/outputs/apk/release/app-release.apk
```

Build release berikutnya otomatis memakai `keystore.properties`. Jika file itu tidak ada,
Gradle tetap bisa build tetapi menghasilkan `app-release-unsigned.apk` yang **tidak bisa
di-install**; Gradle akan memberi peringatan.

---

## 4. Smoke test release yang sudah dilakukan

Dijalankan pada emulator Android TV API 36, layout 4K (3840×2160) dan 1080p.

Catatan: smoke test ini berasal dari rilis 1.2.2. Perubahan 1.2.3–1.3.0 (logo upload, audio Jumat, layout ticker/badge, auto-start Home, layout slide Jumat, running text 3 acak/hari, sidebar mobile, izin overlay, fitur Ramadhan) masih perlu diverifikasi visual dan audio di perangkat.

- APK release terpasang dan launcher berjalan; aplikasi tidak crash.
- Embedded server port 8080, `/api/v1/health` 200, dashboard 200, aset JS/CSS 200.
- PIN setup tampil di TV; setup admin, login, sesi, dan CSRF berhasil.
- Profil masjid, 5 jadwal shalat, petugas, penugasan, pengumuman tersimpan dan langsung
  tampil di TV.
- Countdown berjalan dari waktu absolut; Hijriah tampil.
- Tema `AL_HIKMAH`, `ZAMRUD_NABAWI`, dan `MINIMALIS_SIANG` berubah langsung tanpa restart.
- Priority `MENUJU AZAN` muncul setelah jadwal diubah ke beberapa menit dari sekarang.
- Backup dibuat, diunduh, dan direstore; sesi lama menjadi 401 dan data kembali.
- Export CSV berhasil; audit log mencatat `BACKUP_CREATE`, `BACKUP_RESTORE`, `PRAYER_UPDATE`,
  `DISPLAY_THEME_UPDATE`.
- Audio pra-shalat diputar oleh ExoPlayer/MediaCodec (`AudioTrack` aktif); layar menampilkan
  kartu "Audio sebelum shalat".
- Video takeover diputar oleh ExoPlayer (track video + audio MediaCodec aktif, full-bleed).
- Penanda azan per shalat dan penanda iqamah global berbunyi tepat pada waktunya; durasi file
  mengikuti metadata (maksimum 5 menit).
- Waktu tambahan Imsak/Terbit/Dhuha tampil sebagai strip kecil dan hilang saat toggle dimatikan.
- Mode hemat daya menampilkan slide sederhana yang diredupkan; priority azan/iqamah tetap menang.
- Low power diuji pada release: aktif tepat waktu, end time tampil, priority menimpa, lalu rotasi normal kembali.
- Backup v5 (skema lama) berhasil direstore ke v6; data/API kembali dan tabel baru diisi default. Refresh frame TV setelah restore perlu diverifikasi ulang di perangkat.
- Provider EQuran dapat dihubungi (daftar provinsi diterima); sync tetap nonaktif secara default.
- QR endpoint menghasilkan PNG 512×512.
- Reboot: proses aplikasi dan server otomatis hidup; **display tidak otomatis muncul**
  (lihat §8).
- 1.2.8: izin `SYSTEM_ALERT_WINDOW` terdaftar dan SMMS tampil di daftar "Display over other apps"
  pada emulator TV API 36; toggle bisa di-allow. Uji A/B reboot di emulator: tanpa grant sistem
  mencatat `Background activity launch blocked` dan layar tidak terbuka; dengan grant
  `BootReceiver` berhasil membuka `MainActivity`.
- 1.3.0: automated gate hijau (210 unit test, 38 instrumented test di emulator TV API 36,
  lint, build debug/release, dashboard). Migrasi 6→7 tervalidasi. APK release 1.3.0
  terpasang di emulator TV API 36; `/api/v1/health` melaporkan versi 1.3.0, dashboard HTTP 200,
  dan tidak ada FATAL/ANR. Uji audio nyata 20/10/5/tepat waktu, tampilan 30 malam, dan
  slide Tarawih di TV fisik **belum** dilakukan; lihat checklist §6.F4.

- 1.3.1: automated gate hijau (237 unit test, 38 instrumented test, lint 0 error, build
  debug/release, dashboard). APK release 1.3.1 terpasang di emulator TV API 36;
  `/api/v1/health` melaporkan versi 1.3.1 dan dashboard HTTP 200. Tema Sinematik, countdown
  azan/iqamah dengan wording kustom, detik + titik dua berkedip, dan perbaikan kontras kartu
  Jumat diverifikasi visual di emulator.
- 1.4.1: automated gate hijau (340 unit test, 45 instrumented test, lint 0 error, build
  debug/release, dashboard). Upgrade release 1.4.0→1.4.1 di emulator TV API 36 berhasil;
  `/api/v1/health` melaporkan versi 1.4.1 dan dashboard HTTP 200, tanpa FATAL/ANR.
- 1.5.0: automated gate hijau (367 unit test, lint 0 error, build debug/release, dashboard).
  Instrumented test dan smoke upgrade perangkat **belum dijalankan ulang** untuk rilis ini;
  perlu dilakukan sebelum dianggap production.
- 1.5.1: automated gate hijau (369 unit test, lint 0 error, build debug/release, dashboard,
  firmware ESP32 v1.2.0 RAM 14,0%/Flash 63,5%). Diagnostik reset/brownout ditambahkan.
  Instrumented test dan smoke upgrade perangkat **belum dijalankan ulang** untuk 1.5.1.
- 1.6.0: automated gate hijau (369 unit test, lint 0 error, build debug/release, dashboard,
  firmware ESP32 v1.3.0 RAM 14,0%/Flash 64,1% dengan DS18B20). Monitor suhu box ditambahkan.
  Instrumented test dan smoke upgrade perangkat **belum dijalankan ulang** untuk 1.6.0.

Screenshot:

![First run PIN](assets/preprod-release-first-run.png)
![Dashboard TV dengan data](assets/preprod-release-dashboard.png)
![Tema Zamrud Nabawi](assets/preprod-theme-zamrud.png)
![Tema Minimalis Siang](assets/preprod-theme-minimalis.png)
![Countdown azan](assets/countdown-azan.png)
![Countdown iqamah](assets/countdown-iqamah.png)
![Jam header Sinematik dengan detik](assets/theme-sinematik-clock.png)
![Kartu Jumat tema Sinematik](assets/theme-sinematik-friday.png)
![Priority menuju azan](assets/preprod-priority.png)
![Layout 1080p](assets/preprod-1080p.png)
![Audio pra-shalat di release](assets/preprod-audio.png)
![Video takeover di release](assets/preprod-video.png)
![Waktu tambahan di release](assets/preprod-auxiliary-times.png)
![Penanda azan di release](assets/preprod-azan-marker.png)
![Penanda iqamah di release](assets/preprod-iqamah-marker.png)
![Mode hemat daya di release](assets/preprod-low-power.png)

---

## 5. Persiapan perangkat Google TV

1. **Aktifkan Developer options**
   - Settings → System → About → pilih **Android TV OS build** 7×.
   - Settings → System → Developer options → aktifkan **USB debugging** dan/atau
     **Wireless debugging**.
2. **Hubungkan ADB** (HP/laptop dan TV di LAN yang sama):
   ```bash
   adb connect IP_TV:5555
   adb devices
   ```
   Untuk wireless debugging Android 11+: `adb pair IP_TV:PORT` lalu masukkan kode pairing.
3. **Hapus versi debug** agar tidak berebut port 8080–8090 (debug memakai package
   `com.alhikmah.smms.debug`, jadi bisa berjalan bersamaan dengan release):
   ```bash
   adb uninstall com.alhikmah.smms.debug
   ```
4. **Pasang APK release**:
   ```bash
   adb install -r dist/smms-1.3.0-google-tv.apk
   # atau: adb install -r app/build/outputs/apk/release/app-release.apk
   ```
   Jika muncul `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, APK lama ditandatangani kunci berbeda;
   uninstall dulu (data hilang) atau pasang build dengan kunci yang sama.
5. **Jaringan**
   - TV dan HP di subnet yang sama; matikan AP/client isolation di router.
   - Jangan port-forward 8080 ke internet.
   - IP TV bisa berubah; gunakan DHCP reservation bila perlu.
6. **Waktu dan layar**
   - Aktifkan tanggal/jam otomatis (NTP), timezone `Asia/Makassar` (atau sesuai masjid).
     SMMS juga punya sinkronisasi NTP/HTTP/RTC ESP32 sendiri dan mode aman saat jam terbukti
     salah; detail dan fallback manual ada di [TIME_SYNC.md](TIME_SYNC.md).
   - Matikan screensaver/energy saving, atau aktifkan **Stay awake** di Developer options.
   - Set aplikasi SMMS sebagai favorit di launcher.
7. **Pertama kali**
   - Buka SMMS. PIN setup tampil di kiri atas.
   - Tekan OK/Info di remote untuk melihat URL dashboard dan QR.
   - Buka `http://IP_TV:8080` dari HP, isi PIN, username, dan password.
   - Jika 8080 dipakai, server memakai 8081–8090; URL/QR di TV otomatis mengikuti.

---

## 6. Checklist uji di perangkat

Centang setiap baris; catat tanggal, hasil, dan catatan.

### A. Instalasi dan first-run
- [ ] `adb install -r` sukses, ikon SMMS muncul di launcher.
- [ ] Aplikasi fullscreen, tidak ada action bar/system bar.
- [ ] PIN setup tampil dan URL dashboard benar.
- [ ] Dashboard bisa dibuka dari HP di LAN.
- [ ] Setup admin berhasil; PIN hilang setelah setup.
- [ ] Login/logout berhasil; password salah ditolak.

### B. Profil, jadwal, iqamah
- [ ] Simpan profil masjid; nama/alamat muncul di TV.
- [ ] Unggah logo di Data Masjid; preview tampil dan logo muncul di kiri nama/alamat TV.
- [ ] Hapus logo; TV kembali tanpa logo.
- [ ] Isi 5 jadwal hari ini; TV menampilkan semuanya.
- [ ] Countdown menuju shalat berikutnya akurat ±1 detik.
- [ ] Ubah satu jadwal; TV berubah < 2 detik.
- [ ] Import CSV valid; baris invalid ditolak dengan pesan jelas.
- [ ] Export CSV bulanan berhasil.
- [ ] Ubah interval iqamah; prioritas iqamah mengikuti.

### C. Petugas, penugasan, Jumat, pengumuman
- [ ] Tambah imam/muazin; assign ke shalat hari ini; nama muncul di slide petugas.
- [ ] Tanpa penugasan, TV menampilkan "Belum ditentukan".
- [ ] Petugas nonaktif tidak bisa dipakai untuk penugasan baru.
- [ ] Jadwal Jumat + khatib/imam/muazin/bilal tampil.
- [ ] Pengumuman aktif tampil; yang kedaluwarsa/nonaktif tidak tampil.
- [ ] Pengumuman prioritas tinggi diurutkan lebih dulu.

### D. Tampilan dan rotasi
- [ ] Rotasi berpindah slide sesuai durasi di `/display`.
- [ ] Slide tanpa data dilewati; Prayer Dashboard selalu ada.
- [ ] Ganti tema; TV berubah tanpa restart.
- [ ] Pilih tema `SINEMATIK` dengan latar gambar; header, chip mode, banner, gear, dan bar jadwal bawah tampil sesuai mockup.
- [ ] Jam header `SINEMATIK` menampilkan detik kecil; titik dua utama berkedip tanpa menggeser layout.
- [ ] Label `JUMAT TERDEKAT`/`JUMAT BERIKUTNYA` dan tanggal kartu Jumat terbaca jelas pada tema terang.
- [ ] Tab Countdown menyimpan judul/isi/sumber/ikon; layar pra-azan dan pra-iqamah memakai wording baru.
- [ ] Layar waktu azan/iqamah dan state priority lain tetap memakai tampilan lama.
- [ ] Background tema/warna/gambar + peredup berfungsi.
- [ ] Teks terbaca dari jarak beberapa meter pada 4K dan 1080p.
- [ ] Running text aktif tidak memotong baris/waktu terbawah pada slide jadwal shalat.
- [ ] Slide Jumat menampilkan dua jadwal dengan teks petugas lebih besar dan tanpa running text.
- [ ] Remote OK/Info/Menu membuka overlay QR/status; tidak mengganggu rotasi.
- [ ] Cabut LAN/internet; display, countdown, dashboard lokal tetap berjalan.

### E. Priority waktu shalat
- [ ] Ubah jadwal shalat berikutnya ke **5 menit dari sekarang**.
- [ ] Overlay `MENUJU AZAN` muncul (default PRE_AZAN 10 menit).
- [ ] Pada waktu azan, overlay `WAKTU AZAN` muncul ±2 menit.
- [ ] Setelah azan, `MENUJU IQAMAH`, lalu `WAKTU IQAMAH`, lalu `SHALAT BERJAMAAH`.
- [ ] Setelah recovery, rotasi kembali ke Prayer Dashboard.
- [ ] Kembalikan jadwal asli setelah uji.

### F. Audio, penanda, running text, video
- [ ] Upload 3 MP3; pilih ketiganya untuk audio utama Subuh; audio berikutnya diputar acak
      setelah track sebelumnya selesai, dan berhenti tepat saat azan.
- [ ] Nyalakan “Ulangi sampai azan”; playlist berulang sampai azan. Matikan; berhenti setelah
      track terakhir.
- [ ] Set audio prioritas global dan tarhim Jumat dengan beberapa file; pastikan urutan acak
      dan perpindahan otomatis.
- [ ] Konfigurasi satu file lama tetap berfungsi; backup lama menjadi playlist satu item.
- [ ] Set audio prioritas global (mis. Tarhim); ia menggantikan audio utama di semua shalat.
- [ ] Simpan sekali; cek API memiliki 5 event identik.
- [ ] Set penanda azan per shalat (Subuh–Isya); masing-masing berbunyi tepat saat azan.
- [ ] Set satu penanda iqamah; berbunyi tepat saat iqamah semua shalat.
- [ ] Penanda mengalahkan audio/video yang sedang berjalan.
- [ ] Running text menampilkan tepat 3 konten acak/hari (stabil dalam hari yang sama) dan hilang di slide media/priority/Jumat.
- [ ] Centang “Hanya tampilkan di hari Jumat” pada satu konten; pastikan hanya muncul hari Jumat.
- [ ] Upload MP4; putar sebagai `TAKEOVER`; priority azan tetap di atas video.
- [ ] Direct URL HTTPS berfungsi.
- [ ] YouTube Embed berfungsi (catat error 152/153 bila ada).
- [ ] Volume/audio keluar lewat HDMI TV.

### F3. Mode hemat daya
- [ ] Aktifkan low power dengan mulai 1 menit dari sekarang, durasi 2 menit, peredupan 30%.
- [ ] TV menampilkan slide sederhana (jam, tanggal, shalat berikutnya) tanpa rotasi/video/ticker.
- [ ] Layar terlihat lebih redup dan teks tetap terbaca.
- [ ] Remote OK/Info tetap membuka QR/status.
- [ ] Priority azan/iqamah menimpa low power.
- [ ] Setelah durasi habis, rotasi kembali ke Prayer Dashboard.
- [ ] Restart aplikasi saat low power aktif; mode tetap sesuai jadwal.

### F2. Waktu tambahan dan mode Jumat
- [ ] Isi Imsak, Terbit, Dhuha di `/prayers`; aktifkan toggle dan pastikan strip muncul di TV.
- [ ] Matikan salah satu toggle; baris tersebut hilang tanpa mengubah countdown.
- [ ] Hari Jumat: atur audio utama (mis. 30 menit) dan tarhim (mis. 15 menit); audio utama berganti ke tarhim lalu berhenti saat azan.
- [ ] Hari Jumat: tidak ada iqamah Zuhur; urutan Pre-Azan → Azan → Khutbah → Shalat Jumat.
- [ ] Durasi Pre-Azan 30–60 detik, Azan 5–30 menit, Khutbah 15–20 menit, Shalat 5–10 menit.
- [ ] Petugas Muazin tampil pada Pre-Azan/Azan; Khatib pada Khutbah; Imam pada Shalat.
- [ ] Setelah durasi shalat, kembali rotasi normal tanpa recovery.
- [ ] Background fokus dapat diunggah dengan opacity; tanpa gambar tetap solid tema.
- [ ] Running text Jumat-saja muncul pada hari Jumat dan tidak muncul di hari lain.

### F4. Ramadhan
- [ ] Isi tanggal malam pertama Tarawih + jumlah malam (29/30); tabel Malam 1..N muncul.
- [ ] Isi petugas malam ini + malam berikutnya (Imam, Bilal, Do'a, Kultum/Pidato); simpan sebulan.
- [ ] TV menampilkan slide `PETUGAS TARAWIH` malam ini + malam berikutnya; tanpa petugas slide dilewati.
- [ ] Unggah audio Imsak 20/10/5/tepat waktu; putar preview masing-masing.
- [ ] Atur waktu Imsak beberapa menit dari sekarang; audio berbunyi tepat di titik 20/10/5 dan waktu Imsak.
- [ ] Pastikan penanda azan/iqamah tetap menang bila overlap dengan audio Imsak.
- [ ] Chip Imsak dan hitung mundur muncul di strip waktu tambahan dan layar hemat daya.
- [ ] Centang beberapa teks Ramadhan; teks muncul selama fitur aktif dan hilang saat fitur dimatikan.
- [ ] Matikan fitur Ramadhan; slide, Imsak, dan teks Ramadhan hilang tanpa restart.
- [ ] Restore backup v6; tabel Ramadhan dibersihkan/default dan aplikasi tidak crash.

### G. Sync, backup, audit
- [ ] Sync nonaktif secara default; tidak ada panggilan keluar tanpa opt-in.
- [ ] Aktifkan EQuran, pilih provinsi/kabupaten, fetch, preview (termasuk Imsak/Terbit/Dhuha).
- [ ] Approve/reject kandidat; data manual tidak tertimpa diam-diam.
- [ ] Buat backup; unduh; restore; data dan sesi sesuai.
- [ ] Restore file rusak/versi salah ditolak tanpa merusak data.
- [ ] Audit log mencatat login, perubahan, backup, restore, sync.

### H. Ketahanan perangkat
- [ ] Set SMMS sebagai Home app; reboot TV; SMMS tampil otomatis dan `/system` menunjukkan Home aktif.
- [ ] SMMS muncul di Settings → Apps → Special app access → Display over other apps; toggle bisa di-allow; `adb shell appops get com.alhikmah.smms SYSTEM_ALERT_WINDOW` = `allow`.
- [ ] Revert ke Google TV launcher; reboot; launcher bawaan kembali.
- [ ] Reboot TV: server hidup; buka SMMS, data dan jadwal tetap ada.
- [ ] `adb shell am force-stop com.alhikmah.smms`, buka lagi; data tetap.
- [ ] Cabut listrik saat idle; setelah nyala, DB sehat dan jadwal benar.
- [ ] Matikan tanggal/jam otomatis TV lalu set tanggal salah (mis. 2025-01-01). Jalankan ulang
      SMMS dengan internet: `/system` berubah ke `TRUSTED`, jam dan jadwal hari itu benar.
- [ ] Dengan internet diblokir dan jam salah, TV menampilkan "Waktu perangkat belum benar"
      (bukan jadwal yang salah) dan `clockWarning` aktif di `/system`.
- [ ] Dari dashboard, tombol **Gunakan jam perangkat ini** memulihkan jam dan jadwal TV ≤5 detik.
- [ ] Kembalikan waktu otomatis TV; pastikan tidak ada warning palsu saat offline.
- [ ] Ganti IP (Wi-Fi → Ethernet); URL/QR mengikuti.
- [ ] Port 8080 dipakai aplikasi lain; server pindah ke 8081 dan URL benar.
- [ ] Layar tidak dim/saver saat display berjalan.

### I. Keamanan
- [ ] Dashboard tanpa login → 401.
- [ ] Mutasi tanpa header CSRF → 403.
- [ ] 5 login gagal → 429 sementara.
- [ ] Akses dari luar subnet → 403.
- [ ] Cookie sesi HttpOnly/SameSite=Strict; tidak ada password/token di log.
- [ ] Backup dengan passphrase tidak bisa dibuka tanpa passphrase.

---

## 7. Soak test dan performa

### 7.1 Soak

Lakukan minimal **24 jam** sebelum UAT, lalu **72 jam**, target akhir **168 jam**.

```bash
# awal
adb logcat -c
adb shell dumpsys meminfo com.alhikmah.smms > /tmp/smms-mem-start.txt

# periodik (mis. tiap 6 jam)
adb shell dumpsys meminfo com.alhikmah.smms | grep -E "TOTAL|Native Heap|Dalvik Heap"
curl -s http://IP_TV:8080/api/v1/system/status
adb logcat -d | grep -E "FATAL EXCEPTION|ANR in com.alhikmah.smms" | tail

# akhir
adb shell dumpsys meminfo com.alhikmah.smms > /tmp/smms-mem-end.txt
```

Kriteria lulus:

- Tidak ada crash/ANR.
- Memori stabil (tidak naik terus tanpa batas).
- `/system/status` tetap `databaseHealthy: true`.
- Countdown tetap akurat setelah pergantian hari.
- Display tetap berotasi dan priority tetap muncul.

### 7.2 Performa

```bash
# API P95 kasar (20 request)
for i in $(seq 1 20); do curl -s -o /dev/null -w "%{time_total}\n" \
  http://IP_TV:8080/api/v1/health; done | sort -n | tail -1

# Dashboard load dari HP: ukur dengan DevTools Network
# Update display: catat waktu simpan jadwal → perubahan terlihat di TV
```

Target: API P95 < 500 ms, dashboard < 5 detik, update display < 2 detik, countdown ±1 detik.

---

## 8. Catatan operasional penting

### Auto-start setelah reboot

Android 10+ membatasi peluncuran Activity dari background, dan Android TV/Google TV kembali ke
launcher bawaan setelah reboot. `BOOT_COMPLETED` tetap dijalankan sebagai fallback best-effort,
tetapi tidak dapat menjamin layar tampil.

Sejak 1.2.8 SMMS mendeklarasikan izin **Display over other apps** (`SYSTEM_ALERT_WINDOW`) sehingga
muncul di daftar special app access dan bisa di-allow. Grant izin ini memberi pengecualian
*background activity start* untuk fallback boot:

```bash
# buka halaman izin untuk SMMS
adb shell am start -a android.settings.action.MANAGE_OVERLAY_PERMISSION \
  -d package:com.alhikmah.smms

# cek / grant lewat ADB (fallback bila halaman Settings tidak tersedia)
adb shell appops get com.alhikmah.smms SYSTEM_ALERT_WINDOW
adb shell appops set com.alhikmah.smms SYSTEM_ALERT_WINDOW allow
```

Izin ini tidak membuat SMMS menjadi jendela mengambang, dan bukan jaminan auto-start; lihat
[AUTO_START.md](AUTO_START.md) §3 untuk langkah lengkap dan batasannya (termasuk Android 15+).

**Untuk operasional masjid, jadikan SMMS sebagai Home app/default launcher.** Caranya lewat
Settings TV atau ADB:

```bash
adb shell cmd package set-home-activity --user 0 com.alhikmah.smms/.MainActivity
```

Revert ke launcher bawaan:

```bash
adb shell cmd package set-home-activity --user 0 com.google.android.tvlauncher/.MainActivity
```

Dashboard `/system` menampilkan status Home dan perintah yang sama. Panduan lengkap, verifikasi,
serta fallback OEM/MDM ada di [AUTO_START.md](AUTO_START.md).

Ini adalah batasan platform. Jangan menjanjikan auto-start universal pada semua merek Google TV.

### Jaringan

- Server hanya HTTP di LAN. Jangan expose ke internet.
- IP allowlist hanya menerima loopback, private IPv4, link-local, dan ULA IPv6.
- Guest Wi-Fi dengan client isolation akan memblokir dashboard.

### Media

- Tidak ada transcoding: MP3/M4A/AAC/OGG/Opus dan MP4/WebM/M4V harus didukung ExoPlayer.
- YouTube memakai embed resmi; autoplay bersuara best-effort dan bisa error 152/153.
- Audio memakai hard cut; satu audio utama + satu prioritas per shalat.
- Setelah restore backup lama, data/API benar tetapi frame TV dapat tertahan sampai aplikasi
  dibuka ulang. Verifikasi skenario restore di perangkat sebelum operasional.

### Ramadhan

- Satu konfigurasi Ramadhan aktif pada satu waktu; tidak ada histori multi-tahun.
- Tanggal diisi manual Masehi; tidak ada deteksi Hijriah otomatis.
- Jumlah malam 29 atau 30; default 30. Malam 1 adalah malam pertama Tarawih, Imsak pertama
  pagi berikutnya.
- Audio Imsak memakai kategori media `IMSAK`; hapus aset yang masih dipakai slot akan ditolak.
- Running text memakai mekanisme 3 konten acak/hari; teks Ramadhan digabung dengan teks biasa.
- Restore backup v6 membersihkan tabel Ramadhan; konfigurasi perlu diisi ulang.

### Ukuran APK

Release ±16 MB karena font Google Sans + Amiri dibundel untuk TV dan dashboard. Font
dipakai agar teks Arab dan Latin konsisten; jangan hapus tanpa mengganti tipografi.

---

## 9. UAT takmir

UAT dilakukan bersama pengurus masjid minimal untuk skenario:

1. Setup dan login.
2. Input jadwal satu bulan + CSV.
3. Isi petugas dan penugasan satu minggu.
4. Buat pengumuman dan jadwal Jumat.
5. Ganti tema/background.
6. Jalankan display satu hari penuh, termasuk pergantian waktu shalat.
7. Backup, restore, dan verifikasi data.
8. Simulasi internet putus.
9. Siapkan satu bulan Ramadhan: petugas Tarawih, empat audio Imsak, dan running text Ramadhan.

Catat hasil pada tabel berikut:

| Tanggal | Penguji | Skenario | Hasil | Catatan |
|---|---|---|---|---|
| | | | | |
| | | | | |
| | | | | |

Keputusan Go/No-Go pre-production:

- [ ] Semua item §6 bagian A–H lulus.
- [ ] Soak minimal 24 jam lulus.
- [ ] UAT takmir disetujui.
- [ ] Backup data production dibuat sebelum perubahan.
- [ ] Keystore release diamankan dan didokumentasikan.

---

## 10. Rollback

1. Buat backup terbaru dari dashboard.
2. Untuk kembali ke APK sebelumnya: pasang APK lama dengan keystore yang sama
   (`adb install -r app-release-lama.apk`), atau uninstall lalu install ulang.
3. Jika data rusak: restore `.smmsbackup` lewat dashboard (safety backup otomatis dibuat).
4. Jika server tidak bisa diakses: buka SMMS di TV, cek URL/port di overlay, coba port
   8081–8090, lalu cek firewall/router.

---

## 11. Perintah gate

```bash
# Android
GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew \
  :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease

# Instrumented (butuh emulator/perangkat)
GRADLE_USER_HOME="$PWD/.gradle-user" ./gradlew :app:connectedDebugAndroidTest

# Dashboard
pnpm --dir dashboard-web install --frozen-lockfile
pnpm --dir dashboard-web run typecheck
pnpm --dir dashboard-web run build
```

---

## 12. Pre-release 1.4.0-pre

- Mode fokus full-screen diperluas dari `PRE_AZAN`/`PRE_IQAMAH` ke seluruh state priority:
  `AZAN_TIME`, `IQAMAH_TIME`, `RECOVERY`, `FRIDAY_KHUTBAH`, dan `FRIDAY_SHALAT`.
- Wording tujuh state dapat diedit dari tab **Countdown** dashboard.
- Header, chip mode, banner, dan bar jadwal tidak dirender selama fokus; overlay QR tetap ada.
- Gate: **243 unit test**, 38 instrumented test, lint 0 error, build debug/release,
  dashboard typecheck/build.
- APK pre-release: `1.4.0-pre` / `versionCode 14` (GitHub pre-release, bukan latest stable).
  Ukuran 17.029.535 bytes; SHA-256
  `273834d696c79ce845677e3ab496221abc2a14565bdbebe3d26e376fd8b8c392`.
  Rilis stabil terakhir tetap 1.3.1 di §3.

---

## 13. Rilis stabil 1.4.0 — fokus Jumat, background, preview audio

- Tab **Daftar & Unggah Audio** memiliki checkbox `Putar di TV` per file dan tombol Putar/Hentikan.
- Browser memakai stream audio yang ada; TV memakai endpoint preview khusus.
- Preview TV ditolak saat audio terjadwal aktif dan dihentikan bila audio terjadwal mulai.
- Alur fokus Jumat: Pre-Azan 30–60 detik → Azan → Khutbah → Shalat Jumat; semua durasi diatur di `/friday`.
- Petugas Muazin/Khatib/Imam tampil otomatis pada kartu fokus.
- Background fokus dapat diunggah dengan opacity gambar 0–100 dan opacity panel tengah 0–100;
  default panel 100 (solid).
- Tombol **Tes di TV** menampilkan sampel fokus 10 detik memakai copy/opacity form saat itu.
- Gate rilis: **258 unit test**, 43 instrumented test, lint 0 error, build debug/release,
  dashboard typecheck/build.
- APK stable 1.4.0 / versionCode 15; tag `v1.4.0`; GitHub release stable (latest).
  Ukuran 17.064.323 bytes; SHA-256
  `a9f4939f8da60e5dc6e2f87dfad48ec7968c1d7d179e1995182766a881271fc9`.

---

## 14. Rilis stabil 1.4.1 — waktu TV, running text, playlist audio

- **Sinkronisasi waktu TV**: NTP/HTTP dengan fallback RTC ESP32 dan trusted app clock; mode aman
  `Waktu perangkat belum benar` saat jam terbukti salah; sinkronisasi manual dari dashboard LAN.
- **Running text**: ukuran teks diperbesar dan tulisan Arab serta sumber dibuat bold.
- **Playlist audio**: hingga 20 file per slot untuk audio utama per shalat, audio prioritas
  global, audio utama Jumat, dan tarhim; urutan acak, lanjut otomatis, loop sampai azan.
- **Database**: Room 7→8 (`audio_playlist_tracks`); backup schema 8. Konfigurasi satu file lama
  menjadi playlist satu item saat migrasi/restore.
- **Kontrol daya sound system via ESP32** kini tersedia di stable 1.4.1.
- Gate rilis: **340 unit test**, 45 instrumented test, lint 0 error, build debug/release,
  dashboard typecheck/build.
- APK stable 1.4.1 / versionCode 16; tag `v1.4.1`; GitHub release stable (latest).
  Ukuran 17.133.723 bytes; SHA-256
  `ae7289914ba7a96b82e8946d2a66b782e99fbccc265142fbd4f334838fc65179`.

---

## 15. Rilis stabil 1.5.0 — otomatisasi daya dan RTC

- **Otomatisasi daya amplifier ESP32**: relay nyala X detik sebelum audio pertama tiap shalat
  (0–3600 detik, default 60) dan mati setelah jendela shalat selesai; perintah mati ditunda
  selama audio masih diputar. Mematikan manual pada sesi yang sama tidak memicu auto-on ulang
  sampai sesi shalat berikutnya. Tombol manual tetap tersedia.
- **RTC ESP32**: RTC perangkat menjadi sumber/fallback waktu TV; SMMS dapat menulis balik waktu
  terpercaya ke RTC. Memerlukan firmware ESP32 yang mendukung endpoint `/time`.
- **Dashboard**: kartu **Otomatisasi daya** di halaman **Daya & Sound System**, endpoint
  `GET/PUT /api/v1/power/automation`.
- **Database**: tetap Room v8 / backup schema 8; tidak ada migrasi baru.
- Gate rilis: **367 unit test**, lint 0 error, build debug/release, dashboard typecheck/build.
  Instrumented test dan smoke upgrade perangkat **belum dijalankan ulang** untuk 1.5.0.
- APK stable 1.5.0 / versionCode 17; ukuran 17.167.067 bytes; SHA-256
  `746c14637da3b43f685b81a914d0f46500e376a0bada2fc04592b65917d0e3ef`.

---

## 16. Rilis stabil 1.5.1 — diagnostik reset/brownout ESP32

- **Firmware ESP32 v1.2.0** mengirim `resetReason`, `resetReasonCode`, `bootCount`, dan
  `brownoutCount` lewat `/status`. Nilai boot/brownout disimpan di NVS `smms-pwr`; NVS hanya
  ditulis sekali per boot.
- Serial Monitor 115200 menampilkan `[boot] reason=... bootCount=... brownoutCount=...`.
- **Dashboard** halaman **Daya & Sound System** menampilkan kartu **Diagnostik mikrokontroler**:
  reset terakhir, jumlah boot, jumlah brownout, dan uptime. Reset `BROWNOUT` memunculkan
  peringatan untuk memeriksa catu 5 V/3,3 V, koil relay, dan jalur kontaktor.
- **Kompatibel mundur**: firmware lama tetap bekerja; dashboard menampilkan keterangan agar
  firmware diperbarui. Firmware baru tetap kompatibel dengan APK lama.
- **Database**: tetap Room v8 / backup schema 8; tidak ada migrasi baru.
- Gate rilis: **369 unit test**, lint 0 error, build debug/release, dashboard typecheck/build,
  firmware ESP32 v1.2.0 build OK. Instrumented test dan smoke upgrade perangkat **belum
  dijalankan ulang** untuk 1.5.1.
- APK stable 1.5.1 / versionCode 18; ukuran 17.167.847 bytes; SHA-256
  `04ac6a76c283bb18bd5998e93dd5a7c4ba1f5deb24358972d7fc5d7067dabf60`.

---

## 17. Rilis stabil 1.6.0 — monitor suhu DS18B20

- **Firmware ESP32 v1.3.0** membaca DS18B20 secara non-blocking di GPIO4 (pull-up 4,7 kΩ ke
  3,3 V) dan mengirim `tempSensorEnabled`, `tempSensorReady`, `tempSensorCount`,
  `tempSensorAddress`, `tempC`, `tempValid`, `tempUpdatedSec`, `tempStatus`, `tempWarnC`,
  `tempCriticalC` lewat `/status`.
- **Status suhu**: `OK`, `WARN`, `CRITICAL`, `NO_SENSOR`, `DISABLED`, `STALE`, `UNKNOWN`. Nilai
  valid terakhir tetap tampil dengan umur data bila pembacaan gagal.
- **Dashboard** halaman **Daya & Sound System** menampilkan kartu **Suhu & sensor DS18B20**
  dengan nilai °C, badge status, jumlah/alamat sensor, umur pembaruan, dan saran ventilasi/fan.
- **LCD** menampilkan halaman suhu (`TEMP: 34.5C`) bergantian dengan status relay dan IP.
- **Database**: tetap Room v8 / backup schema 8; tidak ada migrasi baru.
- Gate rilis: **369 unit test**, lint 0 error, build debug/release, dashboard typecheck/build,
  firmware ESP32 v1.3.0 build OK (RAM 14,0%, Flash 64,1%). Instrumented test dan smoke upgrade
  perangkat **belum dijalankan ulang** untuk 1.6.0.
- APK stable 1.6.0 / versionCode 19; ukuran 17.168.667 bytes; SHA-256
  `c67d2dbf9c9c8e45e8313af4734ee6f1fb48a77f27fed96a0cf6c152b58159a2`.

---

## 18. Rilis stabil 1.7.0 — pengajian & banner digital

- **Halaman `/pengajian`**: CRUD acara pengajian (judul, tanggal, jam mulai–selesai, mode focus,
  aktif/nonaktif) plus unggah/hapus banner per acara; badge **Resolusi TV** menampilkan resolusi
  TV yang dilaporkan aplikasi beserta waktu pelaporan.
- **Slide TV `PENGAJIAN`**: banner tampil full-screen tanpa header/running text pada tanggal acara
  dan ikut rotasi (durasi bawaan 20 detik, diatur di **Tampilan TV** → Rotasi Slide).
- **Mode fokus pengajian**: selama rentang waktu acara dengan mode focus aktif, banner menjadi
  fokus utama dan mengalahkan seluruh slide rotasi, layar mode fokus shalat
  (pra-azan/azan/iqamah/recovery/Jumat), semua audio otomatis (pra-azan/Azan/Iqamah/Imsak), serta
  mode hemat daya malam ([PENGAJIAN.md](PENGAJIAN.md)).
- **Override otomatisasi daya**: selama fokus, TV tidak mengirim perintah ON/OFF otomatis ke
  relay ESP32 dan relay dibiarkan pada kondisi terakhir, sehingga sound system pengajian tetap
  dapat dipakai.
- **Validasi resolusi banner**: banner wajib beresolusi **sama persis** dengan resolusi TV yang
  terdeteksi (`resources.displayMetrics` → `GET /api/v1/system/display`); banner 4K ditolak pada
  TV 1080p dan bukan diperkecil diam-diam. Bila resolusi belum terdeteksi, unggah ditolak dengan
  pesan yang menjelaskan cara memicu pelaporan. **(Digantikan di 1.7.1 — lihat §19.)**
- **Database**: Room 8→9 (migrasi 8→9 menambah tabel `pengajian_events` dengan indeks
  `event_date`); backup schema 9. File banner disimpan di `filesDir/pengajian/` dan ikut
  backup/restore `.smmsbackup`.
- Gate rilis: **405 unit test**, lint 0 error, build debug/release, dashboard typecheck/build,
  firmware ESP32 v1.3.0 build OK. Instrumented test (migrasi 8→9, prosesor gambar, repository
  banner) **terkompilasi namun belum dijalankan**; smoke upgrade perangkat **belum dijalankan ulang**
  untuk 1.7.0.
- Rilis ini sekaligus meng-commit pekerjaan 1.5.0–1.6.0 yang sebelumnya belum masuk git
  (otomatisasi daya ESP32, RTC ESP32 sebagai sumber waktu, diagnostik reset/brownout, monitor suhu
  DS18B20) beserta dokumentasinya.
- APK stable 1.7.0 / versionCode 20; ukuran 17.220.195 bytes; SHA-256
  `b590116a07d99c3011e9431398b41c030519e3dd61fe991079781e8823743711`.

---

## 19. Rilis stabil 1.7.1 — banner rasio 16:9, resolusi bebas

- **Aturan gambar baru**: resolusi banner **tidak lagi dikunci**. Semua resolusi diterima selama
  rasionya **16:9** (±2%, minimum 320×180), karena 16:9 adalah bentuk layar TV dan itu yang
  membuat banner tampil penuh. Contoh diterima: 1280×720, 1600×900, 1920×1080, 2560×1440,
  3840×2160. Contoh ditolak: 1920×1200 (16:10), 1440×1080 (4:3), 1080×1920 (9:16), 2560×1080
  (ultrawide), 200×112 (terlalu kecil).
- **Pengecilan otomatis**: gambar 16:9 yang lebih besar daripada layar TV dikecilkan ke resolusi
  TV (mis. 3840×2160 di TV 1080p → tersimpan 1920×1080). Tanpa resolusi TV, gambar dibatasi 3840
  piksel sisi terpanjang. Gambar yang lebih kecil tidak diperbesar. Tidak ada crop.
- **Validasi klien + server**: dashboard menampilkan ukuran terpilih dan status rasio sebelum
  menyimpan (umpan balik instan, tanpa membaca resolusi TV); server tetap otoritatif dan menolak
  dengan pesan `Rasio gambar W×H (1,60:1) tidak didukung. TV masjid 16:9 — unggah banner rasio
  16:9 (mis. 1920×1080, 1280×720, 3840×2160).`
- **Resolusi TV jadi informasi**: badge **Resolusi TV** dan `GET /api/v1/system/display` tetap
  ada, tetapi tidak lagi memblokir unggah saat TV belum pernah melaporkan resolusinya; nilainya
  dipakai sebagai batas pengecilan gambar.
- **Kebijakan murni & teruji**: `PengajianBannerPolicy` (`domain/display`) menjadi satu sumber
  aturan rasio, dipakai prosesor gambar dan diuji di JVM.
- **Database**: tetap Room v9 / backup schema 9; tidak ada migrasi baru. Banner lama (16:9) tetap
  valid tanpa unggah ulang.
- Gate rilis: **412 unit test**, lint 0 error, build debug/release, dashboard typecheck/build,
  firmware ESP32 v1.3.0. Instrumented test (rasio/downscale/EXIF pada prosesor gambar, repository
  banner, migrasi 8→9) **terkompilasi namun belum dijalankan**.
- **APK 1.7.1 sudah dibangun dan ditandatangani** (APK Signature Scheme v2): `dist/smms-1.7.1-google-tv.apk`,
  17.220.427 bytes, SHA-256 `36724f5fbaefa7fe06c0bb172d85ebce7bb9f2b1dd2e969ef0218f9966843d42`,
  dengan `dist/release-info-1.7.1.txt` dan `dist/release-notes-1.7.1.md` (§3).
