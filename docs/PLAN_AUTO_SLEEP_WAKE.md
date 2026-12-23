# Rencana Pengembangan — Auto Sleep & Wake Android TV

**Status:** Draft perencanaan (belum implementasi)  
**Dokumen sumber:** [PRD Auto Sleep & Wake](PRD_Auto_Sleep_Wake_Android_TV_Masjid.md)  
**Baseline:** SMMS 1.4.1, `minSdk 28`, `targetSdk 37`  
**Tanggal:** 18 Desember 2026

Dokumen ini menganalisis PRD terhadap kode yang ada dan memberi rencana implementasi yang
realistis. Beberapa janji di PRD tidak dapat dijamin oleh API publik Android; koreksinya ditandai
di §2 dan perlu disetujui sebelum implementasi. Fitur ini menyentuh supply daya TV, jam, audio,
izin sistem, dan boot—bukan sekadar halaman pengaturan baru.

---

## 1. Ringkasan

Fitur layak dikerjakan dan sebagian besar kebutuhan intinya dapat dipenuhi. Rekomendasi utamanya:

1. **Pisahkan dua klaim.** Mode *Hardware Sleep* memakai `DevicePolicyManager.lockNow()`, yaitu
   mengunci/mematikan tampilan perangkat. Ini **bukan** perintah mematikan daya TV. TV baru ikut
   mati bila perangkat mendukung dan mengonfigurasi HDMI-CEC. Mode *Soft Sleep* adalah layar
   hitam di dalam aplikasi; TV tetap menyala dan panel tetap mendapat daya.
2. **Jangan mengandalkan jam sistem untuk penjadwalan.** SMMS sudah punya `AppClock` yang dapat
   berbeda dari jam Android. Alarm harus dihitung terhadap `AppClock` dan dijadwalkan ulang saat
   jam dikoreksi, bukan sekadar memakai `AlarmManager` dengan waktu dinding.
3. **Boot-time auto-start tetap best-effort.** `BootReceiver` sudah ada, tetapi Android membatasi
   peluncuran Activity dan foreground service dari latar belakang. Jalur andal adalah menjadikan
   SMMS sebagai Home app, seperti yang sudah dijelaskan di [AUTO_START.md](AUTO_START.md). Fitur
   tidur tidak boleh menambah janji yang lebih kuat dari itu.
4. **UI TV native wajib untuk permintaan izin dan uji coba.** Saat ini pengelolaan dilakukan lewat
   dashboard web; layar TV hanya menampilkan display dan overlay QR/status. Mengaktifkan Device
   Admin dan menguji mode tidur harus bisa dilakukan dengan remote karena dashboard ponsel/LAN
   tidak dapat memberikan izin tersebut.
5. **Gunakan mekanisme yang sudah ada, jangan duplikasi.** Mode Hemat Daya malam, pengaturan
   `app_settings`, `AppClock`, audit, dan `BootReceiver` harus diintegrasikan. Tidak perlu tabel
   Room atau migrasi baru bila konfigurasi disimpan di `app_settings`.

**Cakupan MVP yang diusulkan:** toggle aktif, jam tidur/bangun, 7 malam operasional, pengecualian
Ramadhan, mode hardware/soft, wizard admin, penjadwalan exact alarm, auto-wake, penanganan boot/
perubahan jam, tombol uji 10 detik, antarmuka D-Pad, dan integrasi audio serta mode hemat daya.
Dashboard web untuk mengatur jadwal ini dapat ditambahkan setelah TV-native terbukti.

---

## 2. Analisa PRD terhadap kode saat ini

