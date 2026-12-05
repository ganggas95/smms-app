# Laporan Phase 3 — TV Display

**Tanggal:** 2026-12-05  
**Status:** Selesai  
**Acuan:** [Rencana pengembangan](SMMS_DEVELOPMENT_PLAN.md), [Test plan](TEST_PLAN.md), [Phase 2.5](PHASE_2_5_REPORT.md)  
**Device uji:** Emulator Android TV `Television_4K` (2160p), diuji juga pada layout 1080p

## 1. Ruang lingkup yang diselesaikan

- `DisplayViewModel` menghubungkan Room Flow (profil, jadwal, iqamah/override, petugas,
  penugasan, Jumat, pengumuman, display config, settings) ke frame TV.
- `DisplayFrameBuilder` memetakan data ke tampilan: timeline lima shalat, shalat berikutnya,
  countdown absolut, Hijriah, atribusi sumber, dan kondisi jadwal hilang.
- Layar TV lengkap:
  - Prayer Dashboard: jam, tanggal, Hijriah, lima waktu, shalat berikutnya, countdown.
  - Petugas: imam/muazin hari ini, "Belum ditentukan" bila kosong.
  - Jumat: dua jadwal Jumat berikutnya (terdekat dan setelahnya), lengkap dengan khatib/imam/muazin/bilal; slide berputar setiap hari, bukan hanya hari Jumat.
  - Pengumuman: maksimal 3 pengumuman aktif, prioritas dan periode tayang.
  - Priority overlay: PRE_AZAN, AZAN_TIME, PRE_IQAMAH, IQAMAH_TIME, RECOVERY.
  - Status overlay remote (OK/Info): QR dashboard, URL, IP, port, status jaringan, PIN setup.
- Rotasi slide memakai `RotationEngine`; slide tanpa data dilewati; Prayer Dashboard selalu ada.
- Countdown dihitung dari instant absolut, tick 500 ms; perubahan jam/reboot/pergantian tanggal
  dihitung ulang.
- `ClockMonitor` mendeteksi lompatan jam > 5 detik dan menampilkan peringatan.
- Hijriah Umm al-Qura via Android ICU + offset profil.
- Remote: OK/Enter/Info/Menu membuka status overlay tanpa mengganggu rotasi.
- Atribusi "Sumber jadwal: EQuran.id — Bimas Islam Kemenag" tampil saat data berasal dari sync.

## 2. Arsitektur display

```text
Room Flows ──► DisplayViewModel ──► DisplayFrameBuilder ──► DisplayFrame
                   │                        │
                   │                        ├─ PrayerTimelineResolver
                   │                        ├─ PrayerPriorityPolicy
                   │                        └─ RotationEngine
                   ├─ ticker 500 ms (countdown/jam)
                   └─ ClockMonitor
                                   │
                                   ▼
                         Compose for TV DisplayScreen
```

File utama:

- `feature/display/DisplayViewModel.kt` — pengumpulan flow, rotasi, ticker, threshold, setting Jumat.
- `feature/display/DisplayFrame.kt` — model frame + builder murni.
- `feature/display/DisplayScreen.kt` — UI TV, priority, overlay, QR.
- `feature/display/HijriDateProvider.kt` — ICU Umm al-Qura.
- `feature/display/ClockMonitor.kt` — deteksi lompatan jam.
- `MainActivity.kt` — fullscreen, keep screen on, remote overlay.

## 3. Verifikasi visual

Prayer Dashboard (4K, data EQuran hasil sync):

![Prayer dashboard](assets/phase3-prayer.png)

Priority overlay saat uji PRE_AZAN (Zuhur sementara dimajukan ke 07:29 lalu dikembalikan):

![Priority pre-azan](assets/phase3-priority.png)

Petugas dan rotasi:

![Officers slide](assets/phase3-officers.png)

Status/QR overlay dari remote:

![Status overlay](assets/phase3-overlay.png)

Informasi Jumat (service uji sementara, dihapus setelah verifikasi):

![Friday slide](assets/phase3-friday-two.png)

Layout 1080p:

