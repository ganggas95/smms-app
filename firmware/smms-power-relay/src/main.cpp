// ============================================================================
// SMMS Power Relay — firmware ESP32
// ----------------------------------------------------------------------------
// Tugas:
//   1. Poll HTTP lease dari server SMMS (LAN) memakai device token.
//   2. Menyalakan/mematikan relay (CH1 mixer, CH2 amplifier) selama lease valid.
//   3. Mematikan relay secara fail-safe jika lease habis / token ditolak.
//   4. Melaporkan status relay, beban, selector, RSSI ke server.
//   5. Menyediakan mode bench serial untuk uji panel tanpa server.
//
// Konfigurasi ada di include/config.h (salin dari config.example.h).
// ============================================================================

#include <Arduino.h>
#include <cstring>
#include <WiFi.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>
#include <esp_task_wdt.h>

#include "config.h"

// ---------------------------------------------------------------------------
// Status global
// ---------------------------------------------------------------------------
static bool desiredOn = false;
static bool outA = false; // CH1 — mixer/DSP
static bool outB = false; // CH2 — amplifier
static uint32_t leaseExpiryMs = 0;
static uint32_t pollIntervalMs = 10000;
static uint32_t lastPollMs = 0;
static uint32_t lastReportMs = 0;
static uint32_t lastWifiAttempt = 0;
static uint32_t bootMs = 0;
static bool firstPoll = true;
static bool authRejected = false;
static bool httpError = false;
static bool reportPending = false;
static bool loadFault = false;
static uint32_t loadFaultSince = 0;
static bool lastLoadPowered = false;
static String lastError;
static long retryAfterSeconds = 0;
static uint32_t backoffMs = 0;

// Bench mode
static bool benchActive = false;
static uint32_t benchUntilMs = 0;

// Staging relay
enum SeqStep : uint8_t { SEQ_IDLE = 0, SEQ_ON_WAIT_B, SEQ_OFF_WAIT_A };
static SeqStep seqStep = SEQ_IDLE;
static uint32_t seqAt = 0;

// Serial
static String serialLine;

// ---------------------------------------------------------------------------
// Util
// ---------------------------------------------------------------------------
static void logLine(const String &message) {
    Serial.print("[");
    Serial.print(millis() / 1000UL);
    Serial.print("s] ");
    Serial.println(message);
}

static bool timeReached(uint32_t now, uint32_t deadline) {
    return (int32_t)(now - deadline) >= 0;
}

// ---------------------------------------------------------------------------
// Relay
// ---------------------------------------------------------------------------
static void relaySetA(bool on) {
    outA = on;
    digitalWrite(PIN_RELAY_A, on ? LOW : HIGH);
}

static void relaySetB(bool on) {
    outB = on;
    digitalWrite(PIN_RELAY_B, on ? LOW : HIGH);
}

static void relayTarget(bool on) {
    seqStep = SEQ_IDLE;
    reportPending = true;

    if (!RELAY_STAGED) {
        relaySetA(on);
        relaySetB(on);
        return;
    }

    if (on) {
        if (!outA) relaySetA(true);
        if (!outB) {
            seqStep = SEQ_ON_WAIT_B;
            seqAt = millis() + (uint32_t)STAGE_ON_DELAY_MS;
        }
    } else {
        if (outB) relaySetB(false);
        if (outA) {
            seqStep = SEQ_OFF_WAIT_A;
            seqAt = millis() + (uint32_t)STAGE_OFF_DELAY_MS;
        }
    }
}

static void relayUpdate() {
    uint32_t now = millis();
    if (seqStep == SEQ_ON_WAIT_B && timeReached(now, seqAt)) {
        relaySetB(true);
        seqStep = SEQ_IDLE;
        reportPending = true;
        logLine("relay: CH2 ON (staging selesai)");
    } else if (seqStep == SEQ_OFF_WAIT_A && timeReached(now, seqAt)) {
        relaySetA(false);
        seqStep = SEQ_IDLE;
        reportPending = true;
        logLine("relay: CH1 OFF (staging selesai)");
    }
}

