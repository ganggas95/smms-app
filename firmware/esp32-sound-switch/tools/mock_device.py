#!/usr/bin/env python3
"""Mock perangkat ESP32 sound switch untuk uji bench SMMS tanpa perangkat keras.

Meniru kontrak firmware `firmware/esp32-sound-switch`:
    GET  /          halaman HTML sederhana
    GET  /status    JSON kanonik
    GET  /health    JSON legacy
    GET|POST /on    relay ON (idempoten)
    GET|POST /off   relay OFF (idempoten)
    GET  /toggle    balik relay lalu redirect ke /

Contoh:
    python3 tools/mock_device.py --port 8000
    python3 tools/mock_device.py --port 8000 --token rahasia --state on

Di dashboard SMMS isi URL perangkat dengan IP laptop dan port mock, misalnya
`192.168.1.20:8000`.
"""

from __future__ import annotations

import argparse
import json
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse


class DeviceState:
    def __init__(
        self,
        device: str,
        firmware: str,
        relay_on: bool,
        token: str,
        reset_reason: str,
        boot_count: int,
        brownout_count: int,
        temp_c: float,
        temp_status: str,
        temp_sensor_address: str,
        temp_sensor_count: int,
    ) -> None:
        self.device = device
        self.firmware = firmware
        self.relay_on = relay_on
        self.token = token
        self.reset_reason = reset_reason
        self.boot_count = boot_count
        self.brownout_count = brownout_count
        self.temp_c = temp_c
        self.temp_status = temp_status
        self.temp_sensor_address = temp_sensor_address
        self.temp_sensor_count = temp_sensor_count
        self.started = time.monotonic()
        self.lock = threading.Lock()

    def set_relay(self, on: bool) -> bool:
        with self.lock:
            self.relay_on = on
            return self.relay_on

    def toggle(self) -> bool:
        with self.lock:
            self.relay_on = not self.relay_on
            return self.relay_on


STATE: DeviceState | None = None


def _effective_temp_status() -> str:
    assert STATE is not None
    if STATE.temp_status:
        return STATE.temp_status
    if STATE.temp_sensor_count <= 0:
        return "NO_SENSOR"
    if STATE.temp_c >= 60.0:
        return "CRITICAL"
    if STATE.temp_c >= 45.0:
        return "WARN"
    return "OK"


def status_payload() -> dict:
    assert STATE is not None
    with STATE.lock:
        relay_on = STATE.relay_on
    return {
        "ok": True,
        "device": STATE.device,
        "firmware": STATE.firmware,
        "relay": 1 if relay_on else 0,
        "relayOn": relay_on,
        "wifiConnected": True,
        "ip": "127.0.0.1",
        "rssiDbm": -50,
        "uptimeSec": int(time.monotonic() - STATE.started),
        "resetReason": STATE.reset_reason,
        "resetReasonCode": 0,
        "bootCount": STATE.boot_count,
        "brownoutCount": STATE.brownout_count,
        "tempSensorEnabled": True,
        "tempSensorReady": STATE.temp_sensor_count > 0,
        "tempSensorCount": STATE.temp_sensor_count,
        "tempSensorAddress": STATE.temp_sensor_address if STATE.temp_sensor_count > 0 else "",
        "tempC": STATE.temp_c if STATE.temp_sensor_count > 0 else None,
        "tempValid": STATE.temp_sensor_count > 0,
        "tempUpdatedSec": 0,
        "tempStatus": _effective_temp_status(),
        "tempWarnC": 45.0,
        "tempCriticalC": 60.0,
        "freeHeapBytes": 200000,
    }


def legacy_health_payload() -> dict:
    assert STATE is not None
    with STATE.lock:
        relay_on = STATE.relay_on
    return {
        "status": "ok",
        "wifi_connected": True,
        "ip": "127.0.0.1",
        "rssi_dbm": -50,
        "uptime_sec": int(time.monotonic() - STATE.started),
        "free_heap_bytes": 200000,
        "reset_reason": STATE.reset_reason,
        "boot_count": STATE.boot_count,
        "brownout_count": STATE.brownout_count,
        "temp_c": STATE.temp_c if STATE.temp_sensor_count > 0 else None,
        "temp_valid": STATE.temp_sensor_count > 0,
        "temp_status": _effective_temp_status(),
        "relay_1": relay_on,
    }