| Topik | PRD / asumsi | Fakta di repositori | Konsekuensi untuk rencana |
|---|---|---|---|
| Versi Android | Minimal Android 8.0 (API 26) | `app/build.gradle.kts` sudah `minSdk 28` (Android 9) | Pertahankan 28. Menurunkan ke 26 adalah pekerjaan kompatibilitas tersendiri dan perlu uji perangkat tambahan. |
| Auto-start | `BOOT_COMPLETED` akan membuka aplikasi | `BootReceiver` sudah ada, tetapi [AUTO_START.md](AUTO_START.md) menjelaskan BAL dan batasan foreground service Android 15 | Perluas receiver untuk menjadwalkan ulang dan mengevaluasi jendela tidur. Keberhasilan membuka layar tetap bergantung pada Home app/OEM. |
| Izin | `BIND_DEVICE_ADMIN` tercantum sebagai izin aplikasi | `BIND_DEVICE_ADMIN` adalah izin pada `receiver` Device Admin, bukan `<uses-permission>` | Tambahkan `DeviceAdminReceiver` yang dilindungi izin itu, `device_admin.xml`, dan wizard aktivasi. Tidak ada izin runtime biasa untuk admin. |
| Exact alarm | Cukup deklarasikan `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | Belum ada izin exact alarm; target 37. `USE_EXACT_ALARM` dibatasi kebijakan Play untuk aplikasi alarm/kalender. | Gunakan `SCHEDULE_EXACT_ALARM`, cek `canScheduleExactAlarms()`, dan tampilkan keadaan izin. Jangan jadikan `USE_EXACT_ALARM` dasar implementasi. Pada Android TV, layar special access dapat tidak tersedia; siapkan panduan ADB. |
| Jam | Alarm berbasis jam dinding | SMMS memakai `AppClock` yang dapat dikoreksi NTP/HTTP/manual, terpisah dari jam sistem. Anchor-nya hanya di memori dan hilang saat proses mati/reboot | Scheduler harus memakai selisih waktu terhadap `AppClock` (alarm `ELAPSED_REALTIME_WAKEUP`), mendengarkan koreksi jam, dan mempertahankan anchor tervalidasi lintas process death. Tanpa ini, skenario pemadaman listrik di PRD tidak terpenuhi. |
| UI pengaturan | Menu pengaturan D-Pad di dalam aplikasi | Layar TV hanya `DisplayScreen`; konfigurasi dilakukan lewat dashboard web. Overlay remote saat ini hanya status/QR dan tidak focusable | Perlu layar/sheet Compose TV native lengkap dengan focus state, input waktu tanpa keyboard, dan tombol uji. Ini permukaan UI baru terbesar setelah scheduler. |
| Hardware sleep | `lockNow()` mematikan sinyal layar dan perangkat ke standby | Belum ada Device Admin. `lockNow()` mengunci layar; hasil pada TV/STB bergantung OEM. Mematikan panel TV memerlukan dukungan CEC | Mode ini harus diuji di perangkat nyata sebelum klaim fitur. Sediakan panduan HDMI-CEC; jangan menjanjikan TV benar-benar off. |
| Soft sleep | Overlay hitam, matikan audio, brightness minimum | `FLAG_KEEP_SCREEN_ON` sudah dipakai. Brightness window bisa diabaikan di TV; brightness panel tidak dapat diatur tanpa izin/vendor | Overlay hitam adalah efek utama. Audio harus dihentikan, tetapi jangan memotong audio yang sedang berjalan. Jangan klaim penghematan daya panel untuk mode ini. |
| Mode Hemat Daya | Tidak disebut di PRD | Sudah ada mode hemat daya malam (default 00:00–06:00) yang hanya meredupkan tampilan dan **tetap memutar audio** | Ada tumpang tindih jendela dan aturan audio yang berbeda. Tentukan prioritas, tampilkan peringatan, dan pastikan sleep menutup low power. |
| Audio | Soft sleep menonaktifkan sementara audio/adzan | Audio/video diputar dari `MainActivity` berdasarkan frame display | Sleep yang mulai saat azan/prioritas berlangsung berisiko memotong audio. Perlu aturan deferral, pembersihan playback, dan pengujian per jenis audio. |
| Lock screen | Wake dengan `setShowWhenLocked` | Bila TV/perangkat memakai PIN/pola, aplikasi tidak dapat membuka kunci aman otomatis | Deteksi `KeyguardManager.isDeviceSecure()` dan beri peringatan. Perangkat signage harus tanpa lock screen aman. |
| Restore backup | Tidak disebut di PRD | `app_settings` termasuk tabel yang di-backup/restore | Restore dapat mengaktifkan jadwal di perangkat baru. Scheduler harus direkonsiliasi setelah restore dan memeriksa izin perangkat saat ini. |
| Pengujian | Metrik 98% dan konfigurasi <2 menit | Belum ada telemetry/event scheduler; perangkat keras tidak dapat diverifikasi dari kode | Tambahkan log event lokal (terjadwal, aktual, latensi, hasil) dan lakukan uji pengguna dengan remote. Angka 98% hanya berlaku pada model perangkat yang lolos uji. |

Fakta lain yang relevan:

- `minSdk 28` berarti flag Android 8.0 yang lebih baru boleh dipakai; PRD API 26 tidak perlu.
- `MainActivity` memakai `singleTask`, sehingga wake intent akan masuk ke `onNewIntent()` pada
  instance yang sudah ada. Flag `setTurnScreenOn`/`setShowWhenLocked` harus diterapkan di jalur
  itu juga, bukan hanya `onCreate()`.
- `WAKE_LOCK` belum dideklarasikan. Battery optimization exemption sebaiknya tidak diwajibkan:
  exact alarm + penjadwalan ulang + wake lock terbatas lebih tepat. Bila tetap dibutuhkan,
  tampilkan status/panduan alih-alih memaksa pengguna memberi izin yang tidak dapat ditarik.
- Key `display.blanking.mode` sudah ada tetapi tidak digunakan. Jangan diam-diam mengubah
  artinya untuk sleep; gunakan konfigurasi baru yang jelas.

---

## 3. Keputusan produk yang perlu disetujui

Rekomendasi berikut dipakai sebagai default rencana ini. Bila produk memilih lain, ruang lingkup
dan pengujian perlu disesuaikan.

| # | Keputusan | Rekomendasi |
|---|---|---|
| 1 | Arti mode "Hardware Sleep" | Ubah copy menjadi "Tidur perangkat (Admin)" dan jelaskan bahwa TV ikut mati tergantung HDMI-CEC. Mode layar hitam disebut "Layar hitam (aplikasi)". |
| 2 | Mode default | **Soft** sebagai default; Hardware ditandai direkomendasikan dan baru aktif setelah wizard admin. Ini menghindari fitur gagal total pada STB yang menolak Device Admin. |
| 3 | Arti "malam Jumat" dan pengecualian hari | Simpan pengecualian berdasarkan **tanggal mulai jendela tidur**, bukan nama malam. UI wajib menampilkan contoh konkret, mis. "Mulai Senin 21:30 → Selasa 03:45". Jangan memakai label "Jumat" tanpa penjelasan. |
| 4 | Audio saat jadwal tiba | Jangan memotong audio azan/iqamah/prioritas yang sedang diputar. Tunda tidur sampai audio selesai. Selama tidur, jangan mulai audio baru. |
| 5 | Mode Hemat Daya saat overlap | Saat tidur, sleep mengalahkan low power. Di luar tidur, low power tetap berlaku. Jika jendela low power melampaui waktu bangun, beri peringatan saat menyimpan; jangan mengubah konfigurasi low power secara diam-diam. |
| 6 | Keluar paksa dari soft sleep | Sediakan gestur remote yang disengaja (mis. tahan Back ±2 detik): lewati sisa jendela tidur ini. Hardware sleep mengandalkan tombol daya/unlock sistem. |
| 7 | Izin dicabut setelah jadwal disimpan | Jangan memanggil `lockNow()` bila admin tidak aktif. Jangan klaim sukses; catat kegagalan dan tampilkan status. Fallback otomatis ke Soft tidak dilakukan tanpa persetujuan eksplisit pengguna. |
| 8 | Sumber konfigurasi | TV native untuk MVP. Mirror di dashboard web menyusul setelah arsitektur dan pengujian stabil. Bila nanti ditambahkan, keduanya wajib memakai use case/repository yang sama. |
| 9 | Pengecualian Ramadhan | Masukkan sebagai checkbox MVP yang membaca `RamadhanConfig`. Malam Ramadhan ditentukan dari `firstNightDate` + `effectiveNights`, bukan dari rentang siang `isActiveOn()`. |
| 10 | Penyimpanan jadwal saat jendela aktif | Perubahan jadwal tidak langsung menidurkan TV. Jadwal baru berlaku pada batas waktu berikutnya. Evaluasi "sekarang sedang dalam jendela" hanya dilakukan saat boot/rekonsiliasi, atau lewat tombol Uji Coba. Ini mencegah TV tiba-tiba mati ketika takmir selesai menyimpan. |
| 11 | Uji coba | Tombol 10 detik memakai jalur eksekusi nyata. Tolak uji coba saat jendela tidur aktif atau audio prioritas sedang berjalan. Jangan mengubah jadwal permanen. |

---

## 4. Cakupan

### 4.1 MVP

- Toggle aktif/nonaktif; jam tidur dan bangun format 24 jam.
- Pilihan mode: Soft (overlay) dan Hardware (Device Admin).
- Pilihan malam operasional dan pengecualian Ramadhan.
- Wizard satu kali untuk Device Admin; status izin exact alarm dan admin yang dapat dicek ulang.
- Penjadwalan exact alarm, auto-wake, dan eksekusi yang tahan process death tanpa mengorbankan jam aplikasi.
- Reschedule setelah boot, update paket, perubahan jam/zona, pencabutan/pemberian izin, restore backup, dan perubahan konfigurasi.
- Evaluasi saat boot: bila boot terjadi di dalam jendela tidur, coba masuk sleep setelah jam tervalidasi (dengan batasan platform di §2).
- Tombol **Uji Coba Sleep Sekarang (10 Detik)**.
- Layar pengaturan native yang dapat dioperasikan penuh dengan D-Pad.
- Integrasi audio/video, mode hemat daya, dan status diagnostik minimum.
- Dokumentasi operasional + panduan HDMI-CEC + recovery.

### 4.2 Ditunda / di luar MVP

- **Ditunda:** halaman dan API dashboard untuk jadwal tidur; URL/preset; pengecualian tanggal individual di luar Ramadhan; laporan agregat.
- **Di luar cakupan:** menyalakan/mematikan panel TV lewat CEC dari aplikasi, mengubah brightness panel, membuka secure lock screen, menjamin auto-start semua OEM, dan menjadikan SMMS Device Owner.
- **Bukan tujuan:** fitur ini tidak menghentikan server, dashboard, atau sinkronisasi waktu saat soft sleep; jangan mematikan komponen inti tersebut hanya untuk menghemat daya.

---

## 5. Arsitektur yang diusulkan

```text
  TV-native settings UI  (Compose, D-Pad)        [dashboard mirror: nanti]
                    │
                    ▼
          SleepSettingsRepository/USecase
            (validasi + audit + app_settings)
                    │
                    ▼
              SleepCoordinator ◄──── AppClock / TimeSync (trust + koreksi)
          ┌─────────┼──────────────┐
          ▼         ▼              ▼
  AlarmScheduler  SleepMode    Boot/Time receivers
  (next boundary)  Controller
                    ├── Soft  → overlay hitam + hentikan media
                    ├── Hardware → DeviceAdminReceiver.lockNow()
                    └── Wake  → wakelock terbatas + bring MainActivity
                               + setTurnScreenOn/showWhenLocked