static bool relayAnyOn() {
    return outA || outB;
}

static bool readLoadPowered() {
#if HAS_LOAD_SENSE
    return digitalRead(PIN_LOAD_SENSE) == LOW;
#else
    return relayAnyOn();
#endif
}

// ---------------------------------------------------------------------------
// Wi-Fi
// ---------------------------------------------------------------------------
static void wifiBegin() {
    WiFi.mode(WIFI_STA);
    WiFi.setSleep(false);
    String hostname = String("smms-relay-") + DEVICE_ID;
    WiFi.setHostname(hostname.c_str());

#if USE_STATIC_IP
    IPAddress ip;
    IPAddress gw;
    IPAddress subnet;
    IPAddress dns;
    if (ip.fromString(STATIC_IP) && gw.fromString(GATEWAY) &&
        subnet.fromString(SUBNET) && dns.fromString(DNS1)) {
        WiFi.config(ip, gw, subnet, dns);
        logLine("Wi-Fi: memakai IP statis " STATIC_IP);
    } else {
        logLine("Wi-Fi: STATIC_IP tidak valid, fallback DHCP");
    }
#endif

    WiFi.begin(WIFI_SSID, WIFI_PASS);
}

static void wifiEnsure(uint32_t now) {
    static bool logged = false;
    if (WiFi.status() == WL_CONNECTED) {
        if (!logged) {
            logLine(String("Wi-Fi terhubung, IP=") + WiFi.localIP().toString() + " RSSI=" + String(WiFi.RSSI()));
            logged = true;
        }
        return;
    }

    logged = false;
    if (lastWifiAttempt == 0 || (uint32_t)(now - lastWifiAttempt) >= (uint32_t)WIFI_RETRY_MS) {
        lastWifiAttempt = now;
        WiFi.disconnect();
        WiFi.begin(WIFI_SSID, WIFI_PASS);
        logLine("Wi-Fi: menyambung ulang...");
    }
}

// ---------------------------------------------------------------------------
// HTTP
// ---------------------------------------------------------------------------
static String leaseUrl() {
    return String("http://") + SMMS_HOST + ":" + String(SMMS_PORT) +
           "/api/v1/device/power/lease";
}

static String reportUrl() {
    return String("http://") + SMMS_HOST + ":" + String(SMMS_PORT) +
           "/api/v1/device/power/report";
}

static int httpGetLease(String &payload) {
    HTTPClient http;
    String url = leaseUrl();
    if (!http.begin(url)) return -1000;
    http.setTimeout(HTTP_TIMEOUT_MS);
    http.setConnectTimeout(HTTP_TIMEOUT_MS);
    http.addHeader("X-Device-Id", DEVICE_ID);
    http.addHeader("X-Device-Token", DEVICE_TOKEN);
    http.addHeader("Accept", "application/json");

    int code = http.GET();
    if (code > 0) {
        retryAfterSeconds = http.header("Retry-After").toInt();
        payload = http.getString();
    }
    http.end();
    return code;
}

static String buildReport() {
    JsonDocument doc;
    bool relay = relayAnyOn();
    bool load = readLoadPowered();

    doc["relay"] = relay ? "ON" : "OFF";
    doc["loadPowered"] = load;

    const char *selector = nullptr;
#if HAS_LOAD_SENSE
    if (load && !relay) {
        selector = "MANUAL";
    } else if (load && relay) {
        selector = "AUTO";
    } else if (!load && !relay) {
        selector = "OFF";
    }
#endif
    if (selector == nullptr) {
        doc["selector"] = nullptr;
    } else {
        doc["selector"] = selector;
    }

    doc["rssi"] = WiFi.RSSI();
    doc["uptimeSeconds"] = (millis() - bootMs) / 1000UL;
    doc["firmware"] = FIRMWARE_VERSION;
    if (lastError.length() == 0) {
        doc["lastError"] = nullptr;
    } else {
        doc["lastError"] = lastError;
    }

    String body;
    serializeJson(doc, body);
    return body;
}

