# Switch Daya Sound System via ESP32

**Status:** v1.4 — kontrol manual + otomatisasi jadwal audio/shalat dari dashboard SMMS + RTC I2C + jam di LCD + telemetri reset/brownout + sensor suhu DS18B20  
**Perangkat:** ESP32 DevKit + modul relay 1 kanal + LCD I2C + RTC I2C + DS18B20 + sakelar fisik  
**Komunikasi:** HTTP JSON di LAN; SMMS menjadi klien, ESP32 menjadi server  
**Firmware:** [`firmware/esp32-sound-switch`](../firmware/esp32-sound-switch/README.md)

## 1. Ringkasan

Fitur ini menyalakan dan mematikan daya amplifier/sound system dari dashboard SMMS melalui relay
ESP32. Takmir membuka halaman **Daya & Sound System**, menekan **Nyalakan** atau **Matikan**, dan
melihat status perangkat (online, relay, IP, RSSI, uptime, firmware).

Firmware v1.1 menambahkan RTC I2C (DS3231/DS1307/PCF8523/PCF8563) yang berbagi bus dengan LCD.
Waktu RTC ditampilkan sebagai jam di LCD, dapat disinkronkan dari NTP, dan bisa diset manual
melalui endpoint perangkat.

Firmware v1.2 menambahkan **telemetri reset daya**: alasan reset terakhir, jumlah boot, dan jumlah
brownout. Data ini dikirim di `/status` dan ditampilkan di kartu **Diagnostik mikrokontroler** pada
halaman **Daya & Sound System**. Ini berguna untuk mendeteksi gangguan catu daya/EMI saat relay
atau amplifier switching.

SMMS menambahkan **otomatisasi daya**: relay dapat dinyalakan X detik sebelum audio pertama suatu
shalat dan dimatikan setelah jendela shalat selesai. Pengaturan ada di halaman **Daya & Sound
System**; tombol manual tetap tersedia.

Yang **tidak** dilakukan v1:

- Tidak ada jadwal di firmware; otomatisasi dihitung SMMS dan dikirim lewat HTTP.
- Tidak ada protokol *lease* atau fail-safe dari sisi server.
- Tidak ada sensor beban; status relay adalah status perintah firmware, bukan bukti amplifier
  menyala.
- Tidak ada kontrol multi-perangkat.

Auto-on mengikuti audio pertama per shalat (audio utama, prioritas, penanda azan/iqamah, Jumat,
atau Imsak). Auto-off memakai akhir jendela shalat/recovery. Perintah mati ditunda selama audio
masih diputar sehingga audio tidak terpotong. Mematikan manual pada sesi yang sama tidak memicu
auto-on ulang sampai sesi shalat berikutnya.

## 2. Arsitektur

```text
HP/laptop ──HTTP──► Android TV SMMS :8080 ──HTTP LAN──► ESP32 :80 ──► relay ──► kontaktor ──► stopkontak sound system
                        │  Ktor server + dashboard        │  /status /on /off
                        │  Room app_settings              │  LCD + sakelar fisik
                        └─ audit log                     └─ boot selalu OFF
```

- Browser hanya berkomunikasi dengan SMMS. SMMS yang memanggil ESP32, sehingga URL perangkat
  tidak perlu diekspos ke browser dan tetap terlindungi sesi/CSRF.
- Alamat ESP32 dibatasi ke IPv4 privat / hostname `.local` supaya dashboard tidak bisa dipakai
  sebagai proxy SSRF ke internet.
- Pengaturan disimpan di tabel `app_settings` (tanpa migrasi Room): `power.enabled`,
  `power.device_url`, `power.device_token`.
- Status terakhir di-cache 2 detik di memori; error jaringan tidak melempar exception ke UI.

## 3. Daftar komponen dan keselamatan

