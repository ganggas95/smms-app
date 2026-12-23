// ============================================================================
// SMMS Sound Switch — firmware ESP32
// ----------------------------------------------------------------------------
// Tugas:
//   1. Menyalakan/mematikan daya amplifier/sound system lewat modul relay.
//   2. Menyediakan API JSON idempoten untuk dashboard SMMS: /status, /on, /off.
//   3. Menyediakan halaman web lokal untuk kontrol manual di LAN.
//   4. Menjaga sakelar fisik dan LCD I2C tetap bekerja tanpa jaringan.
//
// Prinsip penting:
//   - Boot selalu OFF (fail-safe). Tidak ada jadwal di firmware.
//   - Status relay adalah status perintah, bukan sensor beban.
//   - Kredensial Wi-Fi dan token ada di include/config.h (tidak di-commit).
//
// Salin include/config.example.h menjadi include/config.h sebelum build.
// ============================================================================

#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include <Wire.h>
#include <Preferences.h>
#include <esp_system.h>
#include <time.h>
#include <stdlib.h>

#include "config.h"

// Default aman bila config.h lama belum memuat pengaturan RTC/LCD baru.
#ifndef ENABLE_RTC
#define ENABLE_RTC 0
#endif
#ifndef LCD_PAGE_ROTATE_MS
#define LCD_PAGE_ROTATE_MS 4000
#endif
#ifndef RTC_SYNC_NTP
#define RTC_SYNC_NTP 0
#endif
#ifndef RTC_TYPE
#define RTC_TYPE 0
#endif
#ifndef NTP_SERVER
#define NTP_SERVER "pool.ntp.org"
#endif
#ifndef RTC_UTC_OFFSET_SECONDS
#define RTC_UTC_OFFSET_SECONDS 0
#endif
#ifndef RTC_MIN_VALID_YEAR
#define RTC_MIN_VALID_YEAR 2024
#endif
#ifndef RTC_READ_INTERVAL_MS
#define RTC_READ_INTERVAL_MS 250
#endif
#ifndef ENABLE_TEMP_SENSOR
#define ENABLE_TEMP_SENSOR 0
#endif
#ifndef TEMP_SENSOR_PIN
#define TEMP_SENSOR_PIN 4
#endif
#ifndef TEMP_SENSOR_RESOLUTION
#define TEMP_SENSOR_RESOLUTION 12
#endif
#ifndef TEMP_SENSOR_INTERVAL_MS
#define TEMP_SENSOR_INTERVAL_MS 5000
#endif
#ifndef TEMP_WARN_C
#define TEMP_WARN_C 45.0
#endif
#ifndef TEMP_CRITICAL_C
#define TEMP_CRITICAL_C 60.0
#endif

#if ENABLE_TEMP_SENSOR
#include <OneWire.h>
#include <DallasTemperature.h>
OneWire oneWire(TEMP_SENSOR_PIN);
DallasTemperature tempSensors(&oneWire);
#endif

#if ENABLE_LCD
#include <LiquidCrystal_I2C.h>
LiquidCrystal_I2C lcd(LCD_ADDRESS, LCD_COLUMNS, LCD_ROWS);
#endif

#if ENABLE_RTC
#include <RTClib.h>
#if RTC_TYPE == 0
RTC_DS3231 rtc;
#define RTC_SOURCE_NAME "DS3231"
#define RTC_I2C_ADDRESS 0x68
#elif RTC_TYPE == 1
RTC_DS1307 rtc;
#define RTC_SOURCE_NAME "DS1307"
#define RTC_I2C_ADDRESS 0x68
#elif RTC_TYPE == 2
RTC_PCF8523 rtc;
#define RTC_SOURCE_NAME "PCF8523"
#define RTC_I2C_ADDRESS 0x68
#elif RTC_TYPE == 3
RTC_PCF8563 rtc;
#define RTC_SOURCE_NAME "PCF8563"
#define RTC_I2C_ADDRESS 0x51
#else
#error "RTC_TYPE tidak valid (0=DS3231, 1=DS1307, 2=PCF8523, 3=PCF8563)"
#endif
#else
#define RTC_SOURCE_NAME "NONE"
#define RTC_I2C_ADDRESS 0
#endif

WebServer server(HTTP_PORT);

// ---------------------------------------------------------------------------
// Status global
// ---------------------------------------------------------------------------
static bool relayOn = false;

// Telemetri reset daya: disimpan di NVS agar jumlah boot/brownout tetap terlihat.
static esp_reset_reason_t bootResetReason = ESP_RST_UNKNOWN;
static const char *bootResetReasonName = "UNKNOWN";
static uint32_t bootCount = 0;
static uint32_t brownoutCount = 0;

// Sakelar fisik
static int lastSwitchLevel = HIGH;
static int stableSwitchLevel = HIGH;
static uint32_t lastSwitchChangeMs = 0;

// Wi-Fi
static uint32_t lastWifiAttemptMs = 0;
static bool wifiWasConnected = false;