```

### 5.1 Data dan persistensi

Simpan satu snapshot JSON di `app_settings`, misalnya key `sleep.schedule`, agar perubahan jam dan
mode tidak tersimpan setengah jalan:

```json
{
  "version": 1,
  "enabled": false,
  "sleepTime": "21:30",
  "wakeTime": "03:45",
  "mode": "SOFT",
  "nights": [1, 2, 3, 4, 5, 6, 7],
  "skipRamadhan": false
}
```

- `nights` memakai nomor ISO (Senin = 1) untuk **tanggal mulai** jendela tidur. UI harus memberi
  pratinjau tanggal/waktu nyata.
- Default `enabled=false`, sehingga update aplikasi tidak mengubah perilaku TV yang sudah berjalan.
- `mode` default `SOFT`. Nilai yang tidak dikenal, JSON rusak, atau waktu tidak valid harus
  menghasilkan status error dan jadwal nonaktif—jangan pernah menjalankan jadwal parsial.
- `wakeTime` yang lebih besar dari `sleepTime` berarti bangun di hari yang sama; bila lebih kecil,
  bangun keesokan harinya. `sleepTime == wakeTime` ditolak.
- `skipRamadhan=true` mengecualikan jendela yang tanggal mulainya adalah malam Ramadhan menurut
  `RamadhanConfig`. Bila konfigurasi Ramadhan belum diisi, opsi ini tidak berpengaruh dan harus
  dijelaskan di UI.
- Tidak perlu skema/tabel baru. Tambahkan default lewat `ensureContentDefaults()` dan tetap
  sediakan fallback ketika key belum ada pada instalasi lama. Jangan andalkan seeder awal saja.
- Backup sudah mencakup `app_settings`; setelah restore panggil rekonsiliasi jadwal. Izin admin
  tidak ikut di-restore.

### 5.2 Domain murni

Buat model dan kalkulasi tanpa dependensi Android agar bisa diuji cepat:

- `SleepSchedule`, `SleepMode`, validasi konfigurasi.
- `SleepPlanner`: menghitung batas tidur/bangun berikutnya, jendela aktif, malam yang dilewati,
  termasuk jendela melewati tengah malam, hari yang dipilih, dan pengecualian Ramadhan.
- `SleepPolicy`: keputusan `Normal / LowPower / Sleep / Wake`, ditambah masukan sesaat
  (audio aktif, override manual, sesi uji).
- Kebijakan deferral audio harus dapat diuji tanpa `MediaPlayer`.

Gunakan `AppClock` (bukan `System.currentTimeMillis` langsung) untuk semua perhitungan domain.

### 5.3 Penjadwalan dan jam

- Jadwalkan **satu batas berikutnya** pada satu waktu, bukan dua alarm terpisah yang bisa basi.
  Saat alarm terpicu, coordinator mengeksekusi transisi lalu menjadwalkan batas berikutnya.
- Hitung `triggerElapsed = nowElapsed + (targetInstant - appClock.now())`, lalu gunakan
  `setExactAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, triggerElapsed, pendingIntent)`.
  Jangan gunakan RTC untuk target jadwal; jam dinding Android dapat berbeda dari `AppClock`.
- Gunakan `PendingIntent` immutable dan explicit component, plus token/versi jadwal di extras.
  Receiver harus menolak alarm dengan token yang sudah tidak berlaku.
- Semua alarm normal memiliki request code tetap; uji coba memakai PendingIntent terpisah agar
  tidak menimpa jadwal. Batalkan alarm lama saat jadwal berubah atau dinonaktifkan.
- Rekonsiliasi dipicu oleh: perubahan konfigurasi, boot/UP date, pemberian izin exact alarm,
  koreksi `AppClock` (NTP/HTTP/manual), perubahan tanggal/zona, restore backup, dan selesainya
  sesi uji. Jadwalkan ulang setelah setiap transisi.
- Bedakan sumber rekonsiliasi. Saat pengguna menyimpan jadwal, jangan mengisi/menidurkan jendela
  yang sedang berjalan; targetkan batas berikutnya (sesuai keputusan §3 nomor 10). Saat boot atau
  koreksi jam, jendela berjalan boleh diterapkan. Bila fitur dinonaktifkan, segera batalkan alarm
  dan keluar dari soft sleep.
- Pertahankan anchor `AppClock` tervalidasi lintas process death (epoch, elapsedRealtime, boot
  count) agar receiver yang membangunkan proses setelah aplikasi di-kill tidak kembali ke jam
  sistem yang salah. Setelah reboot, elapsed reset: tunggu sinkronisasi sah atau pakai fallback
  perilaku waktu yang ada.
- Hormati `TimeTrust`: saat `INVALID`, jangan memulai sleep berdasarkan jam yang terbukti salah;
  batalkan alarm dan keluar dari soft sleep. Saat `UNVERIFIED` yang wajar, perilaku mengikuti
  kebijakan display saat ini, tetapi beri peringatan. Setelah jam menjadi sah, evaluasi ulang
  jendela saat ini.
- Saat izin exact alarm tidak ada/dicabut, jangan menjadwalkan alarm tepat lalu mengklaim fitur
  siap. Tampilkan status dan minta izin; pertimbangkan fallback inexact hanya bila produk
  menyetujui keterlambatan yang tidak terjamin.
- AlarmManager dibersihkan saat force-stop/reboot. Boot receiver harus menjadwalkan ulang; fitur
  tidak dapat melawan force-stop pengguna.
- Tidak menambah foreground service baru untuk scheduler. Manfaatkan service/receiver yang ada
  dan hindari ketergantungan pada peluncuran FGS dari `BOOT_COMPLETED` di Android 15+.

### 5.4 Eksekusi Soft dan Hardware

**Soft sleep**

- Tampilkan `SleepScreen` hitam penuh di atas display existing, matikan semua audio/video, dan
  jangan biarkan frame/Cue baru memulai playback. Jangan mengganti `SYSTEM_ALERT_WINDOW` yang
  selama ini hanya dipakai sebagai pengecualian BAL.
- Atur brightness window ke minimum sebagai upaya terbaik dan pulihkan saat bangun; jangan
  bergantung padanya.
- Tetap pertahankan `FLAG_KEEP_SCREEN_ON` agar TV tidak masuk screensaver di tengah jadwal.
- Memungkinkan gestur remote yang disengaja untuk melewati sisa jendela. Sembunyikan overlay
  status/QR selama sleep.
- Mode ini hanya berlaku saat SMMS adalah tampilan aktif. Bila aplikasi lain sedang di depan,
  overlay aplikasi tidak dapat menutupinya.

**Hardware sleep**

- `DeviceAdminReceiver` hanya meminta kebijakan `force-lock`; jangan meminta reset password,
  wipe, atau Device Owner.
- Sebelum `lockNow()`, hentikan audio/video dan periksa audio yang masih aktif. Bila audio
  prioritas sedang berjalan, tunda sampai selesai.
- Selalu periksa `dpm.isAdminActive(...)` tepat sebelum eksekusi. Bila admin dicabut, jangan
  memanggil `lockNow()`, catat kegagalan, dan tampilkan status. Fallback mode mengikuti keputusan
  produk.
- Wake: alarm → wakelock parsial berbatas waktu → bawa `MainActivity` ke depan dengan
  `setTurnScreenOn(true)` dan `setShowWhenLocked(true)` (juga di `onNewIntent`), lalu
  `FLAG_KEEP_SCREEN_ON`. Lepaskan wakelock setelah activity terlihat. Jangan menahan wakelock
  sepanjang tidur.
- Sediakan jalur pemulihan: tombol daya, unlock sistem, force-stop, atau mencabut admin lewat
  ADB. Uji dan dokumentasikan sebelum rilis.

**Urutan prioritas**

1. Bila jadwal tidur aktif dan bukan override → sleep.
2. Selain itu, bila mode hemat daya aktif → low power seperti sekarang.
3. Selain itu → display normal.

Audio yang sedang berjalan menunda transisi ke sleep. Saat tidur, audio terjadwal disupresi, bukan
diputar di belakang layar.

### 5.5 Uji coba 10 detik

- Gunakan jalur coordinator/eksekusi yang sama dengan jadwal normal, tetapi dengan PendingIntent,
  request code, dan token uji yang terpisah. Handler 10 detik tidak cukup karena proses dapat mati
  dan tidak menguji mekanisme alarm.
- Simpan status sebelum uji, mulai sleep, jadwalkan wake 10 detik, lalu pulihkan state dan jadwal
  normal. Jangan mengubah konfigurasi permanen.
- Tolak saat audio prioritas aktif atau saat sedang berada dalam jendela tidur. Tampilkan peringatan
  bahwa jika wake gagal, pengguna dapat memakai tombol daya TV.
- Uji perangkat harus memverifikasi layar benar-benar mati/hitam dan pengembalian tampilan. Untuk
  mode hardware, kegagalan wake dapat membuat TV tidak menampilkan apa pun sampai di-unlock.

### 5.6 UI TV native

- Masuk dari overlay status yang sudah ada (mis. tombol "Jadwal Tidur" yang focusable), bukan dari
  dashboard. Pertahankan tombol OK/Info untuk membuka/menutup overlay.
- Gunakan kontrol yang dirancang untuk D-Pad, tanpa keyboard teks: baris toggle, pemilih jam/menit
  dengan tombol fokus, mode, chip malam, status izin, tombol Uji Coba, dan Simpan/Batal.
- Semua kontrol memiliki focus state yang jelas, urutan fokus stabil, dan perilaku Back yang
  dapat diprediksi. Jika pengaturan ditutup tanpa disimpan, jangan ubah jadwal.
- Tampilkan pratinjau "berikutnya tidur ... / bangun ..." berdasarkan `AppClock`, termasuk hari
  bila melewati tengah malam.
- Tampilkan penjelasan singkat HDMI-CEC dan peringatan lock screen aman. Tombol "Aktifkan izin"
  membuka layar sistem yang relevan; setelah kembali, baca ulang status izin.
- Untuk mode hardware yang belum berizin, jangan mengaktifkan jadwal sampai wizard selesai atau
  pengguna memilih Soft.
- Jangan menambah autentikasi/PIN baru untuk layar TV. Ini adalah kepercayaan fisik terhadap
  remote; catat perubahan sebagai audit dengan aktor TV.

---

## 6. Tahapan dan estimasi

Estimasi dalam hari kerja satu pengembang, termasuk unit test. Uji perangkat nyata dan soak test
dapat memperpanjang kalender. Phase 0 adalah gate; hasilnya dapat mengurangi klaim fitur.

| Fase | Isi utama | Estimasi | Keluaran |
|---|---|---:|---|
| **0. Validasi platform** | Uji lockNow, wake dari alarm/background, Device Admin di remote TV, exact alarm settings, boot, CEC, soft overlay, audio | 1–2 hari | Matriks dukungan perangkat + keputusan klaim mode |
| **1. Konfigurasi & domain** | Model, JSON, validasi, planner lintas malam, hari, Ramadhan, policy, audit, default upgrade | 2–3 hari | Unit test domain; belum ada efek samping |
| **2. Penjadwal & izin** | Manifest, receiver admin, AlarmScheduler, integrasi `AppClock`, persistensi anchor, boot/time/restore, status izin | 3–4 hari | Alarm terjadwal dan dijadwalkan ulang; belum UI final |
| **3. Eksekusi & integrasi** | Soft/hardware controller, wake, wakelock, audio/video, low power, uji 10 detik, override, diagnostik | 4–5 hari | Transisi tidur/bangun berfungsi di perangkat |
| **4. UI TV native** | Layar D-Pad, wizard izin, pratinjau, validasi, tombol uji, panduan CEC, focus/accessibility | 3–4 hari | Semua konfigurasi selesai dari remote |
| **5. Verifikasi & rilis** | Uji perangkat, UX 5 takmir, restore/izin dicabut, soak, dokumentasi, build/lint/test rilis | 3–5 hari | APK siap rilis + laporan |
|  | **Total** | **16–23 hari** | |

Estimasi kalender yang realistis sekitar 4–6 minggu karena akses perangkat dan soak 30 hari tidak
selalu bisa dipadatkan. Halaman/API dashboard (bila diinginkan) ditambah 3–4 hari di luar tabel.

### Phase 0 — gate yang tidak boleh dilewati

Uji minimal pada tiga kelas perangkat: Google TV/Chromecast, Android TV OEM, dan STB Android TV
non-Google, mencakup API 28/31/latest yang tersedia. Buktikan:

1. Apakah `lockNow()` mematikan tampilan, menampilkan lock screen, atau tidak berefek.
2. Apakah TV menampilkan "No Signal" dan apakah CEC dapat diatur agar TV ikut standby.
3. Apakah alarm eksak dapat membawa `MainActivity` ke depan saat dikunci; uji dengan dan tanpa
   SMMS sebagai Home app.
4. Apakah layar aktivasi Device Admin dapat dinavigasi dengan D-Pad.
5. Apakah special access exact alarm tersedia di Settings TV atau harus lewat ADB.
6. Perilaku boot di dalam jendela tidur untuk kedua mode.
7. Efek soft overlay: audio berhenti, brightness, layar tetap menyala, remote escape.

Hasilnya menjadi matriks "didukung / best-effort / tidak didukung". Bila auto-wake hardware tidak
dapat dibuktikan, PRD harus diubah sebelum implementasi menjanjikan >98%.

---

## 7. Rencana pengujian

### 7.1 Unit test domain

- Batas jendela: 21:30–03:45, mulai dan bangun di hari yang sama, pergantian tanggal, waktu sama
  (ditolak), konfigurasi rusak, nilai di luar 00:00–23:59.
- Malam yang dikecualikan, seluruh malam dikecualikan, Ramadhan aktif/nonaktif/tidak dikonfigurasi.
- Perhitungan terhadap `AppClock` dengan fake clock, pergeseran jam maju/mundur, `TimeTrust` invalid.
- Prioritas Sleep > LowPower > Normal, audio aktif menunda masuk tidur, override hanya untuk
  jendela berjalan.
- Konfigurasi lama tanpa key baru tetap `enabled=false`.

### 7.2 Instrumented/emulator

- PendingIntent unik, pembatalan alarm lama, token basi ditolak.
- Permintaan izin exact alarm dan perubahan statusnya; tidak ada lockNow saat admin tidak aktif.
- Receiver boot/time/package-replaced memicu rekonsiliasi.
- Restore backup memicu rekonsiliasi dan tidak memicu hardware sleep tanpa izin.
- Uji coba tidak menimpa jadwal normal; cleanup setelah cancel/wake.

### 7.3 Perangkat nyata

Skenario wajib:

- Uji 10 detik untuk Soft dan Hardware, termasuk kegagalan wake.
- Alarm saat Doze/idle; ukur latensi.
- Tidur melewati tengah malam, bangun sebelum Subuh, lalu kembali ke display normal.
- Cabut listrik di tengah jendela tidur; nyalakan kembali; periksa boot, jam, izin, dan sleep.
- Jam sistem salah (lebih awal/akhir), NTP tersedia/tidak, lalu sinkronkan manual.
- Cabut/pasang izin exact alarm, cabut admin, force-stop, update APK, restore backup.
- Audio azan/iqamah/prioritas tepat di batas tidur dan saat tidur; pastikan tidak terpotong dan
  tidak muncul di belakang layar.
- Mode Hemat Daya yang tumpang tindih; verifikasi prioritas dan peringatan.
- TV dengan lock screen aman; verifikasi peringatan dan perilaku wake.
- Remote D-Pad: seluruh pengaturan selesai tanpa keyboard dan tanpa kehilangan fokus.

### 7.4 Metrik dan penerimaan

- Alarm berhasil dalam **±60 detik** dari target pada perangkat yang lolos Phase 0. Catat
  `planned`, `fired`, `lateness`, mode, izin, dan hasil lokal. Klaim >98% per 30 hari dibatasi pada
  perangkat dan kondisi yang diuji, bukan semua TV.
- Tidak ada pemotongan audio azan/iqamah yang sedang berjalan.
- Konfigurasi selesai <2 menit diukur dengan uji pengguna remote (minimal 5 takmir), termasuk
  aktivasi izin; bila gagal, sederhanakan alur/wizard, bukan mengabaikan metrik.
- Tidak ada regresi pada mode hemat daya, display, audio, dashboard, backup, dan auto-start.
- Default tetap nonaktif sampai pengguna menyimpan konfigurasi.

---

## 8. Risiko utama dan mitigasi

| Risiko | Mitigasi |
|---|---|
| `lockNow()` tidak mematikan TV atau menampilkan lock screen | Phase 0; label jujur; panduan CEC; sediakan Soft. |
| Android memblokir start Activity dari alarm/boot | Uji dengan Home app; andalkan SMMS sebagai Home; dokumentasikan batasan; jangan klaim >98% untuk semua OEM. |
| Exact alarm tidak diizinkan/dicabut | Cek status, tampilkan CTA, siapkan panduan ADB; jangan sembunyikan kegagalan. |
| Alarm meleset karena jam TV salah | Penjadwalan elapsed terhadap `AppClock`, persistensi anchor, rearm saat sinkron; blokir saat `INVALID`. |
| TV terkunci dan tidak bisa diakses saat tidur | Soft escape gestur; kebijakan lock screen; prosedur recovery/ADB; uji coba wajib sebelum aktif. |
| Audio azan terpotong | Deferral audio aktif, supresi audio saat tidur, uji seluruh jenis audio. |
| Low power dan sleep saling bertabrakan | Prioritas eksplisit, peringatan saat overlap, uji mode berlapis. |
| Setelah power restore, soft sleep tidak bisa menutup layar | Ini adalah batasan BAL; gunakan Home app/hardware mode, dan jelaskan di UI. |
| Perangkat kehilangan admin setelah update/factory reset | Revalidasi tiap eksekusi dan saat app dibuka; backup restore dievaluasi. |
| Data backup membawa jadwal ke perangkat lain | Rekonsiliasi setelah restore; validasi izin perangkat; tampilkan status. |
| D-Pad usability buruk | Custom controls, tanpa keyboard, fokus eksplisit, uji pengguna dengan remote nyata. |

---

## 9. Dokumentasi dan rilis

Setelah lulus, perbarui:

- Dokumen operasional baru (mis. `docs/AUTO_SLEEP.md`) berisi konfigurasi, HDMI-CEC, batasan
  mode, prosedur uji, dan recovery.
- [AUTO_START.md](AUTO_START.md) bila boot-sleep menambah catatan operasional.
- [LOW_POWER.md](LOW_POWER.md) untuk prioritas/overlap.
- `README.md`, [TEST_PLAN.md](TEST_PLAN.md), dan [PRE_PRODUCTION.md](PRE_PRODUCTION.md).
- Release notes dan versi aplikasi (usulan 1.5.0) setelah Phase 0 menyetujui cakupan.

Rollback operasional: fitur default nonaktif dan dapat dimatikan dari layar TV. Untuk kasus
terkunci, dokumentasikan tombol fisik/unlock, force-stop, dan pelepasan admin perangkat. Jangan
mengandalkan rollback APK saja karena izin Device Admin melekat pada paket yang sama.

---

## 10. Rekomendasi keputusan berikutnya

1. Setujui batasan klaim: Hardware/auto-wake adalah best-effort dan bergantung OEM; Soft tidak
   menghemat daya panel.
2. Setujui aturan malam, audio, prioritas low power, mode default, dan perubahan jadwal yang tidak
   langsung berlaku (§3).
3. Lakukan Phase 0 pada minimal satu Google TV dan satu STB sebelum membuka implementasi UI
   final. Hasilnya menentukan apakah 98% dan "TV mati/bangkit otomatis" dapat dijanjikan.
4. Setelah gate lolos, kerjakan Phase 1–4 berurutan; jangan menggabungkan UI izin admin dengan
   tahap awal sebelum jalur alarm dan jam terbukti.
