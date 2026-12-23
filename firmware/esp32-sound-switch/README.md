# Firmware Switch Daya Sound System — ESP32

Firmware untuk menyalakan/mematikan daya amplifier dan sound system masjid lewat modul relay.
Perangkat berjalan sebagai web server kecil di LAN dan menyediakan API JSON idempoten untuk
dashboard SMMS. Sakelar fisik dan LCD I2C tetap bekerja tanpa jaringan.

> **Status:** v1.3.0, kontrol manual + RTC I2C + jam di LCD + telemetri reset/brownout +
> sensor suhu DS18B20. Belum ada jadwal otomatis atau protokol *lease*. Status relay adalah
> status perintah firmware, bukan sensor beban.

## Isi folder

| File | Fungsi |
|---|---|
| `platformio.ini` | Build PlatformIO (ESP32 DevKit, LiquidCrystal_I2C, RTClib) |
| `include/config.example.h` | Template konfigurasi; salin menjadi `include/config.h` |
| `src/main.cpp` | Firmware lengkap |
| `tools/mock_device.py` | Mock perangkat untuk uji dashboard tanpa hardware |
| `README.md` | Dokumen ini |

## Kebutuhan

- ESP32 DevKitC / ESP32-WROOM-32.
- Modul relay 1 kanal 5 V dengan optocoupler (aktif LOW).
- LCD I2C 16×2 (opsional; bisa dimatikan lewat konfigurasi).
- RTC I2C (DS3231/DS1307/PCF8523/PCF8563) + baterai CR2032, berbagi bus dengan LCD.
- DS18B20 (probe suhu) + pull-up 4,7 kΩ ke 3,3 V; DQ ke GPIO4.
- Catu 5 V/1 A untuk ESP32 yang diambil **sebelum** kontaktor.
- Kontaktor 2 kutub 25 A, MCB, RCD 30 mA, dan kotak panel.
- PlatformIO (VS Code) atau Arduino IDE + board ESP32 + library `LiquidCrystal_I2C`,
  `RTClib`, `Adafruit BusIO`, `OneWire`, dan `DallasTemperature`.

## Pin map

| Fungsi | GPIO | Catatan |
|---|---|---|
| Relay | 27 | Aktif LOW (`RELAY_ACTIVE_LOW=1`); HIGH = OFF |
| Sakelar fisik | 26 | `INPUT_PULLUP`; sakelar toggle ke GND |
| LCD/RTC SDA | 21 | Bus I2C bersama LCD dan RTC |
| LCD/RTC SCL | 22 | Bus I2C bersama LCD dan RTC |
| DS18B20 DQ | 4 | Pull-up 4,7 kΩ ke 3,3 V; VDD 3,3 V |

### RTC I2C

RTC dan LCD dihubungkan paralel ke bus I2C yang sama:

| Modul RTC | VCC | GND | SDA | SCL | Alamat I2C |
|---|---|---|---|---|---|
| DS3231 / DS1307 / PCF8523 | 3V3 | GND | GPIO21 | GPIO22 | 0x68 |
| PCF8563 | 3V3 | GND | GPIO21 | GPIO22 | 0x51 |

- Pasang baterai CR2032 pada modul RTC agar waktu bertahan saat daya putus.
- LCD umumnya di alamat `0x27` atau `0x3F`; tidak bentrok dengan alamat RTC.
- Jangan memberi 5 V ke pin SDA/SCL ESP32. Catu modul RTC dari 3,3 V.
- Jika RTC tidak terdeteksi, firmware memindai bus I2C dan mencetak alamat yang ditemukan
  ke Serial (`[i2c] ditemukan 0x..`). Ini memudahkan pengecekan wiring.

### DS18B20 (suhu box)

| Sensor | VDD | GND | DQ | Pull-up |
|---|---|---|---|---|
| DS18B20 | 3V3 | GND | GPIO4 | 4,7 kΩ ke 3V3 |

- Jangan memberi 5 V ke VDD/DQ DS18B20.
- Tanpa pull-up 4,7 kΩ, sensor biasanya tidak terdeteksi.
- Probe waterproof: merah = VDD, hitam = GND, kuning/putih = DQ (periksa datasheet produk).
- Kabel panjang: gunakan twisted pair/shielded dan jauhkan dari kabel 220 V/kontaktor.
- Nilai suhu tampil di dashboard **Daya & Sound System** dan halaman LCD saat sensor siap.

