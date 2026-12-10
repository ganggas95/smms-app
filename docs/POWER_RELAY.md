# Kontrol Daya Sound System Otomatis (ESP32 + Relay)

**Status:** Desain siap bangun; firmware referensi tersedia; integrasi server SMMS = Fase 2  
**Perangkat:** ESP32 DevKit + kontaktor 25 A + selector AUTO/OFF/MANUAL  
**Komunikasi:** HTTP JSON polling + *lease* (LAN-only, tanpa cloud)  
**Gambar:** [Arsitektur](assets/power-relay-architecture.svg) ·
[Skema kelistrikan](assets/power-relay-schematic.svg)  
**Firmware:** [`firmware/smms-power-relay`](../firmware/smms-power-relay/README.md)

## 1. Ringkasan

Sistem ini menyalakan dan mematikan daya mixer/sound system secara otomatis mengikuti jadwal
audio SMMS: audio tilawah, audio sebelum shalat, penanda azan/iqamah, audio Jumat, dan hitung
mundur Imsak. Daya dinyalakan beberapa menit sebelum audio pertama dan dimatikan beberapa menit
setelah audio terakhir, sehingga mixer dan amplifier sudah siap saat audio mulai dan tidak
menganggur sepanjang hari.

Prinsip utamanya:

- **Otomatis tanpa mengorbankan manual.** Selector 3 posisi `AUTO / OFF / MANUAL` selalu tersedia
  di panel. Posisi `MANUAL` menyalakan daya tanpa bergantung pada TV, jaringan, atau firmware.
- **Gagal-aman (fail-safe OFF).** Relay hanya menyala selama memegang *lease* dari server. Jika TV
  mati, server berhenti, Wi-Fi putus, atau token salah, daya akan mati dengan sendirinya setelah
  lease habis. Tidak ada kondisi "nyala terus karena perintah terakhir tersangkut".
- **Server yang menentukan, MCU yang mengeksekusi.** Jadwal shalat, audio, Jumat, dan Ramadhan
  tetap satu sumber kebenaran di SMMS. ESP32 tidak menyimpan jadwal dan tidak punya jam sendiri
  untuk keputusan daya.
- **Local-first.** Semua komunikasi di LAN. Tidak ada broker MQTT, akun cloud, atau ketergantungan
  internet.

