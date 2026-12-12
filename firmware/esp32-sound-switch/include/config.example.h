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
#define FIRMWARE_VERSION "1.0.0"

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

// --- LCD I2C ----------------------------------------------------------------
#define ENABLE_LCD 1
#define LCD_ADDRESS 0x27
#define LCD_COLUMNS 16
#define LCD_ROWS 2
#define I2C_SDA 21
#define I2C_SCL 22

// --- Waktu ------------------------------------------------------------------
#define HTTP_PORT 80
#define SWITCH_DEBOUNCE_MS 50
#define WIFI_RETRY_MS 10000
#define LCD_REFRESH_MS 1000
#define STATUS_AUTOREFRESH_SEC 5
