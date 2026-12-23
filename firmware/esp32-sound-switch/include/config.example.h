#pragma once

// ============================================================================
// Salin file ini menjadi include/config.h lalu sesuaikan.
// config.h berisi kredensial dan TIDAK boleh di-commit (sudah masuk .gitignore).
// ============================================================================

// --- Wi-Fi LAN masjid -------------------------------------------------------
#define WIFI_SSID "MasjidNet"
#define WIFI_PASS "ganti-password-wifi"
#define WIFI_HOSTNAME "smms-sound-switch"

// --- Alamat IP (opsional) ---------------------------------------------------
// 0 = DHCP (disarankan: pasang DHCP reservation di router)
// 1 = statis; isi STATIC_IP/GATEWAY/SUBNET/DNS1
#define USE_STATIC_IP 0
#define STATIC_IP "192.168.1.50"
#define GATEWAY "192.168.1.1"
#define SUBNET "255.255.255.0"
#define DNS1 "192.168.1.1"

// --- Identitas perangkat ----------------------------------------------------
#define DEVICE_NAME "Sound System Masjid"
#define FIRMWARE_VERSION "1.3.0"

// Token API untuk dashboard SMMS. Kosong = tanpa autentikasi (LAN tepercaya).
// Bila diisi, halaman web perangkat menjadi read-only; kontrol lewat dashboard.
#define API_TOKEN ""

// --- Perangkat keras --------------------------------------------------------
#define RELAY_PIN 27
#define SWITCH_PIN 26

// 1 = modul relay aktif LOW (HIGH = OFF). Umumnya modul relay 5 V aktif LOW.
#define RELAY_ACTIVE_LOW 1

// 0 = sakelar toggle/maintained (default), 1 = tombol tekan/momentary.
#define SWITCH_MOMENTARY 0

// --- Sensor suhu DS18B20 (1-Wire) -------------------------------------------
// DQ ke GPIO4, pull-up 4,7 kΩ antara DQ dan 3,3 V; VDD 3,3 V (bukan 5 V).
#define ENABLE_TEMP_SENSOR 1
#define TEMP_SENSOR_PIN 4
#define TEMP_SENSOR_RESOLUTION 12          // 9–12 bit
#define TEMP_SENSOR_INTERVAL_MS 5000       // jeda antar pembacaan
#define TEMP_WARN_C 45.0                   // ambang peringatan
#define TEMP_CRITICAL_C 60.0               // ambang kritis

// --- LCD I2C ----------------------------------------------------------------
#define ENABLE_LCD 1
#define LCD_ADDRESS 0x27
#define LCD_COLUMNS 16
#define LCD_ROWS 2
#define I2C_SDA 21
#define I2C_SCL 22
// 0 = tanpa putaran; baris kedua selalu status relay. >0 = putar status relay/IP.
#define LCD_PAGE_ROTATE_MS 4000

// --- RTC I2C (berbagi bus SDA/SCL dengan LCD) --------------------------------
// Modul RTC paling umum: DS3231 (0x68), DS1307 (0x68), PCF8523 (0x68),
// PCF8563 (0x51). Semua butuh baterai CR2032 agar waktu bertahan saat mati.
#define ENABLE_RTC 1
// 0 = DS3231, 1 = DS1307, 2 = PCF8523, 3 = PCF8563.
#define RTC_TYPE 0
// Sinkronkan RTC dari NTP saat Wi-Fi tersedia. 0 = nonaktif (set manual via /time/set).
#define RTC_SYNC_NTP 1
#define NTP_SERVER "id.pool.ntp.org"
// Offset zona waktu lokal terhadap UTC. WITA = 8*3600, WIB = 7*3600, WIT = 9*3600.
#define RTC_UTC_OFFSET_SECONDS (8 * 3600)
#define RTC_MIN_VALID_YEAR 2024
#define RTC_READ_INTERVAL_MS 250

// --- Waktu ------------------------------------------------------------------
#define HTTP_PORT 80
#define SWITCH_DEBOUNCE_MS 50
#define WIFI_RETRY_MS 10000
#define LCD_REFRESH_MS 1000
#define STATUS_AUTOREFRESH_SEC 5
