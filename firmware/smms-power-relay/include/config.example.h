#pragma once

// ============================================================================
// Salin file ini menjadi include/config.h lalu sesuaikan.
// config.h TIDAK boleh di-commit (sudah masuk .gitignore).
// ============================================================================

// --- Wi-Fi LAN masjid -------------------------------------------------------
#define WIFI_SSID "MasjidNet"
#define WIFI_PASS "ganti-password-wifi"

// --- Alamat IP (opsional) ---------------------------------------------------
// 0 = DHCP (disarankan: pasang DHCP reservation di router)
// 1 = statis; isi STATIC_IP/GATEWAY/SUBNET/DNS1
#define USE_STATIC_IP 0
#define STATIC_IP "192.168.1.50"
#define GATEWAY "192.168.1.1"
#define SUBNET "255.255.255.0"
#define DNS1 "192.168.1.1"

// --- Server SMMS (Android TV) ----------------------------------------------
// Kunci port 8080 di SMMS dan pasang DHCP reservation untuk TV.
#define SMMS_HOST "192.168.1.10"
#define SMMS_PORT 8080

// --- Identitas perangkat ----------------------------------------------------
// Harus sama dengan device yang dibuat di dashboard SMMS (Fase 2).
#define DEVICE_ID "mixer-01"
#define DEVICE_TOKEN "GANTI_DENGAN_TOKEN_43_KARAKTER"

// --- Perangkat keras --------------------------------------------------------
#define RELAY_STAGED 1   // 1 = CH1 mixer lalu CH2 amplifier; 0 = satu jalur
#define HAS_LOAD_SENSE 1 // 1 = kontak bantu KM1 13-14 terpasang

#define PIN_RELAY_A 26
#define PIN_RELAY_B 27
#define PIN_LOAD_SENSE 34
#define PIN_LED_GREEN 25
#define PIN_LED_BLUE 32
#define PIN_LED_RED 33
#define PIN_BUTTON 35 // opsional, belum dipakai v1

// --- Waktu ------------------------------------------------------------------
#define ENABLE_BENCH_SERIAL 1
#define LEASE_FALLBACK_SECONDS 600
#define POLL_MIN_SECONDS 5
#define POLL_MAX_SECONDS 120
#define REPORT_INTERVAL_MS 30000L
#define HTTP_TIMEOUT_MS 5000
#define WIFI_RETRY_MS 10000L
#define WDT_SECONDS 30
#define STAGE_ON_DELAY_MS 4000L
#define STAGE_OFF_DELAY_MS 8000L
#define LOAD_FAULT_MS 5000L
#define AUTH_COOLDOWN_MS 60000L
#define BENCH_OVERRIDE_MS 600000L

#define FIRMWARE_VERSION "1.0.0"
