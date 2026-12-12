# Firmware Switch Daya Sound System — ESP32

Firmware untuk menyalakan/mematikan daya amplifier dan sound system masjid lewat modul relay.
Perangkat berjalan sebagai web server kecil di LAN dan menyediakan API JSON idempoten untuk
dashboard SMMS. Sakelar fisik dan LCD I2C tetap bekerja tanpa jaringan.

> **Status:** v1.0.0, kontrol manual. Belum ada jadwal otomatis atau protokol *lease*.
> Status relay adalah status perintah firmware, bukan sensor beban.

## Isi folder

| File | Fungsi |
|---|---|
| `platformio.ini` | Build PlatformIO (ESP32 DevKit, LiquidCrystal_I2C) |
| `include/config.example.h` | Template konfigurasi; salin menjadi `include/config.h` |
| `src/main.cpp` | Firmware lengkap |
| `tools/mock_device.py` | Mock perangkat untuk uji dashboard tanpa hardware |
| `README.md` | Dokumen ini |

## Kebutuhan

- ESP32 DevKitC / ESP32-WROOM-32.
- Modul relay 1 kanal 5 V dengan optocoupler (aktif LOW).
- LCD I2C 16×2 (opsional; bisa dimatikan lewat konfigurasi).
- Catu 5 V/1 A untuk ESP32 yang diambil **sebelum** kontaktor.
- Kontaktor 2 kutub 25 A, MCB, RCD 30 mA, dan kotak panel.
- PlatformIO (VS Code) atau Arduino IDE + board ESP32 + library `LiquidCrystal_I2C`.

## Pin map

| Fungsi | GPIO | Catatan |
|---|---|---|
| Relay | 27 | Aktif LOW (`RELAY_ACTIVE_LOW=1`); HIGH = OFF |
| Sakelar fisik | 26 | `INPUT_PULLUP`; sakelar toggle ke GND |
| LCD SDA | 21 | Default I2C ESP32 |
| LCD SCL | 22 | Default I2C ESP32 |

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
   kompatibel.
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

\* Token wajib bila `API_TOKEN` tidak kosong; header `X-Auth-Token` atau query `?token=`.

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
  "firmware": "1.0.0",
  "relay": 1,
  "relayOn": true,
  "wifiConnected": true,
  "ip": "192.168.1.50",
  "rssiDbm": -58,
  "uptimeSec": 8432,
  "freeHeapBytes": 231544
}
```

## Perilaku

- **Boot selalu OFF.** Relay di-latch OFF sebelum pin menjadi output; tidak ada pulsa nyala.
- **Sakelar fisik** (`SWITCH_MOMENTARY=0`, default) membalik relay pada setiap perubahan level
  yang stabil. Untuk tombol tekan, set `SWITCH_MOMENTARY=1` agar aksi hanya saat ditekan.
- **LCD** menampilkan IP di baris 1 dan `AMP: NYALA/MATI` di baris 2. Bila Wi-Fi terputus,
  baris 1 menampilkan `Wi-Fi terputus`.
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
| Halaman web tidak terbuka | IP perangkat, satu LAN dengan klien, firewall |
| `401 UNAUTHORIZED` | Token di dashboard SMMS berbeda dengan `API_TOKEN` |
| Relay tidak berbunyi | Catu 5 V, kabel IN, VCC 3,3 V, jumper JD-VCC, level aktif relay |
| Beban tetap mati saat relay ON | Sakelar amplifier, kontaktor/koil, MCB |
| LCD kosong | Alamat I2C (`0x27`/`0x3F`), kabel SDA/SCL, kontras |
| ESP32 reset berulang | PSU 1 A, kapasitor 470 µF, kabel 5 V |
| Relay nyala saat boot | Cek `RELAY_ACTIVE_LOW` dan urutan pin |

## Verifikasi

Diverifikasi pada 2026-12-12 dengan PlatformIO Core 6.2.0, platform `espressif32` 6.13.0
(Arduino core 2.0.17), dan LiquidCrystal_I2C 1.1.4:

```text
RAM:   [=         ]  13.9% (used 45504 bytes from 327680 bytes)
Flash: [======    ]  61.2% (used 801741 bytes from 1310720 bytes)
========================= [SUCCESS] Took 2.17 seconds =========================
```

Uji bench dengan lampu 40 W dan `tools/mock_device.py` tetap wajib sebelum menghubungkan sound
system. Kontrak API mengikuti [`docs/ESP32_SOUND_SWITCH.md`](../../docs/ESP32_SOUND_SWITCH.md).