static void sendReport() {
    if (WiFi.status() != WL_CONNECTED) return;

    String body = buildReport();
    HTTPClient http;
    String url = reportUrl();
    if (!http.begin(url)) return;
    http.setTimeout(HTTP_TIMEOUT_MS);
    http.setConnectTimeout(HTTP_TIMEOUT_MS);
    http.addHeader("Content-Type", "application/json");
    http.addHeader("X-Device-Id", DEVICE_ID);
    http.addHeader("X-Device-Token", DEVICE_TOKEN);

    int code = http.POST(body);
    http.end();

    if (code < 200 || code >= 300) {
        // Jangan mengubah lastError di sini; poll lease yang menentukan status.
        logLine(String("report gagal, HTTP ") + String(code));
    }
}

static void maybeReport(uint32_t now) {
    if (WiFi.status() != WL_CONNECTED) return;
    bool intervalElapsed = (lastReportMs == 0) ||
                           ((uint32_t)(now - lastReportMs) >= (uint32_t)REPORT_INTERVAL_MS);
    if (!reportPending && !intervalElapsed) return;

    sendReport();
    lastReportMs = now;
    reportPending = false;
}

// ---------------------------------------------------------------------------
// Lease
// ---------------------------------------------------------------------------
static void pollLease(uint32_t now) {
    lastPollMs = now;
    firstPoll = false;

    String payload;
    int code = httpGetLease(payload);

    if (code == 200) {
        JsonDocument doc;
        DeserializationError error = deserializeJson(doc, payload);
        if (error) {
            httpError = true;
            lastError = "HTTP";
            logLine("lease: JSON tidak valid");
            return;
        }

        const char *desired = doc["desired"].as<const char *>();
        if (desired == nullptr) desired = "OFF";
        long lease = doc["leaseSeconds"].as<long>();
        long poll = doc["pollAfterSeconds"].as<long>();
        if (lease <= 0) lease = LEASE_FALLBACK_SECONDS;
        if (poll <= 0) poll = 10;

        lease = constrain(lease, 60L, 1800L);
        poll = constrain(poll, (long)POLL_MIN_SECONDS, (long)POLL_MAX_SECONDS);

        bool on = strcmp(desired, "ON") == 0;
        bool changed = (on != desiredOn);

        desiredOn = on;
        leaseExpiryMs = now + (uint32_t)lease * 1000UL;
        pollIntervalMs = (uint32_t)poll * 1000UL;
        authRejected = false;
        httpError = false;
        backoffMs = 0;
        if (lastError != "LOAD_FAULT") lastError = "";

        if (changed) {
            relayTarget(on);
            logLine(String("lease: desired=") + (on ? "ON" : "OFF") +
                    " lease=" + String(lease) + "s poll=" + String(poll) + "s");
        }
        return;
    }

    if (code == 401 || code == 403) {
        authRejected = true;
        httpError = false;
        desiredOn = false;
        leaseExpiryMs = 0;
        lastError = "AUTH";
        pollIntervalMs = AUTH_COOLDOWN_MS;
        backoffMs = 0;
        relayTarget(false);
        logLine(String("lease: token/device ditolak (HTTP ") + String(code) + "), relay OFF");
        return;
    }

    if (code == 429) {
        httpError = true;
        lastError = "HTTP";
        long waitMs = (retryAfterSeconds > 0) ? retryAfterSeconds * 1000L : 60000L;
        pollIntervalMs = (uint32_t)constrain(waitMs, 5000L, 300000L);
        logLine(String("lease: rate limited, tunggu ") + String(pollIntervalMs / 1000) + "s");
        return;
    }

    httpError = true;
    lastError = "HTTP";
    backoffMs = (backoffMs == 0) ? 2000UL : backoffMs * 2UL;
    if (backoffMs > 30000UL) backoffMs = 30000UL;
    pollIntervalMs = backoffMs;
    logLine(String("lease gagal, HTTP ") + String(code) + ", retry " + String(pollIntervalMs / 1000) + "s");
}