## Keselamatan

- Jangan memutus daya amplifier langsung dengan modul relay murah. Gunakan relay untuk
  menggerakkan **koil kontaktor**, lalu kontaktor memutus L+N ke stopkontak sound system.
- Modul relay harus diberi VCC 3,3 V (sisi opto) dan JD-VCC 5 V dari PSU; jangan memberi 5 V ke
  GPIO ESP32.
- Catu 5 V ESP32 diambil sebelum kontaktor agar perangkat tetap hidup saat beban dimatikan.
- Uji dengan lampu 40 W sebelum menghubungkan mixer/amplifier.
- Instalasi 220 V wajib oleh teknisi berkompeten sesuai PUIL/SNI. Jangan membuka panel saat
  bertegangan.

## Konfigurasi

```bash
cp include/config.example.h include/config.h
$EDITOR include/config.h
```

Isi minimal:

```cpp
#define WIFI_SSID "MasjidNet"
#define WIFI_PASS "..."
#define DEVICE_NAME "Sound System Masjid"
#define API_TOKEN ""          // kosong = tanpa autentikasi
```

Konfigurasi RTC (default sudah aktif untuk DS3231):

```cpp
#define ENABLE_RTC 1
#define RTC_TYPE 0            // 0=DS3231, 1=DS1307, 2=PCF8523, 3=PCF8563
#define RTC_SYNC_NTP 1        // sinkronkan dari NTP saat Wi-Fi/internet tersedia
#define NTP_SERVER "id.pool.ntp.org"
#define RTC_UTC_OFFSET_SECONDS (8 * 3600)  // WITA; WIB=7*3600, WIT=9*3600
```

Konfigurasi sensor suhu DS18B20 (default aktif):

```cpp
#define ENABLE_TEMP_SENSOR 1
#define TEMP_SENSOR_PIN 4
#define TEMP_SENSOR_RESOLUTION 12          // 9–12 bit
#define TEMP_SENSOR_INTERVAL_MS 5000
#define TEMP_WARN_C 45.0
#define TEMP_CRITICAL_C 60.0
```

- `TEMP_WARN_C`/`TEMP_CRITICAL_C` menentukan status `WARN`/`CRITICAL` di `/status` dan dashboard.
- `TEMP_SENSOR_INTERVAL_MS` mengatur jeda antarpembacaan; konversi 12-bit memakan ±750 ms dan
  dijalankan non-blocking.

- Modul DS3231 paling umum; gunakan `RTC_TYPE 0`. Untuk DS1307 gunakan `1`, PCF8523 `2`,
  PCF8563 `3` (alamat 0x51).
- Waktu RTC disimpan sebagai waktu lokal. NTP dipakai untuk mengisi/mengoreksi RTC satu kali
  setelah Wi-Fi terhubung; bukan pengganti jadwal di SMMS.
- `LCD_PAGE_ROTATE_MS` (default 4000) mengatur pergantian baris kedua LCD antara status relay,
  IP, dan suhu (bila sensor DS18B20 siap). Isi 0 untuk selalu menampilkan status relay.

- `config.h` berisi kredensial dan sudah masuk `.gitignore`. Jangan commit.
- Gunakan DHCP reservation/static IP agar alamat perangkat tidak berubah.
- ESP32 hanya mendukung Wi-Fi 2,4 GHz.
- Jika `API_TOKEN` diisi, halaman web perangkat menjadi read-only dan endpoint kontrol/status
  memerlukan token. Dashboard SMMS mengirim token lewat header `X-Auth-Token`.

## Build dan flash

PlatformIO:

```bash
cd firmware/esp32-sound-switch
cp include/config.example.h include/config.h
pio run                 # compile
pio run -t upload       # flash
pio device monitor -b 115200
```

Arduino IDE:

1. Board Manager → **ESP32 by Espressif Systems**.
2. Library Manager → **LiquidCrystal I2C** (mis. Frank de Brabander) atau library I2C LCD
   kompatibel, **RTClib** (Adafruit), dan **Adafruit BusIO**.
3. Buat sketch, salin `src/main.cpp`, buat `config.h` di folder sketch.
4. Board **ESP32 Dev Module**, upload 921600, Serial Monitor 115200.

## Endpoint