// LCD
static bool lcdReady = false;
static String lcdCacheLine1;
static String lcdCacheLine2;
static uint32_t lastLcdRefreshMs = 0;

// RTC
struct RtcState {
  bool ready = false;
  bool valid = false;
  bool synced = false;
  uint16_t year = 0;
  uint8_t month = 0;
  uint8_t day = 0;
  uint8_t hour = 0;
  uint8_t minute = 0;
  uint8_t second = 0;
  uint32_t localEpoch = 0;
};
static RtcState rtcState;
#if ENABLE_RTC
static bool rtcNeedsSet = false;
static uint32_t lastRtcReadMs = 0;
static bool ntpStarted = false;
#endif

// Sensor suhu DS18B20
struct TempState {
  bool enabled = (ENABLE_TEMP_SENSOR == 1);
  bool ready = false;
  bool valid = false;
  bool converting = false;
  uint8_t sensorCount = 0;
  String address;
  float lastValidC = 0.0f;
  uint32_t lastValidMs = 0;
  uint32_t conversionStartedMs = 0;
  uint32_t lastRequestMs = 0;
  bool hasLastValid = false;
};
static TempState tempState;

static const char *temperatureStatusText();
static long temperatureUpdatedSec();

// ---------------------------------------------------------------------------
// Util
// ---------------------------------------------------------------------------
static const char *resetReasonName(esp_reset_reason_t reason) {
  switch (reason) {
    case ESP_RST_POWERON: return "POWERON";
    case ESP_RST_EXT: return "EXT";
    case ESP_RST_SW: return "SW";
    case ESP_RST_PANIC: return "PANIC";
    case ESP_RST_INT_WDT: return "INT_WDT";
    case ESP_RST_TASK_WDT: return "TASK_WDT";
    case ESP_RST_WDT: return "WDT";
    case ESP_RST_DEEPSLEEP: return "DEEPSLEEP";
    case ESP_RST_BROWNOUT: return "BROWNOUT";
    case ESP_RST_SDIO: return "SDIO";
    default: return "UNKNOWN";
  }
}

// NVS hanya ditulis sekali per boot. Reset jarang, jadi keausan flash tidak signifikan.
static void initResetTelemetry() {
  bootResetReason = esp_reset_reason();
  bootResetReasonName = resetReasonName(bootResetReason);
  Preferences prefs;
  if (!prefs.begin("smms-pwr", false)) {
    bootCount = 1;
    brownoutCount = (bootResetReason == ESP_RST_BROWNOUT) ? 1 : 0;
    return;
  }
  bootCount = prefs.getUInt("bootCount", 0) + 1;
  brownoutCount = prefs.getUInt("brownoutCount", 0);
  if (bootResetReason == ESP_RST_BROWNOUT) {
    brownoutCount += 1;
  }
  prefs.putUInt("bootCount", bootCount);
  prefs.putUInt("brownoutCount", brownoutCount);
  prefs.end();
}

static int relayLevel(bool on) {
#if RELAY_ACTIVE_LOW
  return on ? LOW : HIGH;
#else
  return on ? HIGH : LOW;
#endif
}

static String jsonEscape(const String &value) {
  String out;
  out.reserve(value.length() + 8);
  for (size_t i = 0; i < value.length(); i++) {
    char c = value[i];
    switch (c) {
      case '"':
        out += "\\\"";
        break;
      case '\\':
        out += "\\\\";
        break;
      case '\n':
        out += "\\n";
        break;
      case '\r':
        out += "\\r";
        break;
      case '\t':
        out += "\\t";
        break;
      default:
        if ((uint8_t)c < 0x20) {
          char buffer[7];
          snprintf(buffer, sizeof(buffer), "\\u%04x", (unsigned int)(uint8_t)c);
          out += buffer;
        } else {
          out += c;
        }
        break;
    }
  }
  return out;
}

static String htmlEscape(const String &value) {
  String out;
  out.reserve(value.length() + 8);
  for (size_t i = 0; i < value.length(); i++) {
    char c = value[i];
    switch (c) {
      case '&':
        out += "&amp;";
        break;
      case '<':
        out += "&lt;";
        break;
      case '>':
        out += "&gt;";
        break;
      case '"':
        out += "&quot;";
        break;
      case '\'':
        out += "&#39;";
        break;
      default:
        out += c;
        break;
    }
  }
  return out;
}

static bool tokenRequired() {
  return strlen(API_TOKEN) > 0;
}

static bool authorized() {
  if (!tokenRequired()) return true;
  if (server.header("X-Auth-Token") == API_TOKEN) return true;
  if (server.hasArg("token") && server.arg("token") == API_TOKEN) return true;
  return false;
}

static void sendUnauthorized() {
  server.send(401, "application/json", "{\"ok\":false,\"error\":\"UNAUTHORIZED\"}");
}

