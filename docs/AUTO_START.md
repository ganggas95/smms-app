# Auto-start SMMS di Android TV / Google TV

**Status:** panduan operasional untuk TV masjid
**Berlaku untuk:** SMMS 1.2.4+

## 1. Kenapa aplikasi tidak selalu terbuka sendiri setelah reboot?

Android modern membatasi aplikasi yang berjalan di background untuk membuka Activity. Receiver
`BOOT_COMPLETED` memang dijalankan, tetapi sistem dapat memblokir `startActivity` dari receiver.
Android TV/Google TV setelah reboot juga menjalankan **launcher bawaan**, bukan aplikasi biasa.

Karena itu, `BOOT_COMPLETED` saja bersifat **best-effort**. Aplikasi tetap mencoba membuka layar
dan menyalakan server, tetapi tidak dapat menjamin tampil tanpa bantuan konfigurasi platform.

Referensi:

- [Background activity starts](https://developer.android.com/guide/components/activities/background-starts)
- [Batasan foreground service dari BOOT_COMPLETED](https://developer.android.com/about/versions/15/behavior-changes-15#fgs-boot-completed)
- [Foreground service restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)

## 2. Solusi yang direkomendasikan: SMMS sebagai Home app

Cara paling andal untuk TV khusus masjid adalah menjadikan **SMMS sebagai aplikasi Home/default
launcher**. Setelah itu, saat TV menyala sistem akan membuka SMMS secara otomatis; `MainActivity`
menyalakan server, countdown, audio, dan rotasi slide seperti biasa.

> Ini pilihan opt-in. Konsekuensinya tombol **Home** TV kembali ke SMMS, bukan ke Google TV
> launcher. Cocok untuk TV signage khusus masjid, bukan TV yang dipakai bergantian untuk
> aplikasi lain.

### 2.1 Lewat pengaturan TV

1. Pasang APK SMMS.
2. Buka SMMS sekali dari launcher. Langkah ini penting agar paket keluar dari status *stopped*
   dan receiver boot dapat menerima broadcast.
3. Buka **Settings → Apps → Default apps → Home app** (nama menu berbeda per merek), lalu pilih
   **SMMS**.
4. Reboot TV. SMMS harus muncul tanpa menekan remote.
5. Cek dashboard `/system`: kartu **Auto-start setelah reboot** harus menampilkan
   **SMMS SUDAH MENJADI HOME**.

### 2.2 Lewat ADB

Cek Home app yang sedang aktif:

```bash
adb shell cmd package query-activities --brief \
  -a android.intent.action.MAIN -c android.intent.category.HOME
```

Jadikan SMMS Home:

```bash
adb shell cmd package set-home-activity --user 0 com.alhikmah.smms/.MainActivity
```

Kembalikan ke Google TV launcher:

```bash
adb shell cmd package set-home-activity --user 0 com.google.android.tvlauncher/.MainActivity
```

Nama paket launcher bawaan dapat berbeda per perangkat. Ambil nama yang benar dari hasil
`query-activities` sebelum mengubahnya.

## 3. Izin "Display over other apps" (bantu fallback boot)

Sejak Android 10, peluncuran Activity dari background (termasuk dari receiver `BOOT_COMPLETED`)
dibatasi oleh *background activity start* (BAL). Android memberi pengecualian bila aplikasi
memiliki izin **Display over other apps** (`SYSTEM_ALERT_WINDOW`) yang diberikan pengguna; lihat
[Activity security](https://developer.android.com/guide/components/activities/secure-bal).
SMMS 1.2.8 mendeklarasikan izin itu sehingga muncul di daftar special app access dan bisa
di-allow.

Izin ini **tidak** membuat SMMS menjadi jendela mengambang. SMMS tidak membuat overlay window;
grant hanya dipakai sebagai pengecualian BAL, dan tetap bukan jaminan auto-start di semua merek.

### 3.1 Lewat pengaturan TV

1. Pasang SMMS 1.2.8+ lalu buka sekali; paket harus keluar dari status *stopped*.
2. Buka **Settings → Apps → Special app access → Display over other apps**. Nama menu berbeda
   per merek, misalnya *Akses aplikasi khusus*, *Special app access*, atau *Draw over other apps*.
3. Pilih **SMMS**, lalu aktifkan **Allow display over other apps**.
4. Reboot TV dan lanjut ke verifikasi di §4.

Jika SMMS belum muncul di daftar, tutup-buka Settings TV atau reboot; daftar app bisa di-cache.

### 3.2 Lewat ADB

Buka halaman yang tepat untuk paket SMMS:

```bash
adb shell am start -a android.settings.action.MANAGE_OVERLAY_PERMISSION \
  -d package:com.alhikmah.smms
```

Cek status grant:

```bash
adb shell appops get com.alhikmah.smms SYSTEM_ALERT_WINDOW
# contoh keluaran: SYSTEM_ALERT_WINDOW: allow
```

Jika halaman Settings tidak tersedia di TV, grant bisa dilakukan lewat ADB untuk operasional:

```bash
adb shell appops set com.alhikmah.smms SYSTEM_ALERT_WINDOW allow
```

Batalkan grant:

```bash
adb shell appops set com.alhikmah.smms SYSTEM_ALERT_WINDOW default
```

Untuk build debug, ganti nama paket menjadi `com.alhikmah.smms.debug`.

### 3.3 Batasan

- Grant Display over other apps hanya membuka pengecualian BAL. Aplikasi tidak menggambar
  overlay, jadi tidak ada tampilan mengambang di atas aplikasi lain.
- Pada Android 15+, memulai *foreground service* langsung dari `BOOT_COMPLETED` juga
  mensyaratkan overlay window yang terlihat; SMMS tidak membuatnya. Jalur utama tetap SMMS
  sebagai Home app (§2), dan receiver boot tetap best-effort.
- Hasil bisa berbeda per OEM/firmware TV.

## 4. Verifikasi

```bash
adb reboot
# setelah TV menyala:
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity"
curl http://IP_TV:8080/api/v1/health
```

Yang harus terlihat:

- Layar SMMS tampil tanpa input remote.
- `/api/v1/health` merespons `status: ok`.
- Countdown berjalan dan jadwal tampil.
- Audio/running text/rotasi kembali normal.
- Dashboard menampilkan status Home = aktif.

Uji juga dengan memutus listrik TV, menyalakan kembali, dan mengulangi pemeriksaan.

## 5. Jika TV menolak launcher pihak ketiga

Beberapa Google TV tidak mengizinkan penggantian Home app. Gunakan salah satu fallback:

| Fallback | Keterangan |
|---|---|
| **Auto-start/Startup app bawaan TV** | Cari menu seperti *Auto start*, *Startup app*, *Launch on boot*, atau *Power on behavior* di Settings TV. Nama dan ketersediaan berbeda per merek. |
| **MDM / kiosk management** | MDM (mis. Hexnode) dapat menetapkan auto-launch app atau launcher pada perangkat yang dikelola. |
| **Device owner** | Untuk deployment terkontrol, provisioning device owner dapat menetapkan persistent preferred launcher. Memerlukan reset/provisioning perangkat dan tidak diotomatiskan oleh APK ini. |
| **OEM firmware setting** | Beberapa TV memiliki opsi auto-start aplikasi atau boot application di menu tersembunyi/developer. |

Jika tidak ada satu pun yang tersedia, auto-start universal memang tidak dapat dijamin oleh
aplikasi biasa.

## 6. Batasan dan catatan

- Aplikasi yang belum pernah dibuka setelah instalasi berada di status *stopped*; broadcast boot
  tidak diterima sampai SMMS dibuka manual sekali.
- `BOOT_COMPLETED` dapat datang sebelum jaringan siap; data lokal tetap tampil dan IP/URL
  dashboard menyesuaikan setelah jaringan aktif.
- Jika pengguna melakukan *force stop*, broadcast boot berikutnya tidak diterima sampai aplikasi
  dibuka manual.
- Home app tidak menangani lock screen/profile TV; perangkat signage sebaiknya tanpa lock.
- Jangan menjanjikan auto-start universal pada semua merek Google TV.
