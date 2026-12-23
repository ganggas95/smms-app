# Product Requirements Document (PRD)
**Nama Fitur:** Auto Sleep & Wake Scheduler (Penjadwalan Tidur & Bangun Otomatis)  
**Aplikasi:** Jadwal Waktu Sholat Masjid  
**Target Platform:** Android TV / Android TV Box (STB)  
**Target Pengguna:** Pengurus Masjid / Takmir (Admin Aplikasi)  

---

## 1. Latar Belakang & Tujuan
Aplikasi jadwal sholat di masjid umumnya berjalan terus-menerus selama 24 jam. Hal ini berisiko memperpendek usia layar TV (*burn-in* atau *backlight* cepat redup) serta memboroskan konsumsi daya listrik di malam hari saat masjid dalam keadaan kosong.

**Tujuan:** Memberikan kemudahan bagi pengurus masjid untuk mengatur jam istirahat TV secara otomatis melalui menu pengaturan di dalam aplikasi, sehingga TV dapat mati setelah waktu Isya dan menyala kembali sebelum waktu Subuh tanpa perlu pengoperasian *remote* secara manual setiap hari.

---

## 2. User Stories
* **Sebagai Pengurus Masjid,** saya ingin mengatur jam TV mati otomatis (misalnya pukul 21:30) dan menyala kembali (misalnya pukul 03:45), agar saya tidak perlu mematikan atau menyalakan TV secara manual setiap hari.
* **Sebagai Pengurus Masjid,** saya ingin bisa memilih metode *sleep* (mati total/standby atau layar hitam), agar fitur ini tetap berfungsi meskipun merk TV atau STB di masjid tidak mendukung perintah tidur sistem.
* **Sebagai Pengurus Masjid,** saya ingin navigasi pengaturan mudah dioperasikan menggunakan tombol arah (*D-Pad*) pada *remote* TV standar.
* **Sebagai Pengurus Masjid,** saya ingin ada tombol uji coba langsung untuk memastikan TV bisa tidur dan bangun kembali dengan normal setelah selesai diatur.

---

## 3. Kebutuhan Fungsional (Functional Requirements)

### A. Pengaturan Jadwal (UI & UX Android TV)
1. **Toggle Aktifkan Fitur:** Tombol *On/Off* untuk mengaktifkan atau menonaktifkan jadwal tidur otomatis.
2. **Pemilih Waktu Tidur (Sleep Time):** Input jam dan menit (format 24 jam) yang ramah navigasi *D-Pad* (contoh: `21:30`).
3. **Pemilih Waktu Bangun (Wake Time):** Input jam dan menit (format 24 jam) yang ramah navigasi *D-Pad* (contoh: `03:45`).
4. **Opsi Hari Operasional (Opsional):** Pilihan untuk mengecualikan hari tertentu agar TV tetap menyala 24 jam (misalnya malam Jumat atau selama bulan Ramadhan).

### B. Pemilihan Mode Sleep (Fallback Mechanism)
Aplikasi harus menyediakan dua metode yang dapat dipilih pengguna:
1. **Mode Hardware Sleep (Rekomendasi Utama):**
   * Menggunakan `DevicePolicyManager.lockNow()` untuk mematikan sinyal layar dan mengarahkan perangkat ke mode *standby*.
   * Menyediakan panduan *wizard* satu kali di layar untuk mengaktifkan izin **Device Admin** saat fitur pertama kali dipilih.
2. **Mode Soft Sleep / Layar Hitam (Alternatif):**
   * Menampilkan layar hitam pekat (*full black overlay*), menonaktifkan sementara pemutaran audio/adzan, dan menurunkan tingkat kecerahan (*brightness*) layar ke minimum.
   * Digunakan jika perangkat TV/STB memblokir akses *Device Admin* atau gagal bangun otomatis dari mode *deep sleep*.

### C. Mekanisme Eksekusi Latar Belakang
1. **Penjadwalan Presisi:** Menggunakan `AlarmManager.setExactAndAllowWhileIdle()` agar eksekusi tidur dan bangun berjalan tepat waktu meskipun perangkat masuk ke *Doze Mode*.
2. **Auto-Wake Up:** Pada jam bangun yang ditentukan, sistem memicu *Activity* utama dengan flag `setTurnScreenOn(true)` dan `setShowWhenLocked(true)` serta `FLAG_KEEP_SCREEN_ON` untuk membangunkan dan menjaga layar tetap aktif.
3. **Boot Receiver (`RECEIVE_BOOT_COMPLETED`):** Jika terjadi pemadaman listrik di masjid dan TV menyala kembali saat listrik hidup, aplikasi harus otomatis berjalan dan memeriksa waktu saat ini. Jika masih berada dalam rentang jam tidur (`Sleep Time` hingga `Wake Time`), aplikasi langsung mengaktifkan mode *sleep*.

### D. Fitur Uji Coba (Test Mode)
* Menyediakan tombol **"Uji Coba Sleep Sekarang (10 Detik)"** pada halaman pengaturan. Fitur ini akan menidurkan TV selama 10 detik lalu membangunkannya kembali secara otomatis agar pengurus masjid dapat langsung memverifikasi keberhasilan izin sistem dan konfigurasi HDMI-CEC.

---

## 4. Kebutuhan Non-Fungsional & Teknis
* **Kompatibilitas OS:** Minimal Android 8.0 (API Level 26) hingga versi Android TV terbaru.
* **Izin Android (`AndroidManifest.xml`):**
  * `android.permission.WAKE_LOCK`
  * `android.permission.SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`
  * `android.permission.RECEIVE_BOOT_COMPLETED`
  * `android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
  * `android.permission.BIND_DEVICE_ADMIN`
* **Aksesibilitas Remote TV (D-Pad):** Semua elemen antarmuka (tombol, *time picker*, *toggle*) wajib memiliki *focus state* yang jelas (misalnya garis tepi kontras atau perubahan warna latar) saat diarahkan menggunakan *remote* TV.

---

## 5. Edge Cases & Mitigasi Risiko

| Skenario / Masalah | Dampak | Solusi / Mitigasi |
| :--- | :--- | :--- |
| **Mati lampu saat jam tidur** | TV menyala otomatis saat listrik kembali di tengah malam | Gunakan `BOOT_COMPLETED` untuk mengecek jam saat ini. Jika berada di antara `Sleep Time` dan `Wake Time`, langsung jalankan mode *sleep*. |
| **Menggunakan Android TV Box (STB)** | STB masuk mode tidur, tetapi layar TV menampilkan layar biru *"No Signal"* | Tampilkan panduan singkat di UI agar pengurus mengaktifkan fitur **HDMI-CEC** (*Anynet+*, *Bravia Sync*, *Simplink*, dll.) pada pengaturan TV & STB. |
| **Perangkat memblokir `lockNow()`** | TV tidak merespons perintah mati saat jadwal tiba | Sediakan opsi **Mode Layar Hitam** dan tombol **Uji Coba** agar pengurus dapat langsung beralih jika *Hardware Sleep* tidak kompatibel. |

---

## 6. Metrik Keberhasilan (Success Metrics)
* TV berhasil masuk ke mode *sleep* dan menyala kembali secara otomatis dengan tingkat keberhasilan **>98%** dalam pemakaian 30 hari berturut-turut.
* Pengurus masjid dapat menyelesaikan konfigurasi jadwal dan aktivasi izin sistem dalam waktu **kurang dari 2 menit** menggunakan *remote* TV standar.