| Method | Path | Auth | Respons |
|---|---|---|---|
| GET | `/` | tidak | Halaman HTML status |
| GET | `/status` | token* | JSON kanonik |
| GET | `/health` | tidak | JSON legacy (kompatibel) |
| GET/POST | `/on` | token* | `{"ok":true,"relayOn":true}` |
| GET/POST | `/off` | token* | `{"ok":true,"relayOn":false}` |
| GET | `/toggle` | token* | 303 ke `/` |
| GET | `/time` | token* | JSON waktu RTC |
| GET/POST | `/time/set?epoch=<detik>` | token* | Set RTC dari epoch UTC |

\* Token wajib bila `API_TOKEN` tidak kosong; header `X-Auth-Token` atau query `?token=`.

Contoh set waktu RTC dari waktu HP/laptop:

```bash
curl -s "http://192.168.1.50/time/set?epoch=$(date +%s)"
```

Nilai `epoch` adalah detik UTC (bukan waktu lokal); firmware menambahkan
`RTC_UTC_OFFSET_SECONDS`, misalnya +8 jam untuk WITA. Halaman web menyediakan tombol **SET RTC**
bila token API kosong.

Contoh:

```bash
curl -s http://192.168.1.50/status
curl -s -X POST http://192.168.1.50/on
curl -s -X POST -H "X-Auth-Token: rahasia" http://192.168.1.50/off
curl -s http://192.168.1.50/health
```

Contoh `/status`:

```json
{
  "ok": true,
  "device": "Sound System Masjid",
  "firmware": "1.3.0",
  "relay": 1,
  "relayOn": true,
  "wifiConnected": true,
  "ip": "192.168.1.50",
  "rssiDbm": -58,
  "rtcReady": true,
  "rtcValid": true,
  "rtcSource": "DS3231",
  "rtcSynced": true,
  "rtcTime": "2026-12-18T17:32:06",
  "resetReason": "POWERON",
  "resetReasonCode": 1,
  "bootCount": 37,
  "brownoutCount": 0,
  "tempSensorEnabled": true,
  "tempSensorReady": true,
  "tempSensorCount": 1,
  "tempSensorAddress": "28:FF:00:00:00:00:00:01",
  "tempC": 34.5,
  "tempValid": true,
  "tempUpdatedSec": 3,
  "tempStatus": "OK",
  "tempWarnC": 45.0,
  "tempCriticalC": 60.0,
  "uptimeSec": 8432,
  "freeHeapBytes": 231544
}
```

## Perilaku

- **Boot selalu OFF.** Relay di-latch OFF sebelum pin menjadi output; tidak ada pulsa nyala.
- **Sakelar fisik** (`SWITCH_MOMENTARY=0`, default) membalik relay pada setiap perubahan level
  yang stabil. Untuk tombol tekan, set `SWITCH_MOMENTARY=1` agar aksi hanya saat ditekan.
- **LCD**:
  - Bila RTC valid: baris 1 menampilkan `HH:MM:SS DD/MM` (waktu lokal); baris 2 bergantian
    `AMP: NYALA/MATI` dan IP/Wi-Fi setiap `LCD_PAGE_ROTATE_MS`.
  - Bila RTC terdeteksi tetapi belum diset: baris 1 bergantian IP dan `RTC belum diset`.
  - Bila RTC tidak terdeteksi: baris 1 bergantian IP dan `RTC tidak ada`.
  - Bila RTC dimatikan di config: perilaku lama (IP di baris 1, relay di baris 2).
- **RTC** terus berjalan dari baterai CR2032. Bila Wi-Fi/internet tersedia, RTC disinkronkan
  dari NTP satu kali per boot. Tanpa internet, RTC tetap dipakai apa adanya; waktu bisa diset
  lewat tombol web atau `/time/set`.
- **Telemetri reset**: saat boot firmware membaca `esp_reset_reason()` lalu menambah `bootCount`
  dan, bila reset terakhir `BROWNOUT`, `brownoutCount` di NVS `smms-pwr`. Nilai ini dikirim lewat
  `/status` dan dicetak di Serial sebagai `[boot] reason=... bootCount=... brownoutCount=...`.
- **Wi-Fi** disambung ulang otomatis setiap 10 detik tanpa memblokir loop.
- **Halaman web** menyegarkan diri setiap 5 detik. Bila token diisi, tombol kontrol disembunyikan.