static void updateLeaseState(uint32_t now) {
    if (benchActive) {
        if (timeReached(now, benchUntilMs)) {
            benchActive = false;
            relayTarget(false);
            lastError = "";
            firstPoll = true;
            logLine("bench selesai, kembali ke mode server");
        }
        return;
    }

    if (desiredOn && timeReached(now, leaseExpiryMs)) {
        desiredOn = false;
        leaseExpiryMs = 0;
        lastError = "LEASE_EXPIRED";
        relayTarget(false);
        logLine("lease habis, relay OFF (fail-safe)");
    }
}

// ---------------------------------------------------------------------------
// Umpan balik beban
// ---------------------------------------------------------------------------
static void updateLoadState(uint32_t now) {
    bool load = readLoadPowered();
    if (load != lastLoadPowered) {
        lastLoadPowered = load;
        reportPending = true;
    }

#if HAS_LOAD_SENSE
    if (desiredOn && relayAnyOn() && !load) {
        if (loadFaultSince == 0) {
            loadFaultSince = now;
        } else if ((uint32_t)(now - loadFaultSince) >= (uint32_t)LOAD_FAULT_MS && !loadFault) {
            loadFault = true;
            lastError = "LOAD_FAULT";
            reportPending = true;
            logLine("LOAD_FAULT: relay ON tetapi kontak bantu KM1 terbuka");
        }
    } else {
        loadFaultSince = 0;
        if (loadFault) {
            loadFault = false;
            if (lastError == "LOAD_FAULT") lastError = "";
            reportPending = true;
        }
    }
#endif
}

// ---------------------------------------------------------------------------
// LED
// ---------------------------------------------------------------------------
static void updateLeds() {
    static bool blink = false;
    static uint32_t lastBlinkMs = 0;

    if ((uint32_t)(millis() - lastBlinkMs) >= 500UL) {
        lastBlinkMs = millis();
        blink = !blink;
    }

    bool load = readLoadPowered();
    bool online = WiFi.status() == WL_CONNECTED;
    bool authError = authRejected;
    bool leaseGone = desiredOn && timeReached(millis(), leaseExpiryMs);
    bool warn = (!online && !benchActive) || leaseGone || (httpError && !desiredOn);

    bool redSolid = authError || loadFault;
    bool redBlink = !redSolid && warn;

    digitalWrite(PIN_LED_GREEN, load ? HIGH : LOW);
    digitalWrite(PIN_LED_RED, (redSolid || (redBlink && blink)) ? HIGH : LOW);
    digitalWrite(PIN_LED_BLUE, (online && !load && !redSolid && !redBlink) ? HIGH : LOW);
}

// ---------------------------------------------------------------------------
// Bench serial
// ---------------------------------------------------------------------------
static void printStatus() {
    long leaseLeft = 0;
    if (desiredOn && !timeReached(millis(), leaseExpiryMs)) {
        leaseLeft = (long)((leaseExpiryMs - millis()) / 1000UL);
    }
    Serial.print("status: desired=");
    Serial.print(desiredOn ? "ON" : "OFF");
    Serial.print(" CH1=");
    Serial.print(outA ? "ON" : "OFF");
    Serial.print(" CH2=");
    Serial.print(outB ? "ON" : "OFF");
    Serial.print(" load=");
    Serial.print(readLoadPowered() ? "ON" : "OFF");
    Serial.print(" leaseLeft=");
    Serial.print(leaseLeft);
    Serial.print("s rssi=");
    Serial.print(WiFi.RSSI());
    Serial.print(" bench=");
    Serial.print(benchActive ? "ON" : "OFF");
    Serial.print(" lastError=");
    Serial.println(lastError.length() ? lastError : String("none"));
}