// ---------------------------------------------------------------------------
// LCD
// ---------------------------------------------------------------------------
static void lcdWriteLine(uint8_t row, const String &text) {
#if ENABLE_LCD
  if (!lcdReady) return;
  String padded = text;
  while (padded.length() < LCD_COLUMNS) padded += ' ';
  if (padded.length() > LCD_COLUMNS) padded = padded.substring(0, LCD_COLUMNS);
  lcd.setCursor(0, row);
  lcd.print(padded);
#else
  (void)row;
  (void)text;
#endif
}

static String currentAmpLine() {
  return String("AMP: ") + (relayOn ? "NYALA" : "MATI");
}

static String rtcTimeLine() {
  char buffer[17];
  snprintf(buffer, sizeof(buffer), "%02u:%02u:%02u %02u/%02u",
           (unsigned)rtcState.hour, (unsigned)rtcState.minute,
           (unsigned)rtcState.second, (unsigned)rtcState.day,
           (unsigned)rtcState.month);
  return String(buffer);
}

static String rtcIsoLocal() {
  if (!rtcState.valid) return String();
  char buffer[20];
  snprintf(buffer, sizeof(buffer), "%04u-%02u-%02uT%02u:%02u:%02u",
           (unsigned)rtcState.year, (unsigned)rtcState.month,
           (unsigned)rtcState.day, (unsigned)rtcState.hour,
           (unsigned)rtcState.minute, (unsigned)rtcState.second);
  return String(buffer);
}

static String rtcStatusText() {
#if ENABLE_RTC
  if (!rtcState.ready) return String("tidak terdeteksi");
  if (!rtcState.valid) return String("belum diset");
  return rtcIsoLocal();
#else
  return String("nonaktif");
#endif
}

static void refreshLcd(bool force) {
#if ENABLE_LCD
  if (!lcdReady) return;

  bool connected = WiFi.status() == WL_CONNECTED;
  String ipText = connected ? WiFi.localIP().toString() : String("Wi-Fi terputus");
  String ampText = currentAmpLine();
  String line1;
  String line2;
  bool tempPageAvailable = tempState.enabled && tempState.ready && tempState.hasLastValid;
  uint32_t pageCount = tempPageAvailable ? 3UL : 2UL;
  uint32_t page = 0UL;
  if (LCD_PAGE_ROTATE_MS > 0) {
    page = (millis() / (uint32_t)LCD_PAGE_ROTATE_MS) % pageCount;
  }
  String tempText;
  if (tempPageAvailable) {
    char tempBuffer[17];
    snprintf(tempBuffer, sizeof(tempBuffer), "TEMP: %.1fC", tempState.lastValidC);
    tempText = String(tempBuffer);
  }

#if ENABLE_RTC
  // Baris kedua bergantian relay <-> IP <-> suhu. Waktu selalu tampil di baris 1.
  if (rtcState.ready && rtcState.valid) {
    line1 = rtcTimeLine();
    switch (page) {
      case 1: line2 = ipText; break;
      case 2: line2 = tempPageAvailable ? tempText : ipText; break;
      default: line2 = ampText; break;
    }
  } else {
    // Diagnosa: bergantian IP, pesan RTC, dan suhu; status relay tetap di baris 2.
    line1 = (page == 1)
                ? (rtcState.ready ? String("RTC belum diset") : String("RTC tidak ada"))
                : (page == 2 && tempPageAvailable ? tempText : ipText);
    line2 = ampText;
  }
#else
  line1 = (page == 1 && tempPageAvailable) ? tempText : ipText;
  line2 = ampText;
#endif

  if (!force && line1 == lcdCacheLine1 && line2 == lcdCacheLine2) return;
  if (force || line1 != lcdCacheLine1) {
    lcdWriteLine(0, line1);
    lcdCacheLine1 = line1;
  }
  if (force || line2 != lcdCacheLine2) {
    lcdWriteLine(1, line2);
    lcdCacheLine2 = line2;
  }
#else
  (void)force;
#endif
}

// ---------------------------------------------------------------------------
// Sensor suhu DS18B20
// ---------------------------------------------------------------------------
#if ENABLE_TEMP_SENSOR
static String formatDeviceAddress(const uint8_t *addr) {
  String out;
  for (uint8_t i = 0; i < 8; i++) {
    if (i > 0) out += ":";
    char hex[3];
    snprintf(hex, sizeof(hex), "%02X", addr[i]);
    out += hex;
  }
  return out;
}

static uint32_t tempConversionWaitMs() {
  switch (TEMP_SENSOR_RESOLUTION) {
    case 9: return 94UL;
    case 10: return 188UL;
    case 11: return 375UL;
    default: return 750UL;
  }
}

