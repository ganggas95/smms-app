# Firmware Relay ESP32 — SMMS Power Relay

Firmware untuk node daya sound system: menerima *lease* dari server SMMS melalui HTTP/JSON,
menyalakan kontaktor lewat modul relay, dan mematikan daya secara fail-safe bila lease habis
atau token ditolak.

> **Status:** firmware referensi v1.0.0. Endpoint `/api/v1/device/power/*` di SMMS belum
> diimplementasikan pada rilis ini (lihat [blueprint Fase 2](../../docs/POWER_RELAY.md#10-blueprint-integrasi-smms-fase-2)).
> Untuk uji bench, gunakan `tools/mock_server.py` di laptop.
> Firmware belum dikompilasi/diuji pada perangkat keras dalam penyusunan repo ini; lakukan
> `pio run` dan uji bench sebelum menghubungkan sound system.

## Isi folder

| File | Fungsi |
|---|---|
| `platformio.ini` | Konfigurasi build PlatformIO (ESP32 DevKit, ArduinoJson) |
| `include/config.example.h` | Template konfigurasi; salin menjadi `include/config.h` |
| `src/main.cpp` | Firmware lengkap |
| `tools/mock_server.py` | Server tiruan untuk uji bench tanpa SMMS |
| `README.md` | Dokumen ini |

## Kebutuhan

- ESP32 DevKitC / ESP32-WROOM-32.
- Modul relay 2 kanal 5 V dengan optocoupler dan jumper JD-VCC.
- Catu 5 V dari HLK-5M05 (atau adaptor 5 V/1 A) yang diambil **sebelum** kontaktor.
- Kontaktor 25 A koil 220 V, kontak bantu (LADN11), selector 3 posisi, MCB, RCD.
- PlatformIO (VS Code) atau Arduino IDE + board ESP32 + library ArduinoJson v7.

Rangkaian lengkap, BOM, dan peringatan keselamatan ada di
[docs/POWER_RELAY.md](../../docs/POWER_RELAY.md) dan
[skema kelistrikan](../../docs/assets/power-relay-schematic.svg).

## Pin map

| Fungsi | GPIO | Catatan |
|---|---|---|
| Relay CH1 — mixer/DSP | 26 | Aktif LOW; HIGH = OFF |
| Relay CH2 — amplifier | 27 | Hanya jika `RELAY_STAGED=1` |
| Umpan balik beban | 34 | Input-only; pull-up 10 kΩ eksternal; kontak aux 13–14 ke GND |
| LED hijau (beban hidup) | 25 | 330 Ω ke GND |
| LED biru (online/off) | 32 | 330 Ω ke GND |
| LED merah (gangguan) | 33 | 330 Ω ke GND |
| Tombol lokal | 35 | Belum dipakai v1 |

Modul relay: **VCC (sisi opto) = 3,3 V ESP32**, **JD-VCC (koil) = 5 V dari PSU**, jumper
JD-VCC dilepas. Jangan memberi 5 V ke GPIO ESP32.

## Konfigurasi

```bash
cp include/config.example.h include/config.h
$EDITOR include/config.h
```

Isi minimal:

```cpp
#define WIFI_SSID "MasjidNet"
#define WIFI_PASS "..."
#define SMMS_HOST "192.168.1.10"   // IP TV
#define SMMS_PORT 8080
#define DEVICE_ID "mixer-01"
#define DEVICE_TOKEN "token-dari-dashboard"
```

`config.h` berisi kredensial dan tidak di-commit.

## Build dan flash

PlatformIO:

```bash
pio run                 # compile
pio run -t upload       # flash
pio device monitor -b 115200
```

Arduino IDE:

1. Board Manager → **ESP32 by Espressif Systems**.
2. Library Manager → **ArduinoJson** v7.
3. Buat sketch, salin `src/main.cpp`, buat `config.h` di folder sketch.
4. Board **ESP32 Dev Module**, upload 921600, Serial Monitor 115200.

## Uji bench tanpa server SMMS

Terminal 1 (laptop):

```bash
python3 tools/mock_server.py --port 8088 --token uji-token --lease 120
```

Terminal 2:

```bash
curl http://127.0.0.1:8088/mock/on
# perhatikan log mock: lease → ON
curl http://127.0.0.1:8088/mock/off
```

Di `config.h`:

```cpp
#define SMMS_HOST "IP_LAPTOP"
#define SMMS_PORT 8088
#define DEVICE_ID "mixer-01"
#define DEVICE_TOKEN "uji-token"
```

Yang perlu terlihat di Serial:

```text
Wi-Fi terhubung, IP=192.168.1.50 RSSI=-58
lease: desired=ON lease=120s poll=10s
relay: CH2 ON (staging selesai)
report ← relay=ON load=true selector=AUTO ...
```

Uji skenario:

- Token salah → `lease: token/device ditolak`, relay OFF, LED merah.
- Matikan mock server → setelah lease habis (±120 dtk) relay OFF.
- Matikan Wi-Fi → firmware reconnect otomatis; lease berjalan tetap.
- Putar selector ke MANUAL → beban ON walau relay OFF; mock menerima `selector=MANUAL`.
- Putar selector ke OFF → beban OFF walau mock meminta ON.
- Cabut kontak bantu aux → `LOAD_FAULT`.
- Uji staging: CH1 dulu, 4 detik kemudian CH2; saat OFF, CH2 dulu, 8 detik kemudian CH1.

## Perintah serial (mode bench)

Aktif bila `ENABLE_BENCH_SERIAL=1`.

| Perintah | Fungsi |
|---|---|
| `status` | Status desired, CH1/CH2, beban, sisa lease, RSSI, error |
| `on` | Paksa relay ON 10 menit (abaikan server) |
| `off` | Paksa relay OFF 10 menit |
| `auto` | Kembali mengikuti lease server |
| `wifi` | Putus dan sambung ulang Wi-Fi |
| `reboot` | Restart ESP32 |
| `help` | Daftar perintah |

Gunakan hanya saat commissioning. Jangan tinggalkan mode bench aktif.

## Arti LED

| Pola | Arti |
|---|---|
| Semua LED mati, relay OFF | Boot / inisialisasi |
| Biru menyala | Online, beban mati |
| Hijau menyala | Beban hidup (aux tertutup) |
| Merah berkedip | Offline, lease habis, atau HTTP gagal |
| Merah menyala | Token ditolak atau `LOAD_FAULT` |

## Perilaku lease (ringkas)

1. Setiap poll sukses memberi `leaseSeconds` (600 detik default dari server).
2. Relay hanya ON selama lease belum habis.
3. `desired=OFF` → relay OFF segera (dengan staging).
4. Lease habis → OFF, lalu firmware terus mencoba poll.
5. HTTP 401/403 → OFF segera, cooldown 60 detik.
6. Boot selalu OFF; tidak ada jadwal di firmware.

## Troubleshooting

| Gejala | Periksa |
|---|---|
| Tidak bisa konek Wi-Fi | SSID/password; ESP32 hanya 2,4 GHz |
| `HTTP -1` berulang | IP TV, port 8080, firewall/router; coba `curl /api/v1/health` dari laptop |
| 401 terus | Token/device ID; rotasi token di dashboard |
| Relay tidak bunyi | 5 V PSU, kabel IN, VCC 3,3 V, jumper JD-VCC |
| Beban tetap mati saat relay ON | Selector OFF, kontaktor/koil, MCB Q2 |
| `LOAD_FAULT` | Aux 13–14, pull-up 10 kΩ, koil kontaktor |
| ESP32 reset berulang | PSU 1 A, kapasitor 470 µF, kabel 5 V |
| Port berubah 8081+ | Kunci port 8080; jangan jalankan build debug bersamaan |
| Suhu kotak tinggi | Ventilasi, turunkan beban, cek kontaktor |

## Keamanan dan keselamatan

- Jangan membuka panel 220 V saat bertegangan. Matikan Q1/Q2 dan kunci.
- Perangkat ini hanya bekerja di LAN; token dikirim lewat header HTTP tanpa TLS.
  Gunakan LAN/VLAN tepercaya dan rotasi token bila perlu.
- Kontak relay hanya menggerakkan koil kontaktor, bukan beban sound system secara langsung.
- Uji dengan lampu 40 W sebelum menghubungkan mixer/amplifier.
- Instalasi sisi 220 V wajib oleh teknisi berkompeten sesuai PUIL/SNI.

## Verifikasi

- Firmware disusun untuk ESP32 Arduino core 2.x (platform espressif32 6.x).
- Belum ada kompilasi pada lingkungan penyusunan; jalankan `pio run` untuk memastikan.
- Kontrak API mengikuti [docs/POWER_RELAY.md §7](../../docs/POWER_RELAY.md#7-skema-komunikasi-sistem-dan-mikrokontroler).