## Uji bench tanpa hardware

Terminal 1:

```bash
python3 tools/mock_device.py --port 8000
# atau dengan token:
python3 tools/mock_device.py --port 8000 --token rahasia
```

Terminal 2:

```bash
curl -s http://127.0.0.1:8000/status
curl -s -X POST http://127.0.0.1:8000/on
curl -s -X POST http://127.0.0.1:8000/off
```

Lalu di dashboard SMMS isi URL perangkat dengan `IP-laptop:8000` (bukan `127.0.0.1`, karena
permintaan berasal dari TV).

## Troubleshooting

| Gejala | Periksa |
|---|---|
| Tidak bisa konek Wi-Fi | SSID/password; ESP32 hanya 2,4 GHz; sinyal |
| Serial Monitor berisi karakter acak (`ÿ`, `�`, `\|`) | Baud monitor harus **115200**, 8N1; pilih port CP2102 (`/dev/cu.usbserial-*`); tutup monitor lain; tekan EN sebentar lalu lihat 10 baris pertama |
| Halaman web tidak terbuka | IP perangkat, satu LAN dengan klien, firewall |
| `401 UNAUTHORIZED` | Token di dashboard SMMS berbeda dengan `API_TOKEN` |
| Relay tidak berbunyi | Catu 5 V, kabel IN, VCC 3,3 V, jumper JD-VCC, level aktif relay |
| Beban tetap mati saat relay ON | Sakelar amplifier, kontaktor/koil, MCB |
| LCD kosong | Alamat I2C (`0x27`/`0x3F`), kabel SDA/SCL, kontras |
| LCD menampilkan `RTC tidak ada` | Wiring RTC (VCC 3V3/GND/SDA21/SCL22), `RTC_TYPE`, Serial `[i2c]`; LCD dan RTC harus satu bus |
| LCD menampilkan `RTC belum diset` | Belum ada NTP; tekan **SET RTC** di halaman web atau `/time/set?epoch=...`; cek baterai CR2032 |
| Jam RTC meleset | `RTC_UTC_OFFSET_SECONDS` (WITA +8 jam); `RTC_TYPE`; baterai; NTP tidak terjangkau |
| RTC terbaca tetapi tanggal salah | Pastikan RTC_TYPE sesuai chip; waktu RTC disimpan sebagai waktu lokal, bukan UTC |
| ESP32 reset berulang | PSU 1 A, kapasitor 470 µF, kabel 5 V; lihat `resetReason`/`brownoutCount` |
| `resetReason` = `BROWNOUT` | Tegangan 5 V/3,3 V drop; pisahkan catu koil relay, tambah snubber/flyback, cek jalur kontaktor |
| `bootCount` naik terus | ESP32 reboot berulang; cek Serial `[boot]`, PSU, dan EMI |
| `tempStatus` = `NO_SENSOR` | Wiring DQ GPIO4, VDD 3V3, GND, dan pull-up 4,7 kΩ |
| `tempStatus` = `STALE` | Pembacaan terakhir gagal; cek kabel probe/1-Wire, nilai terakhir tetap tampil |
| Suhu tidak masuk akal | VDD 3V3, probe asli DS18B20, kabel panjang/terlalu dekat kontaktor |
| Relay nyala saat boot | Cek `RELAY_ACTIVE_LOW` dan urutan pin |

## Verifikasi

Build diverifikasi pada 2026-12-23 dengan PlatformIO Core 6.2.0, platform `espressif32` 6.13.0
(Arduino core 2.0.17), LiquidCrystal_I2C 1.1.4, RTClib 2.1.4, Preferences 2.0.0, OneWire 2.3.8,
dan DallasTemperature 3.11.0:

```text
RAM:   [=         ]  14.0% (used 46012 bytes from 327680 bytes)
Flash: [======    ]  64.1% (used 840757 bytes from 1310720 bytes)
========================= [SUCCESS] Took 24.00 seconds =========================
```

Build berhasil; pengujian RTC/LCD pada perangkat fisik dan modul RTC Anda tetap wajib
sebelum dipakai di panel.

Uji bench dengan lampu 40 W dan `tools/mock_device.py` tetap wajib sebelum menghubungkan sound
system. Kontrak API mengikuti [`docs/ESP32_SOUND_SWITCH.md`](../../docs/ESP32_SOUND_SWITCH.md).