static void initTempSensor() {
  tempSensors.begin();
  uint8_t resolution = TEMP_SENSOR_RESOLUTION;
  if (resolution < 9) resolution = 9;
  if (resolution > 12) resolution = 12;
  tempSensors.setResolution(resolution);
  tempSensors.setWaitForConversion(false);
  tempState.sensorCount = tempSensors.getDeviceCount();
  tempState.ready = tempState.sensorCount > 0;
  if (tempState.ready) {
    uint8_t addr[8];
    if (tempSensors.getAddress(addr, 0)) {
      tempState.address = formatDeviceAddress(addr);
    } else {
      tempState.address = "";
    }
    Serial.printf("[temp] DS18B20 siap (%u sensor) addr=%s\n",
                  (unsigned)tempState.sensorCount, tempState.address.c_str());
  } else {
    tempState.address = "";
    Serial.printf("[temp] tidak ada sensor DS18B20 di pin %d\n", TEMP_SENSOR_PIN);
  }
}

static void pollTempSensor() {
  if (!tempState.enabled) return;
  uint32_t now = millis();

  if (!tempState.ready) {
    if (now - tempState.lastRequestMs >= 10000UL) {
      tempState.lastRequestMs = now;
      initTempSensor();
    }
    return;
  }

  if (!tempState.converting) {
    if (now - tempState.lastRequestMs >= (uint32_t)TEMP_SENSOR_INTERVAL_MS) {
      tempState.lastRequestMs = now;
      tempSensors.requestTemperatures();
      tempState.converting = true;
      tempState.conversionStartedMs = now;
    }
    return;
  }

  if (now - tempState.conversionStartedMs < tempConversionWaitMs()) return;
  tempState.converting = false;

  String beforeStatus = String(temperatureStatusText());
  float value = tempSensors.getTempCByIndex(0);
  bool valid = value != DEVICE_DISCONNECTED_C && value > -20.0f && value < 100.0f;
  if (valid) {
    tempState.valid = true;
    tempState.lastValidC = value;
    tempState.lastValidMs = now;
    tempState.hasLastValid = true;
  } else {
    tempState.valid = false;
  }
  String afterStatus = String(temperatureStatusText());
  if (beforeStatus != afterStatus) {
    if (valid) {
      Serial.printf("[temp] %.2f C (%s)\n", value, afterStatus.c_str());
    } else {
      Serial.printf("[temp] pembacaan gagal (%s)\n", afterStatus.c_str());
    }
  }
}
#else
static void initTempSensor() {}
static void pollTempSensor() {}
#endif

static const char *temperatureStatusText() {
  if (!tempState.enabled) return "DISABLED";
  if (!tempState.ready) return "NO_SENSOR";
  if (!tempState.valid) return tempState.hasLastValid ? "STALE" : "UNKNOWN";
  if (tempState.lastValidC >= (float)TEMP_CRITICAL_C) return "CRITICAL";
  if (tempState.lastValidC >= (float)TEMP_WARN_C) return "WARN";
  return "OK";
}

static long temperatureUpdatedSec() {
  if (!tempState.hasLastValid) return -1;
  return (long)((millis() - tempState.lastValidMs) / 1000UL);
}

// ---------------------------------------------------------------------------
// RTC
// ---------------------------------------------------------------------------
#if ENABLE_RTC
static void i2cScanLog() {
  Serial.println("[i2c] scan alamat 0x08-0x77...");
  for (uint8_t addr = 0x08; addr <= 0x77; addr++) {
    Wire.beginTransmission(addr);
    if (Wire.endTransmission() == 0) {
      Serial.printf("[i2c] ditemukan 0x%02X\n", addr);
    }
  }
}

static bool rtcLostPowerFlag() {
#if RTC_TYPE == 1
  return !rtc.isrunning();
#else
  return rtc.lostPower();
#endif
}

static void rtcReadNow(bool force = false) {
  if (!rtcState.ready) {
    rtcState.valid = false;
    return;
  }
  uint32_t now = millis();
  if (!force && lastRtcReadMs != 0 &&
      (uint32_t)(now - lastRtcReadMs) < (uint32_t)RTC_READ_INTERVAL_MS) {
    return;
  }
  lastRtcReadMs = now;

  DateTime dt = rtc.now();
  rtcState.year = dt.year();
  rtcState.month = dt.month();
  rtcState.day = dt.day();
  rtcState.hour = dt.hour();
  rtcState.minute = dt.minute();
  rtcState.second = dt.second();
  rtcState.localEpoch = dt.unixtime();
  rtcState.valid = !rtcNeedsSet &&
                   rtcState.year >= RTC_MIN_VALID_YEAR &&
                   rtcState.year <= 2099 &&
                   rtcState.month >= 1 && rtcState.month <= 12 &&
                   rtcState.day >= 1 && rtcState.day <= 31 &&
                   rtcState.hour < 24 && rtcState.minute < 60 &&
                   rtcState.second < 60;
}