![1080p](assets/phase3-1080p.png)

## 4. Hasil pengujian

| Gate | Hasil |
|---|---|
| `:app:testDebugUnitTest` | **115 test, 0 failure** |
| `:app:connectedDebugAndroidTest` | **15 test, 0 failure** |
| `:app:lintDebug` | Lulus — 25 warning, 0 error |
| `:app:assembleDebug` | Lulus — 41 MB |
| `:app:assembleRelease` | Lulus — 3,6 MB, R8 aktif |

Test display baru:

- `DisplayFrameBuilderTest` (8): rows/next/countdown, jadwal hilang, priority, rotasi,
  skip slide kosong, nama petugas, Jumat + pengumuman, atribusi.
- `ClockMonitorTest` (3): stabil, lompatan jam, drift kecil.
- `PrayerPriorityPolicyTest` dan `RotationEngineTest` dari Phase 1 tetap menjadi pengujian
  state machine/rotasi.
- Test provider/sync/auth/CRUD sebelumnya tetap lulus.

DSP traceability:

| ID | Bukti |
|---|---|
| DSP-001 | Fullscreen 4K/1080p; screenshot |
| DSP-002 | `RotationEngineTest`, `DisplayFrameBuilderTest.rotation`, rotasi live |
| DSP-003 | `DisplayFrameBuilderTest.emptySlides`, `RotationEngineTest` |
| DSP-004 | Countdown screenshot (4:43:28) dan builder test |
| DSP-005 | `PrayerPriorityPolicyTest`, `DisplayFrameBuilderTest.priority`, screenshot PRE_AZAN |
| DSP-006–009 | `PrayerPriorityPolicyTest` batas AZAN/PRE_IQAMAH/IQAMAH/RECOVERY |
| DSP-010 | Perubahan jadwal/petugas/pengumuman lewat API langsung tampil di TV |

## 5. Catatan implementasi

- Jadwal 310 baris EQuran dari Phase 2.5 dipakai apa adanya; TV tidak memanggil internet.
- Countdown tidak memakai decrement counter; setiap tick dihitung dari `Instant`.
- Bila jadwal hari ini kosong, layar menampilkan peringatan eksplisit dan tidak mengarang waktu.
- Petugas/Jumat/pengumuman kosong membuat slide terkait dilewati.
- Waktu perangkat yang melompat memunculkan peringatan di footer; sistem tidak mengoreksi jam.
- Rotasi di-reset ketika komposisi slide berubah atau setelah priority/recovery.
- Jadwal Jumat berikutnya selalu menjadi slide rotasi reguler selama ada data; urutan/durasi diatur di halaman Tampilan TV.
- Overlay QR dibuat dari URL aktual; jika IP berubah, URL/QR mengikuti state jaringan.

## 6. Keterbatasan

- Uji UI dilakukan manual pada emulator; test Compose UI otomatis dibatalkan karena konflik
  dependensi Compose UI test (ui-test 1.11 vs stack BOM saat ini). Logika frame/priority/rotation
  sudah diuji unit dan screenshot manual tersedia.
- Deteksi kepercayaan waktu hanya mendeteksi lompatan jam, bukan verifikasi NTP.
- `screen blanking`/pixel shift belum diimplementasikan (default layar tetap menyala).
- Friday slide menampilkan dua jadwal Jumat berikutnya; belum ada daftar lebih dari dua.
- Pengumuman panjang dipotong maksimal 3 baris; maksimal 3 pengumuman tampil.
- Release APK workspace masih unsigned; verifikasi memakai salinan yang di-sign debug.
- Lint 25 warning: 20 versi dependency, 5 isu resource/manifest minor.

## 7. Langkah berikutnya

- **Phase 4 — Dashboard**: login/setup React, halaman data, dan halaman `/sync` yang memakai
  endpoint Phase 2/2.5; preview rotasi dan status TV.
- **Phase 5 — Reliability**: backup/restore, CSV import, hardening, soak test.
- Setelah dashboard ada, tambahkan halaman pengaturan display untuk threshold priority,
  visibilitas Jumat, dan blanking.