def html_page() -> str:
    assert STATE is not None
    with STATE.lock:
        relay_on = STATE.relay_on
    control = not STATE.token
    state_label = "NYALA" if relay_on else "MATI"
    state_class = "on" if relay_on else "off"
    buttons = (
        "<a class='btn nyala' href='/on'>NYALAKAN</a>"
        "<a class='btn mati' href='/off'>MATIKAN</a>"
        if control
        else "<p class='muted'>Token aktif: kontrol lewat dashboard SMMS.</p>"
    )
    return f"""<!DOCTYPE html>
<html lang="id"><head><meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>SMMS Mock Sound Switch</title>
<style>
 body {{ font-family: Arial, sans-serif; background:#121212; color:#fff; text-align:center; padding:24px; }}
 .card {{ background:#1e1e1e; padding:20px; border-radius:12px; max-width:420px; margin:20px auto; }}
 .state {{ font-size:30px; font-weight:bold; margin:8px 0 16px; }}
 .on {{ color:#28a745; }} .off {{ color:#dc3545; }}
 .btn {{ display:inline-block; min-width:130px; padding:14px; margin:6px; border-radius:8px; color:#fff; text-decoration:none; font-weight:bold; }}
 .nyala {{ background:#28a745; }} .mati {{ background:#dc3545; }}
 .muted {{ color:#9aa4ad; font-size:13px; }}
</style></head><body>
<h1>{STATE.device}</h1><p class="muted">Mock firmware {STATE.firmware}</p>
<div class="card"><div class="state {state_class}">{state_label}</div>{buttons}</div>
</body></html>"""


class Handler(BaseHTTPRequestHandler):
    server_version = "SMMSMock/1.0"

    def log_message(self, fmt: str, *args) -> None:  # noqa: A003 - signature from base class
        print(f"[mock] {self.address_string()} {fmt % args}")

    def _send_json(self, code: int, payload: dict) -> None:
        body = json.dumps(payload).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _send_html(self, html: str) -> None:
        body = html.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _authorized(self, query: dict) -> bool:
        assert STATE is not None
        if not STATE.token:
            return True
        if self.headers.get("X-Auth-Token") == STATE.token:
            return True
        return query.get("token", [""])[0] == STATE.token

    def _handle(self) -> None:
        assert STATE is not None
        parsed = urlparse(self.path)
        path = parsed.path
        query = parse_qs(parsed.query)

        if path == "/":
            self._send_html(html_page())
            return

        if path == "/health":
            self._send_json(200, legacy_health_payload())
            return

        if not self._authorized(query):
            self._send_json(401, {"ok": False, "error": "UNAUTHORIZED"})
            return

        if path == "/status":
            self._send_json(200, status_payload())
            return

        if path == "/on":
            STATE.set_relay(True)
            print("[mock] relay ON (http)")
            self._send_json(200, {"ok": True, "relayOn": True})
            return

        if path == "/off":
            STATE.set_relay(False)
            print("[mock] relay OFF (http)")
            self._send_json(200, {"ok": True, "relayOn": False})
            return

        if path == "/toggle":
            on = STATE.toggle()
            print(f"[mock] relay {'ON' if on else 'OFF'} (toggle)")
            self.send_response(303)
            self.send_header("Location", "/")
            self.end_headers()
            return

        self._send_json(404, {"ok": False, "error": "NOT_FOUND"})

    def do_GET(self) -> None:  # noqa: N802 - required by base class
        self._handle()

    def do_POST(self) -> None:  # noqa: N802 - required by base class
        length = int(self.headers.get("Content-Length") or 0)
        if length:
            self.rfile.read(length)
        self._handle()


def main() -> None:
    global STATE
    parser = argparse.ArgumentParser(description="Mock ESP32 sound switch untuk SMMS")
    parser.add_argument("--port", type=int, default=8000)
    parser.add_argument("--token", default="", help="token API; kosong = tanpa autentikasi")
    parser.add_argument("--device", default="Sound System Masjid")
    parser.add_argument("--firmware", default="1.3.0-mock")
    parser.add_argument("--state", choices=["on", "off"], default="off")
    parser.add_argument(
        "--reset-reason",
        default="POWERON",
        help="POWERON, BROWNOUT, SW, PANIC, TASK_WDT, EXT, DEEPSLEEP, UNKNOWN, ...",
    )
    parser.add_argument("--boot-count", type=int, default=1)
    parser.add_argument("--brownout-count", type=int, default=0)
    parser.add_argument("--temp-c", type=float, default=34.5)
    parser.add_argument(
        "--temp-status",
        default="",
        help="OK, WARN, CRITICAL, NO_SENSOR, STALE, UNKNOWN; kosong = dihitung dari nilai",
    )
    parser.add_argument("--temp-sensor-address", default="28:FF:00:00:00:00:00:01")
    parser.add_argument("--temp-sensor-count", type=int, default=1)
    args = parser.parse_args()

    STATE = DeviceState(
        device=args.device,
        firmware=args.firmware,
        relay_on=args.state == "on",
        token=args.token,
        reset_reason=args.reset_reason,
        boot_count=args.boot_count,
        brownout_count=args.brownout_count,
        temp_c=args.temp_c,
        temp_status=args.temp_status,
        temp_sensor_address=args.temp_sensor_address,
        temp_sensor_count=args.temp_sensor_count,
    )

    server = ThreadingHTTPServer(("0.0.0.0", args.port), Handler)
    print(f"[mock] {args.device} di http://0.0.0.0:{args.port}")
    print(f"[mock] token: {'aktif' if args.token else 'nonaktif'}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\n[mock] berhenti")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