static void initRtc() {
  Serial.printf("[rtc] init %s di 0x%02X\n", RTC_SOURCE_NAME, RTC_I2C_ADDRESS);
  if (!rtc.begin(&Wire)) {
    rtcState.ready = false;
    rtcState.valid = false;
    Serial.println("[rtc] tidak terdeteksi; periksa wiring, alamat, dan RTC_TYPE");
    i2cScanLog();
    return;
  }

  rtcState.ready = true;
  rtcNeedsSet = rtcLostPowerFlag();
  rtcReadNow(true);
  if (!rtcState.valid) rtcNeedsSet = true;

  if (rtcState.valid) {
    Serial.printf("[rtc] siap: %04u-%02u-%02u %02u:%02u:%02u\n",
                  (unsigned)rtcState.year, (unsigned)rtcState.month,
                  (unsigned)rtcState.day, (unsigned)rtcState.hour,
                  (unsigned)rtcState.minute, (unsigned)rtcState.second);
  } else {
    Serial.println("[rtc] terdeteksi tetapi waktu belum valid; menunggu NTP/set manual");
  }
}

static bool setRtcLocal(const DateTime &dt) {
  if (!rtcState.ready) return false;
  rtc.adjust(dt);
  rtcNeedsSet = false;
  rtcState.synced = true;
  rtcReadNow(true);
  refreshLcd(true);
  return true;
}
#endif

static bool setRtcFromEpoch(uint32_t epochUtc) {
#if ENABLE_RTC
  if (epochUtc < 1577836800UL || epochUtc > 4102444800UL) return false;
  int64_t local = (int64_t)epochUtc + (int64_t)RTC_UTC_OFFSET_SECONDS;
  if (local < 0 || local > 4102444800LL) return false;
  return setRtcLocal(DateTime((uint32_t)local));
#else
  (void)epochUtc;
  return false;
#endif
}

static void pollRtc() {
#if ENABLE_RTC
  rtcReadNow();
#endif
}

static void pollRtcTimeSync() {
#if ENABLE_RTC && RTC_SYNC_NTP
  if (!rtcState.ready || rtcState.synced) return;
  if (WiFi.status() != WL_CONNECTED) return;

  if (!ntpStarted) {
    configTime((long)RTC_UTC_OFFSET_SECONDS, 0, NTP_SERVER);
    ntpStarted = true;
    Serial.println("[rtc] menunggu sinkronisasi NTP...");
    return;
  }

  struct tm timeinfo;
  if (!getLocalTime(&timeinfo, 0)) return;
  int year = timeinfo.tm_year + 1900;
  if (year < RTC_MIN_VALID_YEAR) return;

  DateTime dt(year, timeinfo.tm_mon + 1, timeinfo.tm_mday,
              timeinfo.tm_hour, timeinfo.tm_min, timeinfo.tm_sec);
  setRtcLocal(dt);
  Serial.printf("[rtc] disinkronkan dari NTP: %04d-%02d-%02d %02d:%02d:%02d\n",
                year, timeinfo.tm_mon + 1, timeinfo.tm_mday,
                timeinfo.tm_hour, timeinfo.tm_min, timeinfo.tm_sec);
#endif
}

static String timeJson() {
  String json = "{";
  json += "\"ok\":true,";
  json += "\"enabled\":" + String(ENABLE_RTC ? "true" : "false") + ",";
  json += "\"ready\":" + String(rtcState.ready ? "true" : "false") + ",";
  json += "\"valid\":" + String(rtcState.valid ? "true" : "false") + ",";
  json += "\"source\":\"" + String(RTC_SOURCE_NAME) + "\",";
  json += "\"synced\":" + String(rtcState.synced ? "true" : "false") + ",";
  json += "\"utcOffsetSeconds\":" + String((long)RTC_UTC_OFFSET_SECONDS) + ",";
  if (rtcState.valid) {
    json += "\"time\":\"" + rtcIsoLocal() + "\",";
    int64_t utcEpoch = (int64_t)rtcState.localEpoch - (int64_t)RTC_UTC_OFFSET_SECONDS;
    json += "\"epoch\":" + String((unsigned long)utcEpoch);
  } else {
    json += "\"time\":null,\"epoch\":null";
  }
  json += "}";
  return json;
}

// ---------------------------------------------------------------------------
// Relay
// ---------------------------------------------------------------------------
static void applyRelay(bool on, const char *source) {
  relayOn = on;
  digitalWrite(RELAY_PIN, relayLevel(on));
  refreshLcd(true);
  Serial.printf("[%lus] relay %s (%s)\n", (unsigned long)(millis() / 1000UL), on ? "ON" : "OFF", source);
}

static String relayJson() {
  String json = "{\"ok\":true,\"relayOn\":";
  json += relayOn ? "true" : "false";
  json += "}";
  return json;
}

