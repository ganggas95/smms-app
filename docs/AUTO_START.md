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

## 3. Verifikasi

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

## 4. Jika TV menolak launcher pihak ketiga

Beberapa Google TV tidak mengizinkan penggantian Home app. Gunakan salah satu fallback:

| Fallback | Keterangan |
|---|---|
| **Auto-start/Startup app bawaan TV** | Cari menu seperti *Auto start*, *Startup app*, *Launch on boot*, atau *Power on behavior* di Settings TV. Nama dan ketersediaan berbeda per merek. |
| **MDM / kiosk management** | MDM (mis. Hexnode) dapat menetapkan auto-launch app atau launcher pada perangkat yang dikelola. |
| **Device owner** | Untuk deployment terkontrol, provisioning device owner dapat menetapkan persistent preferred launcher. Memerlukan reset/provisioning perangkat dan tidak diotomatiskan oleh APK ini. |
| **OEM firmware setting** | Beberapa TV memiliki opsi auto-start aplikasi atau boot application di menu tersembunyi/developer. |

Jika tidak ada satu pun yang tersedia, auto-start universal memang tidak dapat dijamin oleh
aplikasi biasa.

## 5. Batasan dan catatan

- Aplikasi yang belum pernah dibuka setelah instalasi berada di status *stopped*; broadcast boot
  tidak diterima sampai SMMS dibuka manual sekali.
- `BOOT_COMPLETED` dapat datang sebelum jaringan siap; data lokal tetap tampil dan IP/URL
  dashboard menyesuaikan setelah jaringan aktif.
- Jika pengguna melakukan *force stop*, broadcast boot berikutnya tidak diterima sampai aplikasi
  dibuka manual.
- Home app tidak menangani lock screen/profile TV; perangkat signage sebaiknya tanpa lock.
- Jangan menjanjikan auto-start universal pada semua merek Google TV.