| Komponen | Fungsi |
|---|---|
| ESP32 DevKitC / ESP32-WROOM-32 | Web server + kontrol relay |
| Modul relay 1 kanal 5 V (optocoupler, aktif LOW) | Menggerakkan koil kontaktor |
| Kontaktor 2 kutub 25 A | Memutus L+N ke stopkontak sound system |
| MCB + RCD 30 mA | Proteksi arus lebih dan arus sisa |
| PSU 5 V/1 A (HLK-5M05 atau adaptor) | Catu ESP32 dan koil relay, diambil **sebelum** kontaktor |
| LCD I2C 16×2 (opsional) | Menampilkan jam/tanggal RTC, status relay, dan IP bergantian |
| RTC I2C + baterai CR2032 | DS3231/DS1307/PCF8523/PCF8563; berbagi SDA/SCL dengan LCD |
| DS18B20 + pull-up 4,7 kΩ | Sensor suhu box; DQ ke GPIO4, VDD 3,3 V, GND |
| Selector 3 posisi | AUTO/OFF/MANUAL di rangkaian koil kontaktor |
| Sakelar toggle + enclosure | Kontrol lokal dan proteksi mekanis |

Gambar wiring lengkap relay → kontaktor S-N18 (selector manual, PSU terpisah, RC/MOV, PE;
aux 13–14 opsional dan perlu dukungan firmware): [power-relay-s-n18-wiring-corrected.svg](assets/power-relay-s-n18-wiring-corrected.svg)
· [PNG](assets/power-relay-s-n18-wiring-corrected.png).

Versi bersih untuk komponen pada skema relay SRD-05VDC-SL-C + kontaktor (MCB di jalur utama,
relay hanya menggerakkan koil, PSU 5V terpisah, tanpa selector/RCD di gambar):
[power-relay-srd05-contactor-corrected.svg](assets/power-relay-srd05-contactor-corrected.svg)
· [PNG](assets/power-relay-srd05-contactor-corrected.png).

Versi dengan foto asli relay 1 kanal 5V dan kontaktor CNE S-N18, kabel berwarna sampai ke terminal:
[power-relay-s-n18-real-wiring.svg](assets/power-relay-s-n18-real-wiring.svg)
· [PNG](assets/power-relay-s-n18-real-wiring.png). Sumber foto: SunFounder Vincent Kit (relay),
CNE Electric SN-18 25A via ELECTRICAL HOME (Tokopedia).

Aturan keselamatan:

1. Jangan memutus daya amplifier langsung dengan modul relay murah. Relay hanya menggerakkan koil
   kontaktor; arus besar lewat kontaktor.
2. Catu 5 V ESP32 diambil sebelum kontaktor agar perangkat tetap hidup saat beban dimatikan.
3. Uji dengan lampu 40 W sebelum menghubungkan mixer/amplifier.
4. Instalasi 220 V wajib oleh teknisi berkompeten sesuai PUIL/SNI.
5. Jangan membuka panel saat bertegangan. Matikan MCB dan kunci.
6. Perhatikan arus inrush amplifier; gunakan kontaktor dengan rating yang memadai dan snubber.

### 3.1 Sensor suhu DS18B20

- VDD ke **3,3 V** (jangan 5 V), GND ke GND, DQ ke **GPIO4**.
- Pasang **pull-up 4,7 kΩ** antara DQ dan 3,3 V; tanpa pull-up sensor tidak terbaca.
- Probe waterproof umumnya: merah = VDD, hitam = GND, kuning/putih = DQ.
- Untuk kabel panjang, gunakan pasangan twisted/shielded dan jauhkan dari kabel 220 V/kontaktor.
- Letakkan probe di titik yang ingin dipantau (mis. dekat PSU/relay di dalam box), jangan
  menempel pada jalur bertegangan.
- Suhu ditampilkan di dashboard **Daya & Sound System**, kartu **Suhu & sensor DS18B20**.

## 4. Firmware

### 4.1 Konfigurasi

```bash
cd firmware/esp32-sound-switch
cp include/config.example.h include/config.h
$EDITOR include/config.h
```

Isi minimal:

```cpp
#define WIFI_SSID "MasjidNet"
#define WIFI_PASS "..."
#define DEVICE_NAME "Sound System Masjid"
#define API_TOKEN ""            // kosong = tanpa autentikasi

#define ENABLE_RTC 1
#define RTC_TYPE 0              // 0=DS3231, 1=DS1307, 2=PCF8523, 3=PCF8563
#define RTC_SYNC_NTP 1
#define NTP_SERVER "id.pool.ntp.org"
#define RTC_UTC_OFFSET_SECONDS (8 * 3600)  // WITA
#define LCD_PAGE_ROTATE_MS 4000

#define ENABLE_TEMP_SENSOR 1
#define TEMP_SENSOR_PIN 4
#define TEMP_SENSOR_RESOLUTION 12
#define TEMP_SENSOR_INTERVAL_MS 5000
#define TEMP_WARN_C 45.0
#define TEMP_CRITICAL_C 60.0
```

- Gunakan DHCP reservation atau IP statis agar alamat tidak berubah.
- ESP32 hanya mendukung Wi-Fi 2,4 GHz.
- `config.h` tidak di-commit.
- Bila `API_TOKEN` diisi, halaman web perangkat menjadi read-only; kontrol lewat SMMS.

### 4.2 Build dan flash

PlatformIO:

```bash
pio run
pio run -t upload
pio device monitor -b 115200
```

Arduino IDE: board **ESP32 Dev Module**, library **LiquidCrystal I2C**, **RTClib**,
**Adafruit BusIO**, **OneWire**, dan **DallasTemperature**, upload 921600. Detail ada di
[firmware README](../firmware/esp32-sound-switch/README.md).

Build diverifikasi 2026-12-23 dengan PlatformIO Core 6.2.0, `espressif32` 6.13.0 (Arduino core
2.0.17), LiquidCrystal_I2C 1.1.4, RTClib 2.1.4, Preferences 2.0.0, OneWire 2.3.8, dan
DallasTemperature 3.11.0: RAM 14,0%, Flash 64,1%, status `SUCCESS`. Pengujian RTC/LCD/telemetri
dan DS18B20 pada perangkat fisik tetap wajib.

### 4.3 Endpoint perangkat

| Method | Path | Auth | Respons |
|---|---|---|---|
| GET | `/` | tidak | Halaman HTML status |
| GET | `/status` | token* | JSON kanonik |
| GET | `/health` | tidak | JSON legacy |
| GET/POST | `/on` | token* | `{"ok":true,"relayOn":true}` |
| GET/POST | `/off` | token* | `{"ok":true,"relayOn":false}` |
| GET | `/toggle` | token* | 303 ke `/` |
| GET | `/time` | token* | JSON waktu RTC |
| GET/POST | `/time/set?epoch=<detik>` | token* | Set RTC dari epoch UTC |

\* Wajib bila `API_TOKEN` diisi; header `X-Auth-Token` atau query `?token=`.

```bash
curl -s http://192.168.1.50/status
curl -s -X POST http://192.168.1.50/on
curl -s -X POST http://192.168.1.50/off
curl -s http://192.168.1.50/time
curl -s "http://192.168.1.50/time/set?epoch=$(date +%s)"
```

`epoch` adalah detik UTC; firmware menambahkan `RTC_UTC_OFFSET_SECONDS` (default +8 jam WITA)
sebelum menyimpan ke RTC.

### 4.4 RTC dan LCD

- RTC terhubung paralel dengan LCD: SDA GPIO21, SCL GPIO22, VCC 3V3, GND. Alamat RTC 0x68
  (DS3231/DS1307/PCF8523) atau 0x51 (PCF8563); LCD 0x27/0x3F.
- Saat RTC valid, baris 1 LCD menampilkan `HH:MM:SS DD/MM`; baris 2 bergantian status relay dan
  IP/Wi-Fi setiap `LCD_PAGE_ROTATE_MS`. Bila RTC belum diset/tidak terdeteksi, baris 1
  bergantian IP dan pesan diagnosa, baris 2 tetap status relay.
- RTC disinkronkan dari NTP satu kali per boot setelah Wi-Fi tersedia. Tanpa internet, RTC
  berjalan dari baterai; waktu dapat diset lewat tombol **SET RTC** di halaman web (bila token
  kosong) atau endpoint `/time/set`.
- `/status` menyertakan `rtcReady`, `rtcValid`, `rtcSource`, `rtcSynced`, dan `rtcTime`.
- SMMS memakai `GET /time` sebagai sumber waktu fallback di LAN setelah NTP; bila SMMS memperoleh
  waktu dari NTP/HTTP/manual, SMMS dapat menulis balik lewat `/time/set?epoch=`. Karena itu token
  perangkat di halaman Daya harus sama dengan `API_TOKEN` firmware.