// ---------------------------------------------------------------------------
// JSON
// ---------------------------------------------------------------------------
static String statusJson() {
  bool connected = WiFi.status() == WL_CONNECTED;
  String json = "{";
  json += "\"ok\":true,";
  json += "\"device\":\"" + jsonEscape(String(DEVICE_NAME)) + "\",";
  json += "\"firmware\":\"" + jsonEscape(String(FIRMWARE_VERSION)) + "\",";
  json += "\"relay\":" + String(relayOn ? 1 : 0) + ",";
  json += "\"relayOn\":" + String(relayOn ? "true" : "false") + ",";
  json += "\"wifiConnected\":" + String(connected ? "true" : "false") + ",";
  json += "\"ip\":\"" + (connected ? WiFi.localIP().toString() : String("")) + "\",";
  json += "\"rssiDbm\":" + String(connected ? WiFi.RSSI() : 0) + ",";
  json += "\"rtcReady\":" + String(rtcState.ready ? "true" : "false") + ",";
  json += "\"rtcValid\":" + String(rtcState.valid ? "true" : "false") + ",";
  json += "\"rtcSource\":\"" + String(RTC_SOURCE_NAME) + "\",";
  json += "\"rtcSynced\":" + String(rtcState.synced ? "true" : "false") + ",";
  json += "\"rtcTime\":";
  if (rtcState.valid) {
    json += "\"" + rtcIsoLocal() + "\",";
  } else {
    json += "null,";
  }
  json += "\"resetReason\":\"" + String(bootResetReasonName) + "\",";
  json += "\"resetReasonCode\":" + String((int)bootResetReason) + ",";
  json += "\"bootCount\":" + String((unsigned long)bootCount) + ",";
  json += "\"brownoutCount\":" + String((unsigned long)brownoutCount) + ",";
  json += "\"tempSensorEnabled\":" + String(tempState.enabled ? "true" : "false") + ",";
  json += "\"tempSensorReady\":" + String(tempState.ready ? "true" : "false") + ",";
  json += "\"tempSensorCount\":" + String((unsigned)tempState.sensorCount) + ",";
  json += "\"tempSensorAddress\":\"" + jsonEscape(tempState.address) + "\",";
  json += "\"tempC\":";
  if (tempState.hasLastValid) {
    json += String(tempState.lastValidC, 2) + ",";
  } else {
    json += "null,";
  }
  json += "\"tempValid\":" + String(tempState.valid ? "true" : "false") + ",";
  json += "\"tempUpdatedSec\":" + String(temperatureUpdatedSec()) + ",";
  json += "\"tempStatus\":\"" + String(temperatureStatusText()) + "\",";
  json += "\"tempWarnC\":" + String((float)TEMP_WARN_C, 1) + ",";
  json += "\"tempCriticalC\":" + String((float)TEMP_CRITICAL_C, 1) + ",";
  json += "\"uptimeSec\":" + String((unsigned long)(millis() / 1000UL)) + ",";
  json += "\"freeHeapBytes\":" + String((unsigned long)ESP.getFreeHeap());
  json += "}";
  return json;
}

// Bentuk lama /health dipertahankan agar alat monitoring yang sudah ada tidak rusak.
static String legacyHealthJson() {
  bool connected = WiFi.status() == WL_CONNECTED;
  String json = "{";
  json += "\"status\":\"ok\",";
  json += "\"wifi_connected\":" + String(connected ? "true" : "false") + ",";
  json += "\"ip\":\"" + (connected ? WiFi.localIP().toString() : String("")) + "\",";
  json += "\"rssi_dbm\":" + String(connected ? WiFi.RSSI() : 0) + ",";
  json += "\"uptime_sec\":" + String((unsigned long)(millis() / 1000UL)) + ",";
  json += "\"free_heap_bytes\":" + String((unsigned long)ESP.getFreeHeap()) + ",";
  json += "\"reset_reason\":\"" + String(bootResetReasonName) + "\",";
  json += "\"boot_count\":" + String((unsigned long)bootCount) + ",";
  json += "\"brownout_count\":" + String((unsigned long)brownoutCount) + ",";
  json += "\"temp_c\":";
  if (tempState.hasLastValid) {
    json += String(tempState.lastValidC, 2) + ",";
  } else {
    json += "null,";
  }
  json += "\"temp_valid\":" + String(tempState.valid ? "true" : "false") + ",";
  json += "\"temp_status\":\"" + String(temperatureStatusText()) + "\",";
  json += "\"relay_1\":" + String(relayOn ? "true" : "false");
  json += "}";
  return json;
}

