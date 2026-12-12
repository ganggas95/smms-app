# Switch Daya Sound System via ESP32

**Status:** v1 — kontrol manual dari dashboard SMMS  
**Perangkat:** ESP32 DevKit + modul relay 1 kanal + LCD I2C + sakelar fisik  
**Komunikasi:** HTTP JSON di LAN; SMMS menjadi klien, ESP32 menjadi server  
**Firmware:** [`firmware/esp32-sound-switch`](../firmware/esp32-sound-switch/README.md)

## 1. Ringkasan

Fitur ini menyalakan dan mematikan daya amplifier/sound system dari dashboard SMMS melalui relay
ESP32. Takmir membuka halaman **Daya & Sound System**, menekan **Nyalakan** atau **Matikan**, dan
melihat status perangkat (online, relay, IP, RSSI, uptime, firmware).

Yang **tidak** dilakukan v1:

- Tidak ada jadwal otomatis dari jadwal shalat/audio.
- Tidak ada protokol *lease* atau fail-safe dari sisi server.
- Tidak ada sensor beban; status relay adalah status perintah firmware, bukan bukti amplifier
  menyala.
- Tidak ada kontrol multi-perangkat.

Fitur otomatis berbasis jendela audio direncanakan sebagai fase berikutnya.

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
| LCD I2C 16×2 (opsional) | Menampilkan IP dan status relay |
| Sakelar toggle + enclosure | Kontrol lokal dan proteksi mekanis |

Aturan keselamatan:

1. Jangan memutus daya amplifier langsung dengan modul relay murah. Relay hanya menggerakkan koil
   kontaktor; arus besar lewat kontaktor.
2. Catu 5 V ESP32 diambil sebelum kontaktor agar perangkat tetap hidup saat beban dimatikan.
3. Uji dengan lampu 40 W sebelum menghubungkan mixer/amplifier.
4. Instalasi 220 V wajib oleh teknisi berkompeten sesuai PUIL/SNI.
5. Jangan membuka panel saat bertegangan. Matikan MCB dan kunci.
6. Perhatikan arus inrush amplifier; gunakan kontaktor dengan rating yang memadai dan snubber.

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

Arduino IDE: board **ESP32 Dev Module**, library **LiquidCrystal I2C**, upload 921600. Detail ada di
[firmware README](../firmware/esp32-sound-switch/README.md).

Build diverifikasi dengan PlatformIO Core 6.2.0, `espressif32` 6.13.0 (Arduino core 2.0.17), dan
LiquidCrystal_I2C 1.1.4: RAM 13,9%, Flash 61,2%, status `SUCCESS`.

### 4.3 Endpoint perangkat

| Method | Path | Auth | Respons |
|---|---|---|---|
| GET | `/` | tidak | Halaman HTML status |
| GET | `/status` | token* | JSON kanonik |
| GET | `/health` | tidak | JSON legacy |
| GET/POST | `/on` | token* | `{"ok":true,"relayOn":true}` |
| GET/POST | `/off` | token* | `{"ok":true,"relayOn":false}` |
| GET | `/toggle` | token* | 303 ke `/` |

\* Wajib bila `API_TOKEN` diisi; header `X-Auth-Token` atau query `?token=`.

```bash
curl -s http://192.168.1.50/status
curl -s -X POST http://192.168.1.50/on
curl -s -X POST http://192.168.1.50/off
```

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
  "firmware": "1.0.0",
  "ip": "192.168.1.50",
  "rssiDbm": -58,
  "uptimeSeconds": 8432,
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

Audit log mencatat `POWER_CONFIG_UPDATE` dan `POWER_SWITCH` (tanpa nilai token).

## 6. Penggunaan dashboard

1. Buka **Daya & Sound System** di grup **Sistem**.
2. Isi **Alamat perangkat** (mis. `192.168.1.50`), centang **Aktifkan kontrol daya dari SMMS**,
   lalu simpan. Jika firmware memakai token, isi token yang sama.
3. Status berubah menjadi **Online** dan tombol Nyalakan/Matikan aktif.
4. Tombol **Segarkan status** memaksa pembacaan baru; halaman juga menyegarkan status otomatis
   setiap 15 detik.
5. Tombol **Matikan Sound System** meminta konfirmasi.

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
| 502 | Firmware lama tanpa `/status`/`/on`/`/off`, atau token tidak cocok |
| 503 | Timeout 5 detik; cek kualitas Wi-Fi dan alamat |
| Relay tidak berbunyi | Catu 5 V, kabel IN, level aktif, jumper JD-VCC |
| Beban tetap mati | Sakelar amplifier, kontaktor, MCB |
| LCD kosong | Alamat I2C `0x27`/`0x3F`, kontras, kabel SDA/SCL |
| Perubahan sakelar fisik tidak terlihat | Tekan Segarkan status; auto-refresh 15 detik |

## 10. Batasan dan keamanan

- **LAN only.** API SMMS tetap dibatasi `IpAllowlist`; ESP32 hanya menerima koneksi dari LAN.
- **HTTP tanpa TLS.** Token dan perintah dapat disadap di LAN yang tidak tepercaya. Gunakan
  SSID/VLAN terpisah dan token bila jaringan dipakai bersama.
- **Token di `app_settings`.** Backup menyertakan tabel `app_settings`; enkripsikan backup bila
  token diisi. Rotasi token dilakukan dengan mengubah `API_TOKEN` di firmware lalu memperbarui
  dashboard.
- **Tanpa fail-safe server.** Jika TV mati saat relay ON, relay tetap ON sampai sakelar fisik
  dimatikan atau perangkat reboot. Ini batasan v1; fase berikutnya dapat menambahkan *lease*
  dan batas waktu ON.
- **Tanpa sensor beban.** Status relay hanya perintah. Untuk verifikasi beban, tambahkan kontak
  bantu kontaktor pada fase berikutnya.
- **Satu perangkat.** Belum ada dukungan multi-relay/multi-masjid.

## 11. Rencana lanjutan

1. Jendela daya otomatis dari jadwal audio/prayer (nyala sebelum audio, mati setelah hold).
2. Override manual berdurasi dan mode AUTO/OFF/MANUAL.
3. *Lease* fail-safe dan batas waktu ON.
4. Umpan balik beban (kontak bantu) dan pengukuran energi opsional.
5. Dukungan beberapa perangkat dan rotasi token dari dashboard.