static void handleCommand(String cmd) {
    cmd.trim();
    cmd.toLowerCase();

    if (cmd == "on") {
        benchActive = true;
        benchUntilMs = millis() + (uint32_t)BENCH_OVERRIDE_MS;
        desiredOn = false;
        leaseExpiryMs = 0;
        lastError = "";
        relayTarget(true);
        logLine("BENCH: relay ON selama 10 menit (abaikan server)");
    } else if (cmd == "off") {
        benchActive = true;
        benchUntilMs = millis() + (uint32_t)BENCH_OVERRIDE_MS;
        desiredOn = false;
        leaseExpiryMs = 0;
        lastError = "";
        relayTarget(false);
        logLine("BENCH: relay OFF selama 10 menit");
    } else if (cmd == "auto") {
        benchActive = false;
        desiredOn = false;
        leaseExpiryMs = 0;
        lastError = "";
        relayTarget(false);
        firstPoll = true;
        logLine("BENCH: selesai, mengikuti lease server");
    } else if (cmd == "status") {
        printStatus();
    } else if (cmd == "wifi") {
        WiFi.disconnect();
        lastWifiAttempt = 0;
        logLine("Wi-Fi: diputus, menyambung ulang");
    } else if (cmd == "reboot") {
        logLine("reboot...");
        Serial.flush();
        delay(100);
        ESP.restart();
    } else if (cmd == "help") {
        Serial.println("Perintah: status | on | off | auto | wifi | reboot | help");
    } else if (cmd.length() > 0) {
        Serial.println("Perintah tidak dikenal. Ketik 'help'.");
    }
}

static void handleSerial() {
#if ENABLE_BENCH_SERIAL
    while (Serial.available() > 0) {
        char c = (char)Serial.read();
        if (c == '\n' || c == '\r') {
            if (serialLine.length() > 0) {
                handleCommand(serialLine);
                serialLine = "";
            }
        } else if (serialLine.length() < 40) {
            serialLine += c;
        }
    }
#endif
}

// ---------------------------------------------------------------------------
// Setup / loop
// ---------------------------------------------------------------------------
void setup() {
    // Relay OFF paling awal: tulis HIGH sebelum pinMode agar tidak glitch ON.
    digitalWrite(PIN_RELAY_A, HIGH);
    pinMode(PIN_RELAY_A, OUTPUT);
    digitalWrite(PIN_RELAY_B, HIGH);
    pinMode(PIN_RELAY_B, OUTPUT);

    pinMode(PIN_LED_GREEN, OUTPUT);
    pinMode(PIN_LED_BLUE, OUTPUT);
    pinMode(PIN_LED_RED, OUTPUT);
    digitalWrite(PIN_LED_GREEN, LOW);
    digitalWrite(PIN_LED_BLUE, LOW);
    digitalWrite(PIN_LED_RED, LOW);

#if HAS_LOAD_SENSE
    pinMode(PIN_LOAD_SENSE, INPUT);
#endif
    (void)PIN_BUTTON;

    Serial.begin(115200);
    delay(100);

    bootMs = millis();
    lastLoadPowered = readLoadPowered();

    esp_task_wdt_init(WDT_SECONDS, true);
    esp_task_wdt_add(NULL);

    logLine("SMMS power relay v" FIRMWARE_VERSION " device=" DEVICE_ID);
    logLine(String("Relay CH1=GPIO") + String(PIN_RELAY_A) + " CH2=GPIO" + String(PIN_RELAY_B));
    logLine(String("Server ") + leaseUrl());

    wifiBegin();
    lastWifiAttempt = millis();
    logLine("Menunggu Wi-Fi dan lease...");
}

void loop() {
    esp_task_wdt_reset();
    uint32_t now = millis();

    handleSerial();
    wifiEnsure(now);

    if (!benchActive && WiFi.status() == WL_CONNECTED &&
        (firstPoll || (uint32_t)(now - lastPollMs) >= pollIntervalMs)) {
        pollLease(now);
    }

    updateLeaseState(now);
    relayUpdate();
    updateLoadState(now);
    maybeReport(now);
    updateLeds();

    delay(10);
}