> **Status implementasi.** Dokumen ini adalah desain lengkap dan firmware ESP32 sudah tersedia.
> Endpoint `/api/v1/device/power/*` di server SMMS **belum diimplementasikan** pada rilis ini;
> rancangan implementasinya ada di [§10](#10-blueprint-integrasi-smms-fase-2). Sebelum server
> selesai, firmware dapat diuji memakai `firmware/smms-power-relay/tools/mock_server.py` di
> laptop (lihat [§11.3](#113-uji-bench-tanpa-server-smms)).

### 1.1 Alur kerja singkat

1. SMMS menghitung **jendela daya**: kapan audio berikutnya mulai dan berakhir.
2. ESP32 memanggil `GET /api/v1/device/power/lease` setiap 10 detik (dekat jendela) atau 60 detik
   (saat idle).
3. Server menjawab `desired: "ON"` atau `"OFF"` beserta `leaseSeconds`.
4. ESP32 menyalakan relay → kontaktor → stop kontak sound system.
5. ESP32 mengirim `POST /api/v1/device/power/report` saat status berubah dan setiap 30 detik.
6. Dashboard menampilkan status relay, beban, posisi selector, dan alarm bila ada masalah.

### 1.2 Non-tujuan

- Tidak menggantikan mixer, amplifier, atau prosesor audio; sistem ini hanya memutus/menyambung
  daya listrik.
- Tidak mengatur volume, sumber audio, atau mematikan TV.
- Tidak melakukan monitoring energi berbasis cloud. PZEM-004T hanya opsi lokal.
- Tidak menangani sistem 3 fasa pada desain dasar.

## 2. Arsitektur sistem

![Arsitektur kontrol daya](assets/power-relay-architecture.svg)

```text
┌──────────────────────────────┐         LAN / Wi-Fi          ┌─────────────────────────┐
│ Android TV                   │  GET  /device/power/lease    │ ESP32 DevKit            │
│ SMMS 1.3.0                   │ ◄──────────────────────────► │ - polling + lease       │
│ Ktor :8080 + dashboard web   │  POST /device/power/report   │ - staging relay         │
│ Room: jadwal, audio, Jumat   │                              │ - watchdog + LED        │
└──────────────┬───────────────┘                              └────────────┬────────────┘
               │ dashboard dari HP/laptop                                  │ 3,3 V / 5 V
               │                                                           │
               │                                                ┌──────────▼──────────┐
               │                                                │ KA1 modul relay 2ch │
               │                                                └──────────┬──────────┘
               │                                                           │ kontak kering
               │                                                ┌──────────▼──────────┐
   220 V ── Q1 RCD ── Q2 MCB ──────────────────────────────────►│ KM1 kontaktor 25 A  │
   (dari panel)                                                 │ koil 220 V          │
                                                                └──────────┬──────────┘
                                                                           │ L + N
                                                                ┌──────────▼──────────┐
                                                                │ T1 stop kontak 16 A │
                                                                │ mixer / amplifier   │
                                                                └─────────────────────┘

   S1 selector AUTO/OFF/MANUAL ── mengontrol koil KM1 ── jalur manual tetap bekerja
```

| Komponen | Peran |
|---|---|
| Android TV + SMMS | Menghitung jendela daya dari jadwal audio, menyajikan API, menyimpan status & log |
| Router/AP LAN | Menghubungkan TV dan ESP32; cukup switch/router lokal, tidak perlu internet |
| ESP32 | Mengambil lease, menggerakkan relay, membaca umpan balik beban, melapor status |
| KA1 modul relay 2 kanal | Menggerakkan koil kontaktor dengan sinyal 3,3 V; terisolasi optocoupler |
| KM1 kontaktor | Memutus/menyambung L dan N ke stop kontak; tahan arus besar dan induktif |
| S1 selector 3 posisi | AUTO (dikendalikan relay), OFF (paksa mati), MANUAL (paksa nyala) |
| PS1 HLK-5M05 | Catu 5 V untuk ESP32 dan koil relay, diambil sebelum kontaktor agar selalu hidup |
| Q1 RCD + Q2 MCB | Proteksi arus sisa 30 mA dan pemutus arus khusus sound system |

## 3. Asumsi, batas, dan keputusan

**Asumsi:**

- Listrik 220 V/50 Hz, satu fasa, netral tersedia, dan *earthing* berfungsi.
- Total beban mixer + amplifier + prosesor ≤ 2.200 W (±10 A). Jika lebih, lihat tabel sizing
  di [§4.5](#45-sizing-kabel-dan-proteksi).
- TV SMMS menyala 24/7 dan server memakai port 8080 (lihat catatan port di
  [§7.9](#79-konfigurasi-jaringan)).
- RCD 30 mA sudah ada atau akan dipasang; pemasangan sisi 220 V dikerjakan teknisi berkompeten.
- Perangkat sound system memiliki saklar daya mekanis yang bisa ditinggal dalam posisi ON.

**Keputusan desain:**

| Keputusan | Alasan |
|---|---|
| ESP32, bukan Arduino Uno | Wi-Fi built-in, watchdog, RAM cukup; Uno butuh shield jaringan dan lebih rapuh |
| HTTP polling + lease, bukan MQTT | Tidak perlu broker/perangkat tambahan, sesuai arsitektur local-first, sederhana dipertahankan |
| Kontaktor 2 kutub (L+N) | Stop kontak benar-benar mati; lebih aman dari saklar satu kutub |
| Selector 3 posisi *maintained* | Bisa memaksa OFF, tidak hanya memaksa ON |
| Relay hanya menggerakkan koil | Kontak relay kecil dan andal; arus besar lewat kontaktor |
| Lease 600 detik | Toleran reboot TV/router yang singkat, tetapi daya tidak pernah tertinggal menyala lama |

**Yang tidak termasuk dalam dokumen ini:** implementasi server/dashboard (lihat §10), cloud,
sistem 3 fasa, dan sertifikasi instalasi.

## 4. Daftar alat (BOM)

Harga adalah estimasi pasar Indonesia (akhir 2026), bukan penawaran resmi. Harga bervariasi
menurut kota dan merek.

### 4.1 Komponen wajib

| # | Komponen | Spesifikasi | Qty | Estimasi |
|---|---|---|---|---|
| 1 | ESP32 DevKitC V4 | ESP32-WROOM-32, USB-C, 3,3 V | 1 | Rp 95.000 |
| 2 | Modul relay 2 kanal | 5 V, optocoupler, **pin JD-VCC terpisah**, kontak 10 A/250 VAC | 1 | Rp 45.000 |
| 3 | Kontaktor | Schneider LC1D25M7 (25 A, koil 220 VAC 50/60 Hz) atau setara | 1 | Rp 275.000 |
| 4 | Blok kontak bantu | LADN11 (1 NO + 1 NC) untuk umpan balik beban | 1 | Rp 65.000 |
| 5 | MCB | 2 kutub, 10 A, 6 kA (Schneider iC60N / Chint NB1-63) | 1 | Rp 90.000 |
| 6 | RCD/RCBO | 2 kutub, 25 A, 30 mA (jika belum ada di panel) | 1 | Rp 240.000 |
| 7 | Catu daya | HLK-5M05, 5 V / 1 A, input 220 VAC | 1 | Rp 55.000 |
| 8 | Sekring | 5×20 mm 0,5 A *slow-blow* + holder | 1 | Rp 20.000 |
| 9 | Selector | 3 posisi *maintained*, 2 NO, 10 A/250 V (XB2BD33 / LW26-20 atau setara) | 1 | Rp 75.000 |
| 10 | Lampu indikator | Pilot lamp 220 V (menandakan beban hidup) | 1 | Rp 25.000 |
| 11 | MOV | 14D471K, 275 V | 2 | Rp 5.000 |
| 12 | RC snubber | 0,1 µF / 100 Ω, 630 V (X2) | 1 | Rp 15.000 |
| 13 | Kotak panel | ABS IP65 ±300×200×130 mm + rel DIN | 1 | Rp 160.000 |
| 14 | Terminal blok | DIN 10 A, 6 way + end plate | 1 set | Rp 45.000 |
| 15 | Kabel daya | NYA 2,5 mm² coklat/biru/kuning-hijau, ±3 m tiap warna | 1 set | Rp 90.000 |
| 16 | Kabel kontrol | 0,75–1,5 mm², ±3 m | 1 | Rp 15.000 |
| 17 | Cable gland | PG9/PG11 | 4 | Rp 20.000 |
| 18 | Aksesori | Ferrule, skun, label kabel, isolation tape | 1 set | Rp 30.000 |
| 19 | Stop kontak | 16 A, bertanah, + kotak (jika belum ada) | 1 | Rp 45.000 |
| 20 | Kapasitor | 470 µF/16 V + 100 nF untuk 5 V | 1 set | Rp 10.000 |
| | **Total wajib** | | | **± Rp 1.420.000** |

### 4.2 Opsi

| Opsi | Komponen | Estimasi |
|---|---|---|
| **Staging amplifier** | Kontaktor 25 A kedua, stop kontak 16 A kedua, kabel, terminal | + Rp 435.000 |
| **Monitoring daya** | PZEM-004T v3 (100 A, CT) + kabel UART | + Rp 110.000 |
| **Suhu panel** | DS18B20 + resistor 4,7 kΩ | + Rp 25.000 |
| **Alarm lokal** | Buzzer 5 V + tombol 22 mm | + Rp 45.000 |
| **Proteksi tambahan** | MCB 1P 2 A khusus rangkaian kontrol + *emergency stop* 22 mm | + Rp 95.000 |
| **Cadangan** | 1 sekring 0,5 A, 1 modul relay cadangan | + Rp 60.000 |

**Ringkasan tiga opsi:**

| Opsi | Isi | Estimasi |
|---|---|---|
| **Hemat** | Kontaktor/MCB merek ekonomis (Chint/setara), RCD dianggap sudah ada, kotak standar | ± Rp 900.000–1.000.000 |
| **Standar** | Seluruh BOM wajib di atas (Schneider + RCD + kotak IP65) | ± Rp 1.420.000 |
| **Lengkap** | Standar + staging amplifier + PZEM-004T + DS18B20 + alarm | ± Rp 2.000.000–2.200.000 |

Harga bersifat estimasi dan tidak termasuk jasa pemasangan teknisi. Opsi **Hemat** hanya boleh
dipakai jika RCD 30 mA sudah terpasang di panel dan beban dipastikan ≤2.200 W.

### 4.3 Alat kerja

Multimeter (wajib), test pen, tang potong/kupas/crimping, obeng berinsulasi, bor, isolasi,
label maker, laptop + kabel USB (flash), dan HP untuk membuka dashboard. Opsional: *clamp meter*,
*insulation tester*, dan *non-contact voltage tester*.

### 4.4 Perbandingan pilihan mikrokontroler

| Pilihan | Kelebihan | Kekurangan | Putusan |
|---|---|---|---|
| **ESP32 DevKit** | Wi-Fi + watchdog + banyak GPIO + murah | Konsumsi sedikit lebih tinggi dari ESP8266 | **Dipilih** |
| ESP8266 (Wemos D1 mini) | Lebih murah, kecil | GPIO sedikit, 1 ADC, watchdog terbatas | Alternatif 1 relay |
| Arduino Uno + shield Ethernet/Wi-Fi | Familiar | Tidak ada Wi-Fi bawaan, memori kecil, lebih mahal | Tidak disarankan |
| Raspberry Pi Pico W | Stabil, banyak GPIO | Ekosistem dan toolchain berbeda dari contoh | Alternatif |

### 4.5 Sizing kabel dan proteksi

| Total beban | Arus ± (220 V) | MCB | Kontaktor | Kabel |
|---|---|---|---|---|
| ≤ 1.000 W | ≤ 4,5 A | 2P 6 A | 25 A | 1,5 mm² |
| 1.000–2.200 W | 4,5–10 A | 2P 10 A | 25 A | 2,5 mm² |
| 2.200–4.400 W | 10–20 A | 2P 20 A | 32 A | 4 mm² |
| > 4.400 W | > 20 A | Konsultasi teknisi | 40 A+ | 6 mm² |

Catatan: amplifier memiliki arus *inrush* saat pertama menyala. Kontaktor 25 A dengan beban
≤10 A memberi margin yang cukup. Jangan memakai rating MCB tepat di batas beban.

## 5. Skema kelistrikan

![Skema kelistrikan](assets/power-relay-schematic.svg)

> Simbol pada gambar disederhanakan untuk keterbacaan. Instalasi akhir wajib mengikuti PUIL/SNI
> dan dikerjakan teknisi listrik berkompeten. Jangan menyalakan panel sebelum checklist §11
> selesai.

### 5.1 Prinsip rangkaian

1. **Jalur daya** memutus **L dan N** lewat dua kutub kontaktor. PE tidak diputus.
2. **Jalur kontrol** hanya menggerakkan koil kontaktor (±7 VA). Relay module tidak pernah
   menyambung beban sound system secara langsung.
3. **Catu ESP32** diambil **sebelum** kontaktor supaya ESP32 dan relay tetap hidup saat beban
   dimatikan.
4. **Jalur manual** memberi fasa langsung ke koil lewat posisi `MANUAL`, tanpa melewati relay.
5. **Umpan balik** memakai kontak bantu kering kontaktor, sehingga ESP32 tahu apakah beban
   benar-benar mendapat daya tanpa menyentuh 220 V.

### 5.2 Urutan rangkaian

**Jalur daya (220 V):**

```text
X1-L → Q1 (RCD 2P 30 mA) → Q2 (MCB 2P 10 A) → KM1-L1
Q2-N → KM1-L2
KM1-T1 → T1-L   (stop kontak)
KM1-T2 → T1-N
PE bar → T1-PE  (dan badan panel)
```

**Jalur kontrol koil:**

```text
Q2-L → S1 common (P)
S1 AUTO   → KA1-COM1  (dan COM2 bila staging)
S1 MANUAL → KM1-A1    (dan KM2-A1 bila staging)
S1 OFF    → tidak tersambung

KA1-NO1 → KM1-A1
KA1-NO2 → KM2-A1          (opsional, staging)
KM1-A2, KM2-A2 → N bar

MOV 275 V + RC snubber paralel dengan A1–A2 setiap koil
```

Cara kerja: pada posisi `AUTO`, fasa masuk ke kontak relay. Relay yang menutup meneruskan fasa
ke koil. Pada posisi `MANUAL`, fasa langsung ke koil. Pada posisi `OFF`, tidak ada jalur ke koil.

**Catu kontrol (5 V):**

```text
Q2-L → F1 (0,5 A) → PS1-L
Q2-N → PS1-N
PS1 +5 V → ESP32 5V/VIN dan KA1-JD-VCC
PS1 GND  → ESP32 GND dan KA1-GND
ESP32 3V3 → KA1-VCC (sisi optocoupler, jumper JD-VCC dilepas)
470 µF + 100 nF paralel di jalur 5 V dekat ESP32
```

> **Penting:** jangan memberi 5 V ke pin GPIO ESP32. VCC modul relay (sisi opto) memakai 3,3 V
> agar GPIO aman dan relay benar-benar mati saat GPIO *high*. JD-VCC (sisi koil) tetap 5 V.
> Pilih modul yang menyediakan jumper JD-VCC; modul tanpa JD-VCC bisa tidak kompatibel dengan
> logika 3,3 V.
>
> Modul relay harus **aktif LOW** (IN = LOW → relay ON). Firmware mengasumsikan polaritas ini;
> mengganti modul dengan tipe aktif HIGH tanpa mengubah firmware akan membalik logika dan
> berbahaya.

**Umpan balik beban:**

```text
KM1 13 (NO) → ESP32 GPIO34
KM1 14 (NO) → ESP32 GND
GPIO34 → resistor 10 kΩ → 3V3 (pull-up eksternal; GPIO34 tidak punya pull-up internal)
```

### 5.3 Tabel terminal

| No | Dari | Ke | Kabel | Warna |
|---|---|---|---|---|
| 1 | X1-L | Q1-L in | 2,5 mm² | Coklat |
| 2 | X1-N | Q1-N in | 2,5 mm² | Biru |
| 3 | X1-PE | PE bar | 2,5 mm² | Kuning-hijau |
| 4 | Q1-L out | Q2-L in | 2,5 mm² | Coklat |
| 5 | Q1-N out | Q2-N in | 2,5 mm² | Biru |
| 6 | Q2-L out | KM1-L1 | 2,5 mm² | Coklat |
| 7 | Q2-N out | KM1-L2 | 2,5 mm² | Biru |
| 8 | KM1-T1 | T1-L | 2,5 mm² | Coklat |
| 9 | KM1-T2 | T1-N | 2,5 mm² | Biru |
| 10 | PE bar | T1-PE | 2,5 mm² | Kuning-hijau |
| 11 | Q2-L out | F1 in | 1,5 mm² | Coklat |
| 12 | F1 out | PS1-L | 1,5 mm² | Coklat |
| 13 | Q2-N out | PS1-N | 1,5 mm² | Biru |
| 14 | PS1 +5 V | ESP32 5V + KA1-JD-VCC | 0,75 mm² | Merah |
| 15 | PS1 GND | ESP32 GND + KA1-GND | 0,75 mm² | Hitam |
| 16 | ESP32 3V3 | KA1-VCC | 0,5 mm² | Oranye |
| 17 | Q2-L out | S1 common (P) | 1,5 mm² | Coklat |
| 18 | S1 AUTO | KA1-COM1 (+COM2) | 1,5 mm² | Coklat |
| 19 | S1 MANUAL | KM1-A1 (+KM2-A1) | 1,5 mm² | Coklat |
| 20 | KA1-NO1 | KM1-A1 | 1,5 mm² | Hitam |
| 21 | KA1-NO2 | KM2-A1 (opsional) | 1,5 mm² | Hitam |
| 22 | KM1-A2 | N bar | 1,5 mm² | Biru |
| 23 | KM2-A2 | N bar (opsional) | 1,5 mm² | Biru |
| 24 | MOV/RC | Paralel A1–A2 | — | — |
| 25 | KM1-13 | ESP32 GPIO34 | 0,5 mm² | Kuning |
| 26 | KM1-14 | ESP32 GND | 0,5 mm² | Hitam |
| 27 | ESP32 GPIO26 | KA1-IN1 | 0,5 mm² | Hijau |
| 28 | ESP32 GPIO27 | KA1-IN2 (opsional) | 0,5 mm² | Hijau |
| 29 | ESP32 GND | KA1-GND | 0,5 mm² | Hitam |
| 30 | H1 (220 V) | Paralel T1-L / T1-N | 0,75 mm² | Coklat/biru |

### 5.4 Tata letak panel

- Rel DIN bagian atas: Q1, Q2, F1, KM1 (dan KM2).
- Bagian bawah: PS1, ESP32 pada *standoff* plastik, KA1 pada dudukan.
- **Barrier/plat pemisah** antara sisi 220 V dan sisi 5 V/3,3 V. Kabel 220 V dan kabel sinyal
  tidak boleh sejajar dalam satu bundel; jika harus menyilang, lakukan tegak lurus.
- Cable gland: masuk 220 V di kiri, keluar beban di kanan, sensor/LED di bawah.
- Antena ESP32 minimal 10 mm dari logam dan kabel daya.
- Beri label setiap kabel: `L-IN`, `N-IN`, `PE`, `COIL-A1`, `RELAY-CH1`, `SENSOR`, dan seterusnya.

### 5.5 Proteksi dan EMI

- RCD 30 mA di depan seluruh rangkaian (wajib untuk area dengan air/ubin).
- MOV 275 V + RC snubber paralel koil untuk menekan lonjakan saat koil lepas.
- Kapasitor 470 µF + 100 nF pada 5 V mencegah *brownout* saat Wi-Fi transmit.
- Kabel PE ke badan panel, pintu panel (jika logam), dan stop kontak.
- Jangan memakai kotak logam tertutup tanpa antena eksternal; ESP32 akan sulit terhubung.

### 5.6 Staging mixer dan amplifier

Jika mixer/DSP dan amplifier memakai dua stop kontak terpisah:

| Transisi | Urutan | Jeda |
|---|---|---|
| Power ON | CH1 (mixer/DSP) ON → CH2 (amplifier) ON | 4 detik |
| Power OFF | CH2 (amplifier) OFF → CH1 (mixer/DSP) OFF | 8 detik |

Tujuannya menghindari "pop" saat amplifier menyala sebelum mixer siap. Jika hanya satu jalur
daya, staging dilewati; keduanya menyala bersama dan itu masih dapat diterima untuk banyak
instalasi.

## 6. Mode operasi dan selector manual

Selector 3 posisi (*maintained*, bukan *spring return*) adalah kendali manual utama:

| Posisi S1 | Desired server | KA1 | KM1 | Beban | Status dilaporkan |
|---|---|---|---|---|---|
| AUTO | ON | ON | ON | ON | AUTO / ON |
| AUTO | OFF | OFF | OFF | OFF | AUTO / OFF |
| MANUAL | apa pun | apa pun | ON | ON | MANUAL |
| OFF | apa pun | apa pun | OFF | OFF | OFF |
| AUTO | ON | ON | OFF | OFF | LOAD_FAULT |
| AUTO | OFF | OFF | ON (las) | ON | MANUAL / LOAD_FAULT |

Catatan penting:

- **Posisi MANUAL tidak bisa dimatikan oleh software.** Ini disengaja: operator harus selalu bisa
  menyalakan sound system tanpa TV. Dashboard hanya menampilkan peringatan "MANUAL aktif" dan
  berapa lama beban sudah menyala.
- **Posisi OFF memaksa mati**, termasuk saat jadwal otomatis sedang ON.
- **Kegagalan kontaktor/relay** terdeteksi dari ketidaksesuaian perintah dan umpan balik beban.
  LED merah menyala dan dashboard menampilkan `LOAD_FAULT`.
- **Kontaktor las** tidak bisa diputus software; matikan lewat selector `OFF` atau MCB Q2, lalu
  ganti kontaktor.

## 7. Skema komunikasi Sistem dan mikrokontroler

### 7.1 Peran masing-masing pihak

| Pihak | Tanggung jawab | Tidak boleh |
|---|---|---|
| SMMS (server) | Menghitung `desired` dari jadwal, memberi lease, menyimpan status, audit | Mengandalkan relay untuk menyimpan jadwal |
| ESP32 | Menjalankan `desired` selama lease valid, staging, umpan balik, laporan | Menghitung jadwal shalat sendiri |
| Selector S1 | Override fisik: AUTO/OFF/MANUAL | Dianggap sebagai sensor posisi oleh software |
| Dashboard | Menampilkan status, override berdurasi, konfigurasi, log | Mengakses perangkat tanpa sesi admin |

Sumber kebenaran jadwal tetap Room di SMMS. Firmware tidak menyimpan kalender; setelah reboot,
ESP32 selalu mulai dari kondisi OFF sampai mendapat lease berikutnya.

### 7.2 Pilihan protokol

| Protokol | Latensi | Kebutuhan | Kelebihan | Kekurangan | Putusan |
|---|---|---|---|---|---|
| **HTTP/JSON polling + lease** | ≤ 10 dtk | Server Ktor yang sudah ada | Sederhana, tahan reboot, tanpa broker, mudah diaudit | Bukan *real-time* | **Dipilih** |
| MQTT | < 1 dtk | Broker (RPi/mini PC) + TLS | Retained state, cocok banyak perangkat | Perangkat & layanan tambahan, titik gagal baru | Alternatif masa depan |
| WebSocket/SSE | < 1 dtk | Ktor + koneksi persisten | Hemat request, cepat | Reconnect rumit, background Android membatasi | Tidak perlu |
| Push POST ke ESP32 | < 1 dtk | ESP32 sebagai HTTP server | Cepat | Perlu retry, IP berubah, sulit saat ESP32 reboot | *Fast-path* opsional |
| RS-485/Modbus | < 1 dtk | Konverter + kabel | Andal untuk jarak jauh | Instalasi kabel baru, tidak perlu di sini | Tidak dipakai |
| IR/RF 433 MHz | — | Remote | Murah | Tanpa umpan balik, tidak aman | Tidak dipakai |

Latensi 10 detik tidak menjadi masalah karena daya dinyalakan 5 menit sebelum audio. Lease membuat
sistem tetap benar meskipun koneksi terputus sementara.

### 7.3 Model lease (kunci fail-safe)

Server tidak mengirim perintah sekali lalu lupa. Setiap respons membawa masa berlaku
(`leaseSeconds`). ESP32 hanya mempertahankan relay ON selama lease belum kedaluwarsa.

```text
t=0      poll sukses, desired=ON, lease=600 dtk   → relay ON, leaseExpiry = t+600
t=10     poll sukses, desired=ON                  → lease diperpanjang
t=20     Wi-Fi putus
t=600    lease habis tanpa perpanjangan           → relay OFF (fail-safe)
t=610    Wi-Fi kembali, poll sukses, desired=ON   → relay ON lagi bila jendela masih aktif
```

Aturan:

1. `desired = "OFF"` → relay OFF segera, lease tidak relevan.
2. `desired = "ON"` → relay ON hanya jika `now < leaseExpiry`.
3. Lease habis → relay OFF dan status `OFFLINE_HOLD`/`LEASE_EXPIRED`.
4. Boot/reset → relay OFF sebelum Wi-Fi dinyalakan.
5. HTTP 401/403 → relay OFF segera, cooldown 60 detik, LED merah.

Konsekuensi yang perlu dipahami: bila server mati lebih lama dari lease (10 menit) saat audio
sedang berlangsung, audio akan terputus. Ini adalah trade-off keselamatan yang disengaja agar
mixer tidak menyala berjam-jam. Nilai lease dapat diubah; lihat §7.7.

### 7.4 API untuk perangkat (device-facing)

Kedua endpoint memakai header yang sama:

```http
X-Device-Id: mixer-01
X-Device-Token: <token 43 karakter base64url>
Content-Type: application/json
```

#### 7.4.1 `GET /api/v1/device/power/lease`

Contoh permintaan:

```bash
curl -s \
  -H "X-Device-Id: mixer-01" \
  -H "X-Device-Token: $SMMS_DEVICE_TOKEN" \
  http://192.168.1.10:8080/api/v1/device/power/lease
```

Contoh respons `200 OK` saat jendela aktif:

```json
{
  "deviceId": "mixer-01",
  "desired": "ON",
  "reason": "AUDIO_WINDOW",
  "windowStart": "2026-12-09T04:35:00+08:00",
  "windowEnd": "2026-12-09T05:08:30+08:00",
  "nextWindowStart": "2026-12-09T11:35:00+08:00",
  "leaseSeconds": 600,
  "pollAfterSeconds": 10,
  "serverTime": "2026-12-09T04:36:12+08:00",
  "scheduleVersion": 12
}
```

Contoh saat tidak ada jadwal:

```json
{
  "deviceId": "mixer-01",
  "desired": "OFF",
  "reason": "NO_WINDOW",
  "windowStart": null,
  "windowEnd": null,
  "nextWindowStart": "2026-12-09T11:35:00+08:00",
  "leaseSeconds": 600,
  "pollAfterSeconds": 60,
  "serverTime": "2026-12-09T09:12:44+08:00",
  "scheduleVersion": 12
}
```

| Field | Tipe | Arti |
|---|---|---|
| `deviceId` | string | ID perangkat yang dikonfigurasi admin |
| `desired` | `"ON"` \| `"OFF"` | Perintah daya saat ini |
| `reason` | enum | Alasan keputusan (lihat tabel di bawah) |
| `windowStart` | ISO-8601 \| null | Awal jendela daya yang aktif/berikutnya |
| `windowEnd` | ISO-8601 \| null | Akhir jendela daya |
| `nextWindowStart` | ISO-8601 \| null | Jendela berikutnya untuk tampilan/log |
| `leaseSeconds` | int | Masa berlaku perintah; clamp firmware 60–1800 |
| `pollAfterSeconds` | int | Jeda poll berikutnya; clamp firmware 5–120 |
| `serverTime` | ISO-8601 | Waktu server; firmware hanya mencatat |
| `scheduleVersion` | int | Naik saat jadwal/konfigurasi berubah; hanya untuk log |

| `reason` | Arti |
|---|---|
| `AUDIO_WINDOW` | Ada audio terjadwal dalam jendela daya |
| `MANUAL_OVERRIDE` | Admin memaksa ON dari dashboard (berdurasi) |
| `NO_WINDOW` | Tidak ada audio/jendela saat ini |
| `DEVICE_DISABLED` | Perangkat dinonaktifkan admin; relay harus OFF |
| `SCHEDULE_UNAVAILABLE` | Jadwal shalat/audio belum lengkap; relay OFF + peringatan |

#### 7.4.2 `POST /api/v1/device/power/report`

Dikirim saat status berubah dan setiap 30 detik sebagai *heartbeat*:

```json
{
  "relay": "ON",
  "loadPowered": true,
  "selector": "AUTO",
  "rssi": -58,
  "uptimeSeconds": 86400,
  "firmware": "1.0.0",
  "lastError": null
}
```

Respons: `204 No Content`.

| Field | Tipe | Arti |
|---|---|---|
| `relay` | `"ON"` \| `"OFF"` | Perintah relay terakhir dari firmware (CH1) |
| `loadPowered` | bool | Umpan balik kontak bantu: beban benar-benar berdaya |
| `selector` | `"AUTO"` \| `"MANUAL"` \| `"OFF"` \| null | Perkiraan mode; `null` saat transisi |
| `rssi` | int | Kekuatan Wi-Fi (dBm) |
| `uptimeSeconds` | int | Uptime firmware |
| `firmware` | string | Versi firmware |
| `lastError` | string \| null | `AUTH`, `HTTP`, `LOAD_FAULT`, `LEASE_EXPIRED`, `NONE` |

Server menyimpan `lastSeenAt`, status terakhir, dan menulis `power_event` bila ada perubahan
penting (ON/OFF, MANUAL, LOAD_FAULT, offline).

#### 7.4.3 Bentuk error

Semua error memakai bentuk yang sama dengan API SMMS yang ada:

```json
{
  "error": {
    "code": "UNAUTHORIZED",
    "message": "Token perangkat tidak valid"
  }
}
```

| HTTP | Kode | Kapan |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Body report tidak valid |
| 401 | `UNAUTHORIZED` | Token/device ID salah atau tidak ada |
| 403 | `FORBIDDEN` | Bukan jaringan lokal, atau perangkat dinonaktifkan |
| 429 | `RATE_LIMITED` | Terlalu banyak permintaan |
| 500 | `INTERNAL_ERROR` | Kesalahan server |
| 503 | `SERVICE_UNAVAILABLE` | Setup SMMS belum selesai |

### 7.5 API admin (Fase 2)

Semua endpoint admin memakai sesi dashboard + CSRF seperti endpoint lain. Bentuk pastinya
mengikuti pola `ConfigurationRoutes`/`RamadhanRoutes`.

| Method & path | Fungsi |
|---|---|
| `GET /api/v1/power/status` | Daftar perangkat + status terakhir + jendela berikutnya |
| `PUT /api/v1/power/config` | `{enabled, leadMinutes, holdMinutes, maxOnMinutes}` |
| `POST /api/v1/power/override` | `{action: "ON"\|"OFF"\|"CLEAR", minutes: 30}` |
| `GET /api/v1/power/events?limit=50` | Riwayat event perangkat |
| `POST /api/v1/power/devices/{id}/token` | Rotasi token; respons menampilkan token **sekali** |
| `POST /api/v1/power/devices/{id}/enabled` | Aktif/nonaktifkan perangkat |

Contoh override:

```json
{
  "action": "ON",
  "minutes": 30
}
```

Override `ON` menyalakan daya tanpa menunggu jadwal. Override `OFF` memaksa mati sampai batas
waktunya habis (default 30 menit, maksimum 240 menit). `CLEAR` mengembalikan kendali ke jadwal.
Semua aksi masuk audit log.

### 7.6 Autentikasi dan keamanan

- Token dibuat 32 byte acak, dikodekan base64url (43 karakter), ditampilkan sekali saat dibuat.
- Server hanya menyimpan **SHA-256** token; perbandingan memakai `MessageDigest.isEqual`
  (`TokenGenerator.constantTimeEquals`) untuk menghindari *timing attack*.
- Token dikirim lewat **header**, bukan URL, agar tidak muncul di log akses.
- Token per perangkat; rotasi langsung membatalkan token lama.
- API tetap tunduk pada `IpAllowlist` yang sudah ada: hanya loopback/RFC1918/link-local yang
  diizinkan.
- Tidak ada TLS pada desain dasar. Ini dapat diterima untuk LAN masjid yang tepercaya, tetapi
  siapa pun di LAN yang bisa menyadap HTTP dapat melihat token. Mitigasi: VLAN/SSID terpisah,
  rotasi token berkala, dan jangan memakai Wi-Fi publik. HTTPS dengan sertifikat *self-signed*
  + pinning adalah pengembangan lanjutan.
- Rate limit disarankan: maksimum 2 permintaan/detik per device, 5 kegagalan auth/menit per IP.

### 7.7 Timeout, retry, dan parameter waktu

| Parameter | Default | Rentang | Ditentukan oleh |
|---|---|---|---|
| Poll dekat jendela | 10 dtk | 5–120 dtk | Server (`pollAfterSeconds`), clamp firmware |
| Poll idle | 60 dtk | 5–120 dtk | Server |
| Lease | 600 dtk | 60–1800 dtk | Server |
| Heartbeat report | 30 dtk | — | Firmware |
| Ambang offline di dashboard | 90 dtk | — | Server |
| Cooldown setelah 401 | 60 dtk | — | Firmware |
| Timeout HTTP | 5 dtk | — | Firmware |
| Reconnect Wi-Fi | 10 dtk | — | Firmware |
| Backoff HTTP gagal | 2→4→8→16→30 dtk (timeout/5xx) | — | Firmware |
| Staging ON (CH1→CH2) | 4 dtk | — | Firmware |
| Staging OFF (CH2→CH1) | 8 dtk | — | Firmware |

Alur retry:

```text
poll gagal (timeout/5xx) → tunggu backoff → poll lagi
   lease masih valid? → relay tetap ON
   lease habis?      → relay OFF, LED merah, terus poll
poll balas 401/403 → relay OFF segera, cooldown 60 dtk, LED merah berkedip
poll balas 429     → hormati Retry-After, relay mengikuti lease yang ada
```

### 7.8 Sekuens

**Mulai (boot):**

```text
ESP32                                  SMMS
  │ relay OFF (sebelum Wi-Fi)            │
  │ Wi-Fi connect                        │
  │ GET lease ──────────────────────────►│
  │◄──────────────── 200 desired=OFF    │
  │ relay tetap OFF, LED biru            │
```

**Jendela daya buka/tutup:**

```text
04:35:02  GET lease ─────────────────────► 200 desired=ON, lease=600
04:35:02  CH1 ON (mixer)                  
04:35:06  CH2 ON (amplifier)
04:35:07  POST report {relay:ON} ────────► 204
04:45:02  GET lease ─────────────────────► 200 desired=ON (lease diperpanjang)
...
05:08:35  GET lease ─────────────────────► 200 desired=OFF
05:08:35  CH2 OFF (amplifier)
05:08:43  CH1 OFF (mixer)
05:08:44  POST report {relay:OFF} ───────► 204
```

**Server/Wi-Fi mati saat ON:**

```text
04:45  poll terakhir sukses, lease sampai 04:55
04:55  lease habis → CH2 OFF, 8 dtk, CH1 OFF, LED merah
04:55+ terus poll dengan backoff
05:02  server kembali → 200 desired=ON jika jendela masih aktif → relay ON
```

**Manual:**

```text
Operator putar S1 ke MANUAL
→ fasa langsung ke koil KM1, beban ON tanpa relay
→ ESP32 membaca aux: loadPowered=true, relay=OFF, desired=OFF
→ report selector=MANUAL
→ dashboard menampilkan peringatan "MANUAL aktif"
```

### 7.9 Konfigurasi jaringan

- Beri TV alamat IP statis atau **DHCP reservation** berdasarkan MAC. Jika IP TV berubah, ESP32
  kehilangan server dan relay akan fail-safe OFF.
- Kunci port server di **8080**. SMMS mencoba 8080–8090 jika port sibuk; jika sampai bergeser,
  ESP32 harus diubah konfigurasinya. Jangan menjalankan build debug dan release bersamaan.
- ESP32 boleh memakai DHCP reservation atau IP statis (`USE_STATIC_IP` di `config.h`).
- Hostname ESP32: `smms-relay-<deviceId>` agar mudah dicari di daftar klien router.
- Tidak perlu internet, DNS publik, atau NTP. Waktu keputusan berasal dari server; jam TV tetap
  harus benar karena jadwal shalat memakai jam tersebut (SMMS sudah punya peringatan jam).
- Uji konektivitas: buka `http://IP_TV:8080/api/v1/health` dari laptop di LAN yang sama.

## 8. Jendela daya dari jadwal audio

### 8.1 Sumber pemicu

Jendela daya dihitung dari **jadwal**, bukan dari konfirmasi pemutaran. Dengan demikian daya sudah
siap meskipun pemutaran audio mengalami keterlambatan kecil.

| Sumber | Audio mulai | Audio selesai | Jendela daya |
|---|---|---|---|
| Audio sebelum shalat | `azan - leadMinutes` | `min(azan, start + durasi)`; loop → azan | `mulai - powerLead` s.d. `selesai + hold` |
| Audio prioritas | `azan - leadMinutes` | idem | idem |
| Penanda azan | waktu azan | `+ durasi marker` (maks 5 mnt) | idem |
| Penanda iqamah | waktu iqamah | `+ durasi marker` | idem |
| Audio utama Jumat | `azan Zuhur - lead` | sesuai konfigurasi Jumat | idem |
| Audio prioritas Jumat | `azan Zuhur - lead` | berakhir di azan | idem |
| Imsak −20/−10/−5/tepat | `imsak - lead` | `+ durasi file` | idem |

`leadMinutes` adalah lead audio yang sudah ada di SMMS (1–60 menit). `powerLead` adalah tambahan
khusus daya (default 5 menit) supaya amplifier benar-benar siap sebelum audio berbunyi.

### 8.2 Parameter

| Parameter | Default | Rentang | Arti |
|---|---|---|---|
| `power.enabled` | `true` (Fase 2: default `false`) | bool | Mengaktifkan otomatisasi daya |
| `power.lead_minutes` | 5 | 2–15 | Berapa menit sebelum audio daya dinyalakan |
| `power.hold_minutes` | 3 | 0–15 | Berapa menit setelah audio terakhir daya dimatikan |
| Merge gap | 5 menit | tetap | Jendela yang berdekatan digabung |
| `power.max_on_minutes` | 90 | 30–240 | Batas pengaman satu sesi ON (alarm, bukan pemutus keras) |

### 8.3 Penggabungan, override, dan hari

1. Hitung semua kandidat jendela untuk **H−1, H, H+1** dalam zona waktu masjid.
2. Urutkan dan gabungkan jendela yang berjarak ≤ 5 menit.
3. Jika ada override ON yang belum kedaluwarsa → `desired = ON`, `reason = MANUAL_OVERRIDE`.
4. Jika ada override OFF yang belum kedaluwarsa → `desired = OFF`, meskipun ada jendela.
5. Jika `AudioEventScheduler.resolve(now)` sedang mengembalikan cue aktif → paksa ON
   (`reason = AUDIO_WINDOW`) sebagai pengaman tambahan.
6. Jika jadwal shalat hari itu belum tersedia → OFF + `SCHEDULE_UNAVAILABLE` dan peringatan
   dashboard.

Tidak ada cache harian yang wajib: server menghitung ulang tiap permintaan lease (beberapa query
SQLite). Perubahan jadwal langsung berlaku pada poll berikutnya.

### 8.4 Contoh: Subuh

Asumsi: Imsak 04:30, Subuh 04:55, iqamah Subuh 05:05, audio sebelum shalat lead 15 menit,
audio Imsak −20/−10/−5/tepat aktif, `powerLead=5`, `hold=3`.

| Waktu | Kejadian | Daya |
|---|---|---|
| 04:05 | 5 menit sebelum audio Imsak −20 | **ON** |
| 04:10 | Audio "Imsak 20 menit lagi" | ON |
| 04:20 | Audio "Imsak 10 menit lagi" | ON |
| 04:25 | Audio "Imsak 5 menit lagi" | ON |
| 04:30 | Audio waktu Imsak | ON |
| 04:40 | Audio sebelum Subuh mulai | ON |
| 04:55 | Penanda azan Subuh | ON |
| 05:05 | Penanda iqamah Subuh | ON |
| 05:05:30 | Marker iqamah selesai | ON (hold) |
| 05:08:30 | Hold 3 menit selesai | **OFF** |

Jika audio Imsak tidak diaktifkan, jendela mulai 04:35 (5 menit sebelum audio 04:40). Jika
`hold=0`, daya mati tepat setelah marker terakhir.

Contoh Jumat: audio utama lead 30 menit dan audio prioritas lead 15 menit sebelum Zuhur. Daya
menyala 35 menit sebelum azan (30 + `powerLead` 5) dan mati 3 menit setelah audio/azan terakhir.
Jumat tanpa iqamah tidak menambah jendela.

### 8.5 Kasus tepi

| Kasus | Perilaku |
|---|---|
| TV reboot di tengah jendela | Lease 600 dtk menahan relay; TV kembali < 2 menit, lease diperpanjang |
| Server mati > 10 menit | Relay OFF (fail-safe); audio berhenti, dashboard mencatat offline |
| File audio hilang | Tidak ada jendela untuk slot itu; audio lain tetap dihitung |
| Audio loop | Jendela berakhir di azan + hold |
| Hanya audio Imsak, tanpa audio azan | Jendela tetap dibuat untuk Imsak |
| Perubahan jadwal saat jendela aktif | Poll berikutnya memakai hasil baru; bisa memperpanjang/memutus |
| Perubahan tengah malam | Perhitungan H−1/H/H+1 mencegah jendela terpotong |
| Dua perangkat (mixer & lampu) | Lease terpisah per `deviceId`; jendela bisa berbeda |
| Override ON lalu jadwal habis | Override menang sampai `minutes` habis |
| Override OFF saat audio berlangsung | Daya mati; audio tetap diputar TV (tidak terdengar) |

## 9. Firmware ESP32

Kode lengkap ada di [`firmware/smms-power-relay`](../firmware/smms-power-relay/README.md).
Firmware ini adalah **implementasi referensi**; wajib diuji bench sebelum dipakai di sound system.

### 9.1 Fitur

- Wi-Fi station dengan reconnect otomatis dan hostname `smms-relay-<deviceId>`.
- Polling lease HTTP/JSON dengan header token; JSON parsing memakai ArduinoJson.
- Lease lokal di RAM: relay ON hanya selama lease valid.
- Dua kanal relay dengan staging (mixer dulu, amplifier terakhir).
- Umpan balik beban dari kontak bantu kontaktor (opsional, dapat dimatikan).
- Laporan status saat berubah + heartbeat 30 detik.
- Watchdog 30 detik; relay OFF saat boot sebelum Wi-Fi.
- LED status dan mode bench serial untuk commissioning.
- Tanpa OTA pada versi 1 (dapat ditambahkan nanti).

### 9.2 Pin map

| Fungsi | GPIO | Mode | Catatan |
|---|---|---|---|
| Relay CH1 — mixer/DSP | 26 | Output | Aktif LOW; HIGH = OFF |
| Relay CH2 — amplifier | 27 | Output | Aktif LOW; hanya jika `RELAY_STAGED` |
| Umpan balik beban (KM1 13–14) | 34 | Input | Input-only; pull-up 10 kΩ eksternal ke 3V3; kontak ke GND |
| LED hijau (beban hidup) | 25 | Output | 330 Ω ke GND |
| LED biru (online/off) | 32 | Output | 330 Ω ke GND |
| LED merah (gangguan) | 33 | Output | 330 Ω ke GND |
| Tombol lokal (opsional) | 35 | Input | Pull-up eksternal 10 kΩ; belum dipakai di v1 |
| Catu | 5V/VIN | — | Dari HLK-5M05 |
| Ground | GND | — | Common 5 V; GND modul relay disambung |

Catatan: GPIO34/35 tidak memiliki pull-up internal. Jangan hubungkan 5 V ke GPIO mana pun.

### 9.3 Konfigurasi

Salin `include/config.example.h` menjadi `include/config.h` (di-gitignore) lalu isi:

| Makro | Contoh | Keterangan |
|---|---|---|
| `WIFI_SSID` / `WIFI_PASS` | `"MasjidNet"` / `"..."` | Jaringan LAN yang sama dengan TV |
| `USE_STATIC_IP` | `0` | `1` untuk IP statis ESP32 |
| `STATIC_IP` / `GATEWAY` / `SUBNET` / `DNS1` | `"192.168.1.50"` | Hanya jika `USE_STATIC_IP=1` |
| `SMMS_HOST` | `"192.168.1.10"` | IP TV (DHCP reservation disarankan) |
| `SMMS_PORT` | `8080` | Port server SMMS |
| `DEVICE_ID` | `"mixer-01"` | Harus sama dengan device di dashboard |
| `DEVICE_TOKEN` | `"..."` | Token 43 karakter dari dashboard/mock server |
| `RELAY_STAGED` | `1` | `0` jika hanya satu kanal |
| `HAS_LOAD_SENSE` | `1` | `0` jika LADN11 tidak dipasang |
| `PIN_RELAY_A` / `PIN_RELAY_B` | `26` / `27` | Sesuai pin map |
| `PIN_LOAD_SENSE` | `34` | Umpan balik |
| `ENABLE_BENCH_SERIAL` | `1` | Perintah `on/off/auto` via Serial |
| `LEASE_FALLBACK_SECONDS` | `600` | Dipakai bila server tidak mengirim lease valid |

`config.h` berisi kredensial dan tidak boleh di-commit. `config.example.h` aman di-commit.

### 9.4 State machine

```text
                 ┌──────────────┐
                 │ BOOT/OFF_SAFE│  relay OFF, LED test, Wi-Fi mulai
                 └──────┬───────┘
                        │ Wi-Fi siap
                 ┌──────▼───────┐
                 │     SYNC     │  GET lease
                 └──┬───┬───┬───┘
       200 ON       │   │   │  401/403
       + lease      │   │   └──────────────► AUTH_REJECTED (relay OFF, cooldown 60 dtk)
                    │   │ 200 OFF
             ┌──────▼┐  └────────────► ┌──────────┐
             │AUTO_ON│                 │ AUTO_OFF │
             └──┬────┘                 └────┬─────┘
                │ lease habis              │ poll terus
                ▼                          │
         ┌─────────────┐                   │
         │FAILSAFE_OFF │◄──────────────────┘
         └──────┬──────┘
                │ poll sukses berikutnya
                └────────────► SYNC

  AUTO_ON + beban tidak terdeteksi 5 dtk → LOAD_FAULT (relay tetap ON, alarm)
  Selector MANUAL tidak mengubah state firmware; beban ON secara hardware
```

| State | Relay | LED | Keluar |
|---|---|---|---|
| `BOOT/OFF_SAFE` | OFF | semua mati | Wi-Fi siap |
| `SYNC` | tetap | biru | respons lease |
| `AUTO_ON` | ON (staging) | hijau bila beban terdeteksi | lease habis / OFF |
| `AUTO_OFF` | OFF | biru | poll |
| `FAILSAFE_OFF` | OFF | merah berkedip | poll sukses |
| `AUTH_REJECTED` | OFF | merah menyala | 60 dtk, coba lagi |
| `LOAD_FAULT` | ON | merah solid | beban terdeteksi / OFF |

### 9.5 Siklus utama (pseudocode)

```cpp
void loop() {
    esp_task_wdt_reset();
    handleSerial();
    wifiEnsureConnected();

    if (WiFi.status() == WL_CONNECTED && millis() - lastPollMs >= pollIntervalMs) {
        pollLease();            // 200 → desired + lease; 401 → relay OFF
    }

    updateLeaseState();         // lease habis? paksa OFF
    updateRelaySequence();      // staging non-blocking
    updateLoadFault();
    maybeSendReport();          // saat berubah atau tiap 30 dtk
    updateLeds();
    delay(10);
}
```

### 9.6 Aturan fail-safe

1. `setup()` menulis HIGH ke pin relay **sebelum** `pinMode(OUTPUT)` agar relay tidak *glitch* ON.
2. Tidak ada jadwal di firmware. Reboot = OFF sampai lease pertama.
3. `desired=ON` kedaluwarsa → OFF, apa pun kondisi jaringan.
4. `401/403` → OFF segera + cooldown.
5. Watchdog 30 dtk; loop tidak boleh memblokir > 1 dtk.
6. Jika `HAS_LOAD_SENSE=1` dan beban tidak terdeteksi 5 dtk setelah relay ON → `LOAD_FAULT`
   dilaporkan; relay tetap ON agar audio tidak terputus tanpa alasan listrik yang jelas.
7. Mode bench hanya untuk commissioning; jangan ditinggal aktif.

### 9.7 Build dan flashing

PlatformIO:

```bash
cd firmware/smms-power-relay
cp include/config.example.h include/config.h
# edit include/config.h (Wi-Fi, IP TV, device id, token)
pio run                 # kompilasi
pio run -t upload       # flash
pio device monitor -b 115200
```

Arduino IDE (alternatif):

1. Board Manager: **ESP32 by Espressif Systems**.
2. Library Manager: **ArduinoJson** (v7).
3. Buat sketch, salin `src/main.cpp`, buat `config.h` di folder sketch, sesuaikan.
4. Board: **ESP32 Dev Module**, upload speed 921600, flash 4 MB.
5. Serial Monitor 115200.

Firmware belum dikompilasi pada lingkungan penyusunan dokumen (toolchain tidak tersedia),
jadi lakukan `pio run` dan uji bench terlebih dahulu.

### 9.8 LED dan perintah serial

| Pola LED | Arti |
|---|---|
| Semua LED mati, relay OFF | Boot |
| Biru menyala | Online, beban mati |
| Hijau menyala | Beban hidup (aux tertutup) |
| Merah berkedip lambat | Offline, HTTP gagal, atau lease habis |
| Merah menyala | Token ditolak atau `LOAD_FAULT` |

Perintah serial (jika `ENABLE_BENCH_SERIAL=1`):

| Perintah | Fungsi |
|---|---|
| `status` | Cetak state, sisa lease, RSSI, umpan balik beban |
| `on` | Paksa relay ON (bench, 10 menit) |
| `off` | Paksa relay OFF (bench, 10 menit) |
| `auto` | Kembali mengikuti lease server |
| `wifi` | Putus dan sambung ulang Wi-Fi |
| `reboot` | Restart ESP32 |
| `help` | Daftar perintah |

Mode bench berguna saat menguji panel dengan lampu sebelum server SMMS siap.

### 9.9 Catatan implementasi dan batasan

- Relay modul aktif LOW; jangan membalik logika tanpa mengubah wiring.
- Koil relay diberi 5 V dari JD-VCC; VCC opto 3,3 V. Jangan menyambung 5 V ke GPIO.
- Lease disimpan di RAM; tidak ada RTC. Reboot selalu OFF (disengaja).
- `serverTime` hanya dicatat untuk log; keputusan memakai `millis()`.
- Tanpa TLS; lihat catatan keamanan §7.6.
- Belum ada OTA; update firmware lewat USB.
- Jika `HAS_LOAD_SENSE=0`, status `selector` tidak dapat disimpulkan dan `loadPowered`
  dilaporkan sama dengan perintah relay.

## 10. Blueprint integrasi SMMS (Fase 2)

Bagian ini **belum diimplementasikan**. Tujuannya agar pekerjaan server/dashboard dapat dimulai
tanpa keputusan desain baru.

### 10.1 Resolver jendela daya

Tambahkan `domain/power/PowerWindowResolver.kt` sebagai fungsi murni (tanpa Android/Room):

```kotlin
data class PowerWindow(
    val start: Instant,
    val end: Instant,
    val reason: PowerReason,   // AUDIO_WINDOW, IMSAK, FRIDAY, MARKER, ...
)

data class PowerDemand(
    val desired: Boolean,
    val reason: String,        // AUDIO_WINDOW, MANUAL_OVERRIDE, NO_WINDOW, ...
    val windowStart: Instant?,
    val windowEnd: Instant?,
    val nextWindowStart: Instant?,
    val scheduleVersion: Int,
)

fun resolve(
    now: Instant,
    zone: ZoneId,
    date: LocalDate,
    prayerTimes: Map<PrayerName, LocalTime>,
    iqamahTimes: Map<PrayerName, Instant>,
    events: List<AudioEvent>,
    priorityEvents: List<AudioPriorityEvent>,
    markers: List<AudioMarker>,
    fridayConfig: FridayConfig,
    isFriday: Boolean,
    imsakSchedule: ImsakSchedule?,
    existingFilePaths: Set<String>,
    powerLeadMinutes: Int,
    holdMinutes: Int,
    override: PowerOverride?,
): PowerDemand
```

Agar jadwal audio dan daya tidak pernah berbeda, ekstrak perhitungan window audio dari
`AudioEventScheduler` menjadi helper murni (mis. `AudioWindowBuilder`) dan pakai helper itu di
kedua tempat. Ini menghindari duplikasi logika `leadMinutes`, loop, marker, dan Jumat.

Aturan: hitung window H−1/H/H+1, gabung gap ≤5 menit, terapkan override, lalu jika
`AudioEventScheduler.resolve(now) != null` paksa ON.

### 10.2 Skema database (Room v8)

Dua tabel baru:

```sql
CREATE TABLE IF NOT EXISTS power_device (
    id TEXT NOT NULL PRIMARY KEY,
    name TEXT NOT NULL,
    token_hash TEXT NOT NULL,
    enabled INTEGER NOT NULL DEFAULT 1,
    lead_minutes INTEGER NOT NULL DEFAULT 5,
    hold_minutes INTEGER NOT NULL DEFAULT 3,
    max_on_minutes INTEGER NOT NULL DEFAULT 90,
    override_action TEXT,
    override_until INTEGER,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    last_seen_at INTEGER,
    last_relay TEXT,
    last_load_powered INTEGER,
    last_selector TEXT,
    last_rssi INTEGER,
    last_firmware TEXT,
    last_ip TEXT,
    last_error TEXT
);

CREATE TABLE IF NOT EXISTS power_event (
    id TEXT NOT NULL PRIMARY KEY,
    device_id TEXT NOT NULL,
    at INTEGER NOT NULL,
    type TEXT NOT NULL,
    detail TEXT
);

CREATE INDEX IF NOT EXISTS index_power_event_device_at
    ON power_event(device_id, at);
```

Langkah:

1. `AppDatabase` v7 → v8, tambahkan entity + DAO.
2. `DatabaseMigrations` migrasi 7→8.
3. Export `app/schemas/8.json` (Room schema export).
4. `MigrationTest` 7→8.
5. Backup schema mengikuti versi DB (lihat pola backup yang ada).

Tipe status `last_*` disimpan sebagai teks agar mudah diaudit. `token_hash` unik.

### 10.3 API, auth, dan route

File baru `server/routes/PowerRoutes.kt` dan `server/dto/PowerDtos.kt`:

- Device: `GET /device/power/lease`, `POST /device/power/report`.
- Admin: `GET /power/status`, `PUT /power/config`, `POST /power/override`,
  `GET /power/events`, `POST /power/devices/{id}/token`,
  `POST /power/devices/{id}/enabled`.

Perubahan `ApiModule.kt`:

1. Daftarkan `powerRoutes(api)`.
2. Tambahkan prefix `/api/v1/device/` ke `isPublicApiPath` agar intersep sesi/CSRF tidak menolak
   perangkat. **Autentikasi token tetap wajib di dalam route**; LAN allowlist tetap berlaku.
3. Rate limit sederhana (opsional) untuk endpoint device.

`SmmsApi.kt`: tambahkan `power: PowerRepository` dan `powerDemand: PowerDemandService`.

Auth perangkat:

```text
X-Device-Id + X-Device-Token
→ cari power_device by id
→ sha256Hex(token) == token_hash (constant-time)
→ enabled == 1
→ selain itu 401/403
```

Admin route memakai `call.authPrincipal()` dan CSRF yang sudah ada. Audit:
`POWER_DEVICE_CREATE`, `POWER_TOKEN_ROTATE`, `POWER_OVERRIDE`, `POWER_CONFIG_UPDATE`.

### 10.4 `PowerDemandService`

Service yang memuat konteks dan memanggil resolver:

- `prayers.getDay(today)` + `getAuxiliaryRange`.
- `iqamah.getRules()` + `getOverrides(today)`.
- `media.observeAudioEvents()`/get events, priority, markers, assets.
- `friday.getConfig()`, `friday.getByDate(today)`.
- `ramadhan.getConfig()` + konfigurasi Imsak.
- `settings` untuk `power.*`.
- `clock` dan zona masjid.

Panggil sekali per request lease (beberapa query SQLite), tanpa background job. Simpan
`last_seen_at` dan event.

### 10.5 Dashboard

Halaman baru `dashboard-web/src/pages/PowerPage.tsx`, path `/power`, nav **Daya & Relay** grup
Sistem:

- Kartu status: online/offline, relay, beban, selector, RSSI, firmware, terakhir terlihat.
- Mode: AUTO / paksa ON (durasi) / paksa OFF (durasi) / bersihkan override.
- Konfigurasi: aktif, lead, hold, batas ON.
- Perangkat: ID, token (buat/rotasi, tampil sekali), aktif/nonaktif.
- Jendela daya berikutnya dan log event.
- Peringatan: audio terjadwal tetapi perangkat offline; `LOAD_FAULT`; MANUAL aktif terlalu lama.

Tambahkan juga ringkasan status di halaman **Ringkasan** dan tipe di `lib/types.ts`.

### 10.6 File yang disentuh (perkiraan)

| Area | File |
|---|---|
| Domain | `domain/power/AudioWindowBuilder.kt`, `domain/power/PowerWindowResolver.kt` |
| DB | `data/db/entity/PowerEntities.kt`, `data/db/dao/PowerDao.kt`, `AppDatabase.kt`, `DatabaseMigrations.kt`, `app/schemas/8.json` |
| Repo | `data/repository/PowerRepository.kt`, `domain/repository/Repositories.kt` |
| Server | `server/routes/PowerRoutes.kt`, `server/dto/PowerDtos.kt`, `server/ApiModule.kt`, `server/SmmsApi.kt` |
| Wiring | `platform/AppContainer.kt` |
| Dashboard | `pages/PowerPage.tsx`, `App.tsx`, `components/Layout.tsx`, `lib/types.ts` |
| Tes | `PowerWindowResolverTest.kt`, `PowerRoutesTest.kt`, `MigrationTest` 7→8 |

### 10.7 Tes Fase 2

- Resolver: imsak cluster, pre-shalat, marker, Jumat, merge gap, override ON/OFF, lintas hari,
  jadwal kosong.
- Route: 401 tanpa token, 401 token salah, lease ON/OFF, report memperbarui status, override +
  CSRF, rotasi token membatalkan token lama, device disabled.
- Migrasi 7→8 dan backup/restore dengan DB v8.
- `pnpm --dir dashboard-web run typecheck` dan `run build`.
- E2E: TV + ESP32 + lampu beban, simulasi server mati dan Wi-Fi putus.

### 10.8 Urutan pekerjaan yang disarankan

1. Ekstrak `AudioWindowBuilder` + tes regresi `AudioEventScheduler`.
2. `PowerWindowResolver` + tes unit.
3. DB v8 + repo + tes migrasi.
4. Route device + auth + tes.
5. Dashboard + tes tipe/build.
6. Uji E2E dengan firmware dan sound system.

## 11. Instalasi dan commissioning

### 11.1 Sebelum mulai

- [ ] Beban total mixer + amplifier diukur/dihitung; MCB dan kabel sesuai §4.5.
- [ ] RCD 30 mA terpasang dan diuji dengan tombol TEST.
- [ ] Earth/netral benar; stop kontak bertanah.
- [ ] Q2 (MCB khusus sound system) terpasang; jalur lama dipindahkan dengan benar.
- [ ] Panel dalam keadaan **OFF dan terkunci**; alat ukur siap.
- [ ] Teknisi listrik berkompeten tersedia; pekerjaan tidak dilakukan sendirian.

### 11.2 Pemasangan

1. Pasang kotak panel, rel DIN, Q1/Q2/KM1/KA1/PS1/F1 sesuai tata letak §5.4.
2. Pasang barrier pemisah 220 V dan 5 V.
3. Rangkai jalur daya, lalu jalur kontrol, lalu catu 5 V. Periksa urutan dengan multimeter
   sebelum menyambung beban.
4. Pasang MOV + RC snubber pada koil; pasang kapasitor 5 V.
5. Sambungkan aux KM1 13–14 ke GPIO34/GND dengan pull-up 10 kΩ.
6. Pasang label kabel dan label bahaya.
7. Nyalakan Q2 tanpa beban; ukur tegangan koil saat S1 AUTO vs MANUAL vs OFF.
8. Pasang beban uji (lampu 40 W), bukan mixer, untuk uji pertama.

### 11.3 Uji bench tanpa server SMMS

Gunakan mock server di laptop:

```bash
cd firmware/smms-power-relay
python3 tools/mock_server.py --port 8088 --token uji-token --lease 120
```

Lalu di `config.h`: `SMMS_HOST` = IP laptop, `SMMS_PORT=8088`, `DEVICE_TOKEN="uji-token"`.
Buka `http://IP_LAPTOP:8088/mock/on` untuk memaksa ON dan `/mock/off` untuk OFF.

Yang diuji:

- [ ] Boot: relay OFF, LED biru.
- [ ] `/mock/on` → CH1 ON, 4 detik kemudian CH2 ON (jika staging).
- [ ] `/mock/off` → CH2 OFF, 8 detik kemudian CH1 OFF.
- [ ] S1 MANUAL → beban ON dan dashboard/mock menerima `selector=MANUAL`.
- [ ] S1 OFF → beban OFF walau mock meminta ON.
- [ ] Token salah → 401, relay OFF, LED merah.
- [ ] Matikan mock server → lease 120 detik habis → relay OFF.
- [ ] Matikan Wi-Fi → reconnect otomatis; lease habis → OFF.
- [ ] Cabut ESP32 saat ON → beban OFF (fail-safe).
- [ ] Tekan/weld simulasi: lepas kabel aux → `LOAD_FAULT`.
- [ ] Watchdog: biarkan 1 jam, tidak reset.

### 11.4 Uji dengan server SMMS (setelah Fase 2)

- [ ] Buat device di dashboard, salin token ke `config.h`, flash ulang.
- [ ] Pastikan `GET /api/v1/power/status` menunjukkan online.
- [ ] Buat override ON 5 menit → beban ON, status berubah.
- [ ] Ubah jadwal audio uji 10 menit ke depan → jendela muncul, relay ON lebih dulu.
- [ ] Hapus/ubah jadwal → relay mengikuti poll berikutnya.
- [ ] Reboot TV saat ON → relay tetap ON (lease), lalu pulih.

### 11.5 Uji dengan sound system

- [ ] Ganti lampu uji dengan mixer + amplifier.
- [ ] Pastikan saklar daya mixer/amp dalam posisi ON.
- [ ] Jalankan audio uji 10 menit sebelum azan; dengarkan apakah ada "pop".
- [ ] Pastikan azan/iqamah tidak terputus saat daya sudah ON.
- [ ] Uji `OFF` setelah audio; pastikan amplifier mati lebih dulu.
- [ ] Uji `MANUAL` dari panel tanpa TV.
- [ ] Soak test 7 hari; catat relay ON/OFF dan kegagalan.

### 11.6 Checklist serah terima

- [ ] Label `AUTO / OFF / MANUAL` jelas; label bahaya 220 V terpasang.
- [ ] Buku catatan: IP TV, IP ESP32, device ID, lokasi token, tanggal pasang.
- [ ] Sekring cadangan dan modul relay cadangan disimpan di panel.
- [ ] Kontak teknisi dan admin SMMS.
- [ ] Jadwal pembersihan panel (debu, serangga, kekencangan terminal) tiap 6 bulan.
- [ ] Uji RCD dan selector tiap 3 bulan.

## 12. Pemeliharaan dan troubleshooting

| Gejala | Kemungkinan | Tindakan |
|---|---|---|
| Relay tidak pernah ON | Lease ditolak/token salah | Cek LED merah, log serial, token di dashboard |
| | Server tidak terjangkau | `curl /api/v1/health` dari laptop; cek IP/port |
| | F1 putus | Ukur 5 V di PS1; ganti sekring |
| | S1 di OFF/MANUAL | Pindah ke AUTO |
| Beban ON padahal jadwal OFF | S1 di MANUAL | Pindah ke AUTO; dashboard menampilkan MANUAL |
| | Kontaktor/relay las | Matikan Q2, ganti komponen; cek MOV/RC |
| Dashboard offline | ESP32 mati/Wi-Fi | Cek LED, router, IP |
| | Port server bergeser | Kunci port 8080, restart SMMS |
| LED merah menyala | 401/403 | Rotasi token, samakan `DEVICE_TOKEN` |
| LED merah solid | `LOAD_FAULT` | Cek koil KM1, aux 13–14, selector |
| Kontaktor berdengung | Tegangan koil rendah/kotor | Ukur 220 V; kencangkan terminal; cek MOV |
| ESP32 reset berulang | *Brownout* 5 V | Ganti/tambah kapasitor, cek PSU 1 A |
| | Watchdog | Cek loop blocking; lihat serial |
| RCD trip | Isolasi/kelembapan | Lepas beban, uji bertahap; panggil teknisi |
| Suhu panel tinggi | Kontaktor/PSU | Beri ventilasi terkontrol, turunkan beban |

Perawatan rutin:

- Periksa kekencangan terminal dan tanda panas (setiap 6 bulan).
- Bersihkan debu dan sarang serangga; pastikan gland rapat.
- Uji RCD, selector, dan aux contact.
- Perbarui token bila ada pergantian pengurus.
- Backup konfigurasi SMMS sebelum perubahan besar.

## 13. Keselamatan, kepatuhan, dan risiko

### 13.1 Aturan wajib

1. **Jangan bekerja pada rangkaian bertegangan.** Matikan Q1/Q2, kunci panel, dan verifikasi
   dengan alat ukur.
2. Pemasangan mengikuti **PUIL/SNI** dan ketentuan setempat; gunakan teknisi berkompeten.
3. RCD 30 mA, *earthing* yang benar, dan kabel berukuran sesuai arus.
4. Gunakan terminal, ferrule, dan torsi yang benar; jangan menyambung kabel dengan puntiran.
5. Pisahkan secara fisik dan visual sisi 220 V dari sisi 5 V/3,3 V.
6. Jangan mencampur kabel 220 V dan kabel sinyal dalam satu bundel.
7. Beri label "BAHAYA 220 V", "AUTO/OFF/MANUAL", dan identitas panel.
8. Uji dengan lampu sebelum menghubungkan sound system.
9. Jangan menutup ventilasi PSU/kontaktor secara berlebihan.
10. Sediakan pemutus darurat (MCB Q2) yang mudah dijangkau.

### 13.2 Batas keselamatan perangkat lunak

- Lease 600 detik membatasi daya menyala tanpa pengawasan server.
- Boot selalu OFF.
- Watchdog dan relay aktif-LOW membuat reset = OFF.
- Auth gagal = OFF.
- Batas `power.max_on_minutes` (default 90) untuk alarm sesi tidak wajar.

### 13.3 Risiko residual

| Risiko | Mitigasi |
|---|---|
| Operator meninggalkan S1 di MANUAL | Alarm dashboard; label; pemeriksaan harian |
| Kontaktor las | Ganti; alarm aux; MCB sebagai pemutus |
| Server mati > lease saat audio | Monitor uptime TV; UPS kecil untuk TV/ESP32 (opsional) |
| Kabel/netral salah | Teknisi berkompeten; uji polaritas dan earth |
| Kelembapan/air | Kotak IP65; gland; jangan di dekat wudhu/air |
| Petir | Gunakan SPD panel bila instalasi memungkinkan |
| Token bocor | Rotasi token; LAN tepercaya/VLAN |

## 14. Lampiran

### 14.1 Istilah

| Istilah | Arti |
|---|---|
| **Lease** | Izin sementara dari server; relay ON hanya selama izin berlaku |
| **Desired** | Perintah daya dari server (`ON`/`OFF`) |
| **Window** | Rentang waktu ketika daya dibutuhkan |
| **Lead** | Waktu persiapan sebelum audio mulai |
| **Hold** | Waktu tunda setelah audio selesai |
| **NO/NC** | Normally Open / Normally Closed |
| **Aux contact** | Kontak bantu kontaktor untuk umpan balik |
| **RCD** | Residual Current Device (proteksi arus sisa) |
| **Staging** | Menyalakan/mematikan mixer dan amplifier berurutan |
| **Fail-safe** | Kondisi aman saat terjadi kegagalan (di sini: OFF) |

### 14.2 Referensi

- PUIL 2011/2020 dan SNI terkait instalasi listrik tegangan rendah.
- Datasheet Schneider TeSys D LC1D25 dan LADN11.
- Datasheet Hi-Link HLK-5M05.
- Datasheet modul relay Songle SRD-05VDC-SL-C.
- ArduinoJson v7 dan ESP32 Arduino Core.
- Dokumen internal: [Audio penanda, waktu tambahan, dan Jumat](PRAYER_EXTRAS.md),
  [Fitur Ramadhan](RAMADHAN.md), [Rencana pengujian](TEST_PLAN.md).

### 14.3 Riwayat revisi

| Revisi | Tanggal | Perubahan |
|---|---|---|
| 1.0 | 2026-12-08 | Desain awal, BOM, skema, protokol lease, firmware referensi |