### 4.5 Telemetri reset dan brownout

- Firmware membaca `esp_reset_reason()` saat boot dan menyimpannya sebagai `resetReason`
  (`POWERON`, `BROWNOUT`, `SW`, `PANIC`, `TASK_WDT`, `INT_WDT`, `WDT`, `EXT`, `DEEPSLEEP`,
  `SDIO`, `UNKNOWN`) beserta `resetReasonCode`.
- `bootCount` dan `brownoutCount` disimpan di NVS namespace `smms-pwr`, sehingga tetap terlihat
  setelah reboot. NVS hanya ditulis sekali per boot.
- Serial Monitor 115200 menampilkan `[boot] reason=... bootCount=... brownoutCount=...`.
- `brownoutCount` bertambah setiap kali reset terakhir adalah `BROWNOUT`. Jika angka ini naik
  tepat saat amplifier dinyalakan, periksa catu 5 V/3,3 V, koil relay, dan jalur kontaktor.
- Halaman **Daya & Sound System** menampilkan reset terakhir, jumlah boot, dan jumlah brownout.
  Firmware lama tanpa field ini tetap kompatibel; dashboard menampilkan keterangan firmware perlu
  diperbarui.

### 4.6 Sensor suhu DS18B20

- Firmware membaca DS18B20 di `TEMP_SENSOR_PIN` (default GPIO4) secara non-blocking: konversi
  12-bit memakan ±750 ms tetapi tidak menahan WebServer/LCD.
- `GET /status` mengirim `tempSensorEnabled`, `tempSensorReady`, `tempSensorCount`,
  `tempSensorAddress`, `tempC`, `tempValid`, `tempUpdatedSec`, `tempStatus`, `tempWarnC`, dan
  `tempCriticalC`.
- `tempStatus`: `OK`, `WARN`, `CRITICAL`, `NO_SENSOR`, `DISABLED`, `STALE`, `UNKNOWN`.
- Nilai valid terakhir tetap dikirim saat pembacaan berikutnya gagal, dengan `tempUpdatedSec`
  yang bertambah. Dashboard menampilkan umur data dan peringatan `STALE`.
- LCD menampilkan halaman suhu (`TEMP: 34.5C`) saat sensor siap, bergantian dengan status relay
  dan IP.
- Serial Monitor menampilkan `[temp] DS18B20 siap (n sensor) addr=...`, `[temp] tidak ada sensor`,
  dan perubahan status suhu.

## 5. API SMMS untuk dashboard

Semua endpoint memerlukan sesi admin dan, untuk method mutasi, token CSRF.

### 5.1 `GET /api/v1/power/config`

```json
{"enabled": true, "deviceUrl": "http://192.168.1.50", "hasToken": false}
```

Token tidak pernah dikembalikan.

### 5.2 `PUT /api/v1/power/config`

```json
{"enabled": true, "deviceUrl": "192.168.1.50", "token": null}
```

- `deviceUrl` menerima `192.168.1.50`, `192.168.1.50:8000`, atau `http://192.168.1.50`.
- `token: null` mempertahankan token yang ada; `""` menghapus token.
- `enabled: true` mewajibkan URL valid.
- Error validasi memakai `fields.deviceUrl` / `fields.token`.

### 5.3 `GET /api/v1/power/status?refresh=1`

```json
{
  "enabled": true,
  "configured": true,
  "online": true,
  "relayOn": false,
  "deviceUrl": "http://192.168.1.50",
  "deviceName": "Sound System Masjid",
  "firmware": "1.3.0",
  "ip": "192.168.1.50",
  "rssiDbm": -58,
  "uptimeSeconds": 8432,
  "resetReason": "POWERON",
  "resetReasonCode": 1,
  "bootCount": 37,
  "brownoutCount": 0,
  "temperatureC": 34.5,
  "temperatureValid": true,
  "temperatureSensorReady": true,
  "temperatureSensorCount": 1,
  "temperatureSensor": "28:FF:00:00:00:00:00:01",
  "temperatureAgeSeconds": 3,
  "temperatureStatus": "OK",
  "temperatureWarnC": 45.0,
  "temperatureCriticalC": 60.0,
  "lastSeenAt": 1765490000000,
  "lastError": null
}
```