// ---------------------------------------------------------------------------
// Halaman web lokal
// ---------------------------------------------------------------------------
static String htmlPage() {
  const bool controlEnabled = !tokenRequired();
  bool connected = WiFi.status() == WL_CONNECTED;

  String html = F(R"rawliteral(
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>SMMS Sound Switch</title>
<style>
  body { font-family: Arial, sans-serif; background:#121212; color:#fff; text-align:center; padding:24px; }
  h1 { font-size:22px; margin:0 0 4px; }
  .muted { color:#9aa4ad; font-size:13px; }
  .card { background:#1e1e1e; padding:20px; border-radius:12px; max-width:420px; margin:20px auto; box-shadow:0 4px 8px rgba(0,0,0,.3); }
  .state { font-size:30px; font-weight:bold; margin:8px 0 16px; }
  .on { color:#28a745; } .off { color:#dc3545; }
  .btn { display:inline-block; min-width:130px; padding:14px 18px; margin:6px; border-radius:8px; color:#fff; text-decoration:none; font-weight:bold; }
  .nyala { background:#28a745; } .mati { background:#dc3545; } .set { background:#0d6efd; }
  .grid { display:grid; grid-template-columns:1fr 1fr; gap:6px 16px; text-align:left; margin-top:12px; font-size:13px; }
  .grid span:nth-child(odd) { color:#9aa4ad; }
</style>
</head>
<body>
)rawliteral");

  html += "<h1>" + htmlEscape(String(DEVICE_NAME)) + "</h1>";
  html += "<p class='muted'>Firmware " + htmlEscape(String(FIRMWARE_VERSION)) + "</p>";
  html += "<div class='card'>";
  html += "<div class='state " + String(relayOn ? "on" : "off") + "'>";
  html += relayOn ? "NYALA" : "MATI";
  html += "</div>";
  if (controlEnabled) {
    html += "<a class='btn nyala' href='/on'>NYALAKAN</a>";
    html += "<a class='btn mati' href='/off'>MATIKAN</a>";
    if (rtcState.ready) {
      html += "<p><a class='btn set' href='#' onclick=\"fetch('/time/set?epoch='+Math.floor(Date.now()/1000)).then(function(){location.href='/';});return false;\">SET RTC</a></p>";
    }
  } else {
    html += "<p class='muted'>Kontrol dari halaman ini dinonaktifkan karena token API aktif. Gunakan dashboard SMMS.</p>";
  }
  html += "<div class='grid'>";
  html += "<span>IP</span><span>" + (connected ? WiFi.localIP().toString() : String("-")) + "</span>";
  html += "<span>RTC</span><span>" + htmlEscape(rtcStatusText()) + "</span>";
  html += "<span>Wi-Fi</span><span>" + String(connected ? "Terhubung" : "Terputus") + "</span>";
  html += "<span>RSSI</span><span>" + String(connected ? WiFi.RSSI() : 0) + " dBm</span>";
  html += "<span>Uptime</span><span>" + String((unsigned long)(millis() / 1000UL)) + " s</span>";
  html += "</div>";
  html += "</div>";
  html += "<p class='muted'>Halaman menyegarkan diri setiap " + String(STATUS_AUTOREFRESH_SEC) + " detik.</p>";
  html += "<script>setTimeout(function(){ location.href='/'; }, " + String(STATUS_AUTOREFRESH_SEC) + "000);</script>";
  html += "</body></html>";
  return html;
}

// ---------------------------------------------------------------------------
// Handler HTTP
// ---------------------------------------------------------------------------
static void handleRoot() {
  server.send(200, "text/html; charset=utf-8", htmlPage());
}

static void handleStatus() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  server.send(200, "application/json", statusJson());
}

static void handleHealth() {
  server.send(200, "application/json", legacyHealthJson());
}

static void handleTime() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  server.send(200, "application/json", timeJson());
}

static void handleSetTime() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  if (!rtcState.ready) {
    server.send(503, "application/json", "{\"ok\":false,\"error\":\"RTC_NOT_READY\"}");
    return;
  }
  if (!server.hasArg("epoch")) {
    server.send(400, "application/json", "{\"ok\":false,\"error\":\"MISSING_EPOCH\"}");
    return;
  }
  unsigned long epoch = strtoul(server.arg("epoch").c_str(), nullptr, 10);
  if (epoch < 1577836800UL || epoch > 4102444800UL) {
    server.send(400, "application/json", "{\"ok\":false,\"error\":\"INVALID_EPOCH\"}");
    return;
  }
  if (!setRtcFromEpoch((uint32_t)epoch)) {
    server.send(500, "application/json", "{\"ok\":false,\"error\":\"RTC_SET_FAILED\"}");
    return;
  }
  server.send(200, "application/json", timeJson());
}

static void handleOn() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  applyRelay(true, "http");
  server.send(200, "application/json", relayJson());
}

static void handleOff() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  applyRelay(false, "http");
  server.send(200, "application/json", relayJson());
}

static void handleToggle() {
  if (!authorized()) {
    sendUnauthorized();
    return;
  }
  applyRelay(!relayOn, "http-toggle");
  server.sendHeader("Location", "/");
  server.send(303);
}

static void handleNotFound() {
  server.send(404, "application/json", "{\"ok\":false,\"error\":\"NOT_FOUND\"}");
}

// ---------------------------------------------------------------------------
// Wi-Fi
// ---------------------------------------------------------------------------
static void pollWifi() {
  bool connected = WiFi.status() == WL_CONNECTED;
  if (connected && !wifiWasConnected) {
    Serial.printf("[wifi] terhubung, IP=%s RSSI=%d\n", WiFi.localIP().toString().c_str(), WiFi.RSSI());
    refreshLcd(true);
  } else if (!connected && wifiWasConnected) {
    Serial.println("[wifi] terputus");
    refreshLcd(true);
  }
  wifiWasConnected = connected;

  if (connected) return;

  uint32_t now = millis();
  if (now - lastWifiAttemptMs < WIFI_RETRY_MS) return;
  lastWifiAttemptMs = now;
  Serial.println("[wifi] menyambung ulang...");
  WiFi.disconnect();
  WiFi.begin(WIFI_SSID, WIFI_PASS);
}

// ---------------------------------------------------------------------------
// Sakelar fisik
// ---------------------------------------------------------------------------
static void pollSwitch() {
  int raw = digitalRead(SWITCH_PIN);
  uint32_t now = millis();

  if (raw != lastSwitchLevel) {
    lastSwitchLevel = raw;
    lastSwitchChangeMs = now;
    return;
  }
  if (now - lastSwitchChangeMs < SWITCH_DEBOUNCE_MS) return;
  if (raw == stableSwitchLevel) return;
  stableSwitchLevel = raw;

#if SWITCH_MOMENTARY
  // Tombol tekan: aksi hanya saat ditekan (LOW), bukan saat dilepas.
  if (raw == LOW) {
    applyRelay(!relayOn, "sakelar");
  }
#else
  // Sakelar toggle: setiap perubahan level membalik relay.
  applyRelay(!relayOn, "sakelar");
#endif
}

// ---------------------------------------------------------------------------
// Setup & loop
// ---------------------------------------------------------------------------
void setup() {
  Serial.begin(115200);
  delay(100);
  initResetTelemetry();
  Serial.printf(
      "[boot] reason=%s bootCount=%lu brownoutCount=%lu\n",
      bootResetReasonName,
      (unsigned long)bootCount,
      (unsigned long)brownoutCount);

  // Latches relay OFF sebelum pin menjadi output agar tidak ada pulsa nyala saat boot.
  digitalWrite(RELAY_PIN, relayLevel(false));
  pinMode(RELAY_PIN, OUTPUT);
  digitalWrite(RELAY_PIN, relayLevel(false));
  pinMode(SWITCH_PIN, INPUT_PULLUP);
  relayOn = false;

#if ENABLE_LCD || ENABLE_RTC
  Wire.begin(I2C_SDA, I2C_SCL);
#endif
#if ENABLE_LCD
  lcd.init();
  // LiquidCrystal_I2C memanggil Wire.begin() tanpa pin; pastikan pin kustom kembali.
  Wire.begin(I2C_SDA, I2C_SCL);
  lcd.backlight();
  lcdReady = true;
  lcdWriteLine(0, "Menghubungkan...");
  lcdWriteLine(1, "AMP: MATI");
  lcdCacheLine1 = "Menghubungkan...";
  lcdCacheLine2 = "AMP: MATI";
#endif
#if ENABLE_RTC
  initRtc();
#endif
  initTempSensor();

  lastSwitchLevel = stableSwitchLevel = digitalRead(SWITCH_PIN);

  WiFi.mode(WIFI_STA);
  WiFi.setHostname(WIFI_HOSTNAME);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
#if USE_STATIC_IP
  IPAddress ip;
  IPAddress gateway;
  IPAddress subnet;
  IPAddress dns;
  if (ip.fromString(STATIC_IP) && gateway.fromString(GATEWAY) &&
      subnet.fromString(SUBNET) && dns.fromString(DNS1)) {
    WiFi.config(ip, gateway, subnet, dns);
  } else {
    Serial.println("[wifi] STATIC_IP tidak valid, memakai DHCP");
  }
#endif
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  lastWifiAttemptMs = millis();

  server.on("/", handleRoot);
  server.on("/status", HTTP_GET, handleStatus);
  server.on("/health", HTTP_GET, handleHealth);
  server.on("/on", HTTP_GET, handleOn);
  server.on("/on", HTTP_POST, handleOn);
  server.on("/off", HTTP_GET, handleOff);
  server.on("/off", HTTP_POST, handleOff);
  server.on("/toggle", HTTP_GET, handleToggle);
  server.on("/time", HTTP_GET, handleTime);
  server.on("/time/set", HTTP_GET, handleSetTime);
  server.on("/time/set", HTTP_POST, handleSetTime);
  server.onNotFound(handleNotFound);
  server.begin();

  Serial.println();
  Serial.printf("SMMS Sound Switch %s\n", FIRMWARE_VERSION);
  Serial.printf("[http] server port %d\n", HTTP_PORT);
  Serial.printf("[relay] pin %d, active %s\n", RELAY_PIN, RELAY_ACTIVE_LOW ? "LOW" : "HIGH");
  Serial.printf("[lcd] %s\n", ENABLE_LCD ? "aktif" : "nonaktif");
  Serial.printf("[temp] %s\n", ENABLE_TEMP_SENSOR ? "aktif" : "nonaktif");
}

void loop() {
  server.handleClient();
  pollWifi();
  pollSwitch();
  pollRtc();
  pollRtcTimeSync();
  pollTempSensor();

  uint32_t now = millis();
  if (now - lastLcdRefreshMs >= LCD_REFRESH_MS) {
    lastLcdRefreshMs = now;
    refreshLcd(false);
  }

  delay(2);
}
