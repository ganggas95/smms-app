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

#include "config.h"

#if ENABLE_LCD
#include <LiquidCrystal_I2C.h>
LiquidCrystal_I2C lcd(LCD_ADDRESS, LCD_COLUMNS, LCD_ROWS);
#endif

WebServer server(HTTP_PORT);

// ---------------------------------------------------------------------------
// Status global
// ---------------------------------------------------------------------------
static bool relayOn = false;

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

// ---------------------------------------------------------------------------
// Util
// ---------------------------------------------------------------------------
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

static void refreshLcd(bool force) {
  String line1;
  if (WiFi.status() == WL_CONNECTED) {
    line1 = WiFi.localIP().toString();
  } else {
    line1 = "Wi-Fi terputus";
  }
  String line2 = String("AMP: ") + (relayOn ? "NYALA" : "MATI");
  if (!force && line1 == lcdCacheLine1 && line2 == lcdCacheLine2) return;
  lcdCacheLine1 = line1;
  lcdCacheLine2 = line2;
  lcdWriteLine(0, line1);
  lcdWriteLine(1, line2);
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
  .nyala { background:#28a745; } .mati { background:#dc3545; }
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
  } else {
    html += "<p class='muted'>Kontrol dari halaman ini dinonaktifkan karena token API aktif. Gunakan dashboard SMMS.</p>";
  }
  html += "<div class='grid'>";
  html += "<span>IP</span><span>" + (connected ? WiFi.localIP().toString() : String("-")) + "</span>";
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

  // Latches relay OFF sebelum pin menjadi output agar tidak ada pulsa nyala saat boot.
  digitalWrite(RELAY_PIN, relayLevel(false));
  pinMode(RELAY_PIN, OUTPUT);
  digitalWrite(RELAY_PIN, relayLevel(false));
  pinMode(SWITCH_PIN, INPUT_PULLUP);
  relayOn = false;

#if ENABLE_LCD
  Wire.begin(I2C_SDA, I2C_SCL);
  lcd.init();
  lcd.backlight();
  lcdReady = true;
  lcdWriteLine(0, "Menghubungkan...");
  lcdWriteLine(1, "AMP: MATI");
  lcdCacheLine1 = "Menghubungkan...";
  lcdCacheLine2 = "AMP: MATI";
#endif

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
  server.onNotFound(handleNotFound);
  server.begin();

  Serial.println();
  Serial.printf("SMMS Sound Switch %s\n", FIRMWARE_VERSION);
  Serial.printf("[http] server port %d\n", HTTP_PORT);
  Serial.printf("[relay] pin %d, active %s\n", RELAY_PIN, RELAY_ACTIVE_LOW ? "LOW" : "HIGH");
  Serial.printf("[lcd] %s\n", ENABLE_LCD ? "aktif" : "nonaktif");
}

void loop() {
  server.handleClient();
  pollWifi();
  pollSwitch();

  uint32_t now = millis();
  if (now - lastLcdRefreshMs >= LCD_REFRESH_MS) {
    lastLcdRefreshMs = now;
    refreshLcd(false);
  }

  delay(2);
}