- `refresh=1` melewati cache 2 detik.
- Saat perangkat mati: `online=false`, `lastError` berisi pesan, `relayOn` tetap nilai terakhir
  yang diketahui.
- Endpoint tetap `200` walau perangkat offline; ini status, bukan kegagalan permintaan.

### 5.4 `POST /api/v1/power/switch`

```json
{"on": true}
```

Respons sama dengan status di atas. Kode error:

| HTTP | Arti |
|---|---|
| 400 | Body/URL/token tidak valid |
| 409 | Kontrol belum diaktifkan atau perangkat belum dikonfigurasi |
| 502 | Perangkat membalas non-2xx atau JSON tidak valid |
| 503 | Perangkat tidak merespons (timeout/koneksi) |

Audit log mencatat `POWER_CONFIG_UPDATE`, `POWER_AUTOMATION_UPDATE`, dan `POWER_SWITCH`
(tanpa nilai token).

### 5.5 `GET /api/v1/power/automation`

```json
{"autoOnEnabled": true, "autoOnLeadSeconds": 60, "autoOffEnabled": true}
```

`autoOnLeadSeconds` adalah jumlah detik sebelum audio pertama suatu shalat mulai; rentang 0–3600.

### 5.6 `PUT /api/v1/power/automation`

```json
{"autoOnEnabled": true, "autoOnLeadSeconds": 60, "autoOffEnabled": true}
```

- `autoOnLeadSeconds` di luar 0–3600 ditolak dengan `fields.autoOnLeadSeconds`.
- `autoOnEnabled` menyalakan relay sekali per sesi shalat (tanggal + shalat) saat audio pertama
  masuk lead time.
- `autoOffEnabled` mematikan relay setelah akhir jendela shalat/recovery, kecuali masih ada audio
  yang diputar.
- Perintah otomatis dicoba ulang maksimal 5 kali dengan jeda 30 detik.

## 6. Penggunaan dashboard

1. Buka **Daya & Sound System** di grup **Sistem**.
2. Isi **Alamat perangkat** (mis. `192.168.1.50`), centang **Aktifkan kontrol daya dari SMMS**,
   lalu simpan. Jika firmware memakai token, isi token yang sama.
3. Status berubah menjadi **Online** dan tombol Nyalakan/Matikan aktif.
4. Tombol **Segarkan status** memaksa pembacaan baru; halaman juga menyegarkan status otomatis
   setiap 15 detik.
5. Tombol **Matikan Sound System** meminta konfirmasi.
6. Untuk otomatisasi, centang **Nyalakan otomatis sebelum audio**, isi lead time dalam detik, dan
   opsional centang **Matikan otomatis setelah shalat selesai**, lalu simpan. Auto-off tidak
   memotong audio yang sedang diputar.

Jika perangkat offline, tombol dinonaktifkan dan pesan error ditampilkan. Perubahan dari sakelar
fisik terlihat saat status disegarkan.

## 7. Uji bench tanpa hardware

Terminal 1:

```bash
python3 firmware/esp32-sound-switch/tools/mock_device.py --port 8000
# dengan token:
python3 firmware/esp32-sound-switch/tools/mock_device.py --port 8000 --token rahasia
```

Di dashboard, isi alamat dengan `IP-laptop:8000` (bukan `127.0.0.1`, karena permintaan berasal dari
TV). Uji:

1. Status online dan relay MATI.
2. Nyalakan → mock mencatat `/on`, status NYALA.
3. Matikan → mock mencatat `/off`, status MATI.
4. Hentikan mock → status offline dengan pesan yang jelas.
5. Isi token di mock tetapi kosongkan di dashboard → pesan menyarankan periksa token; sesi
   dashboard tidak logout.
6. Ubah URL ke alamat publik (mis. `8.8.8.8`) → validasi menolak.

## 8. Uji dengan perangkat nyata

1. Flash firmware, buka Serial Monitor, catat IP.
2. Buka halaman web perangkat; uji tombol dan sakelar fisik.
3. Hubungkan beban uji (lampu 40 W) ke stopkontak yang dikendalikan kontaktor.
4. Daftarkan perangkat di dashboard SMMS, uji ON/OFF dan refresh.
5. Uji skenario: ESP32 reboot (relay OFF), Wi-Fi putus, kabel LAN/router mati, token salah.
6. Setelah semua lulus, hubungkan mixer/amplifier dan lakukan uji audisi singkat.

## 9. Troubleshooting

| Gejala | Periksa |
|---|---|
| Dashboard menolak URL | Harus IPv4 privat atau nama `.local`; bukan `https`, bukan domain publik |
| Status offline | IP perangkat, satu LAN dengan TV, ESP32 menyala, port 80 |
| Serial Monitor berisi karakter acak | Set baud **115200** (8N1), port CP2102, tutup monitor lain; karakter acak singkat saat boot (74880) normal |
| 502 | Firmware lama tanpa `/status`/`/on`/`/off`, atau token tidak cocok |
| 503 | Timeout 5 detik; cek kualitas Wi-Fi dan alamat |
| Relay tidak berbunyi | Catu 5 V, kabel IN, level aktif, jumper JD-VCC |
| Beban tetap mati | Sakelar amplifier, kontaktor, MCB |
| LCD kosong | Alamat I2C `0x27`/`0x3F`, kontras, kabel SDA/SCL |
| LCD menampilkan `RTC tidak ada` | Wiring RTC, `RTC_TYPE`, alamat 0x68/0x51; lihat log `[i2c]` di Serial |
| LCD menampilkan `RTC belum diset` | NTP belum terjangkau; tekan **SET RTC** atau `/time/set`; cek baterai |
| Jam RTC salah | `RTC_UTC_OFFSET_SECONDS`, `RTC_TYPE`, baterai, atau NTP |
| Reset terakhir `BROWNOUT` | Catu 5 V/3,3 V drop; pisahkan catu koil relay, tambah snubber/flyback, atau periksa jalur kontaktor |
| `bootCount` terus naik | ESP32 reboot berulang; lihat Serial `[boot]`, cek brownout/watchdog, dan kualitas PSU |
| Firmware lama tidak menampilkan diagnostik | Update firmware ke v1.2.0+ agar `/status` mengirim `resetReason`/`bootCount`/`brownoutCount` |
| Perubahan sakelar fisik tidak terlihat | Tekan Segarkan status; auto-refresh 15 detik |

## 10. Batasan dan keamanan

- **LAN only.** API SMMS tetap dibatasi `IpAllowlist`; ESP32 hanya menerima koneksi dari LAN.
- **HTTP tanpa TLS.** Token dan perintah dapat disadap di LAN yang tidak tepercaya. Gunakan
  SSID/VLAN terpisah dan token bila jaringan dipakai bersama.
- **Token di `app_settings`.** Backup menyertakan tabel `app_settings`; enkripsikan backup bila
  token diisi. Rotasi token dilakukan dengan mengubah `API_TOKEN` di firmware lalu memperbarui
  dashboard.
- **Tanpa fail-safe server.** Jika TV mati saat relay ON, relay tetap ON sampai sakelar fisik
  dimatikan atau perangkat reboot. Otomatisasi juga berhenti jika aplikasi SMMS tidak berjalan.
  Ini batasan v1; fase berikutnya dapat menambahkan *lease* dan batas waktu ON.
- **Tanpa sensor beban.** Status relay hanya perintah. Untuk verifikasi beban, tambahkan kontak
  bantu kontaktor pada fase berikutnya.
- **Satu perangkat.** Belum ada dukungan multi-relay/multi-masjid.

## 11. Rencana lanjutan

1. Override manual berdurasi dan mode AUTO/OFF/MANUAL.
2. *Lease* fail-safe dan batas waktu ON.
3. Umpan balik beban (kontak bantu) dan pengukuran energi opsional.
4. Dukungan beberapa perangkat dan rotasi token dari dashboard.
5. Jadwal daya khusus di luar audio/shalat (mis. acara pengajian).
