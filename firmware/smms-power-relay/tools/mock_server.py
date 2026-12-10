#!/usr/bin/env python3
"""Mock server SMMS untuk uji bench firmware relay tanpa aplikasi Android.

Hanya untuk pengujian di laptop. Tidak untuk produksi.

Contoh:
    python3 tools/mock_server.py --port 8088 --token uji-token --lease 120
    curl http://127.0.0.1:8088/mock/on
    curl http://127.0.0.1:8088/mock/off

Lalu set di include/config.h:
    SMMS_HOST = IP laptop
    SMMS_PORT = 8088
    DEVICE_TOKEN = "uji-token"
"""

import argparse
import json
from datetime import datetime, timedelta, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

WITA = timezone(timedelta(hours=8))
STATE = {"desired": "OFF"}
ARGS = None


def iso(moment):
    return moment.isoformat(timespec="seconds")


def log(text):
    stamp = datetime.now(WITA).strftime("%H:%M:%S")
    print(f"[{stamp}] {text}", flush=True)


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        log("http " + (fmt % args))

    def _send(self, code, body=b"", content_type="application/json"):
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if body:
            self.wfile.write(body)

    def _json(self, code, payload):
        self._send(code, json.dumps(payload).encode("utf-8"))

    def _authorized(self):
        if not ARGS.token:
            return True
        return (
            self.headers.get("X-Device-Id") == ARGS.device
            and self.headers.get("X-Device-Token") == ARGS.token
        )

    def _unauthorized(self):
        self._json(
            401,
            {"error": {"code": "UNAUTHORIZED", "message": "Token perangkat tidak valid"}},
        )

    def do_GET(self):  # noqa: N802 (API http.server)
        if self.path == "/api/v1/device/power/lease":
            if not self._authorized():
                self._unauthorized()
                return

            now = datetime.now(WITA)
            desired = STATE["desired"]
            on = desired == "ON"
            payload = {
                "deviceId": ARGS.device,
                "desired": desired,
                "reason": "AUDIO_WINDOW" if on else "NO_WINDOW",
                "windowStart": iso(now - timedelta(minutes=5)) if on else None,
                "windowEnd": iso(now + timedelta(minutes=25)) if on else None,
                "nextWindowStart": None,
                "leaseSeconds": ARGS.lease,
                "pollAfterSeconds": 10 if on else 60,
                "serverTime": iso(now),
                "scheduleVersion": 1,
            }
            log(f"lease → {desired} (device={ARGS.device})")
            self._json(200, payload)
            return

        if self.path in ("/mock/on", "/mock/off"):
            STATE["desired"] = "ON" if self.path.endswith("on") else "OFF"
            log(f"state diubah manual → {STATE['desired']}")
            self._send(200, f"desired={STATE['desired']}\n".encode(), "text/plain")
            return

        if self.path == "/":
            self._json(
                200,
                {
                    "device": ARGS.device,
                    "desired": STATE["desired"],
                    "leaseSeconds": ARGS.lease,
                    "tokenRequired": bool(ARGS.token),
                },
            )
            return

        self._json(404, {"error": {"code": "NOT_FOUND", "message": "Path tidak dikenal"}})

    def do_POST(self):  # noqa: N802
        if self.path == "/api/v1/device/power/report":
            if not self._authorized():
                self._unauthorized()
                return

            length = int(self.headers.get("Content-Length", "0") or 0)
            raw = self.rfile.read(length) if length else b"{}"
            try:
                data = json.loads(raw.decode("utf-8") or "{}")
            except (ValueError, UnicodeDecodeError):
                self._json(
                    400,
                    {"error": {"code": "VALIDATION_ERROR", "message": "Body tidak valid"}},
                )
                return

            log(
                "report ← relay={} load={} selector={} rssi={} fw={} err={}".format(
                    data.get("relay"),
                    data.get("loadPowered"),
                    data.get("selector"),
                    data.get("rssi"),
                    data.get("firmware"),
                    data.get("lastError"),
                )
            )
            self._send(204)
            return

        self._json(404, {"error": {"code": "NOT_FOUND", "message": "Path tidak dikenal"}})


def main():
    global ARGS

    parser = argparse.ArgumentParser(description="Mock server SMMS power relay (bench)")
    parser.add_argument("--port", type=int, default=8088)
    parser.add_argument("--device", default="mixer-01")
    parser.add_argument("--token", default="", help="Kosong = tidak memeriksa token")
    parser.add_argument("--lease", type=int, default=120, help="Detik lease (60-1800)")
    parser.add_argument(
        "--desired",
        choices=["on", "off"],
        default="off",
        help="Status awal",
    )
    ARGS = parser.parse_args()
    ARGS.lease = max(60, min(1800, ARGS.lease))
    STATE["desired"] = "ON" if ARGS.desired == "on" else "OFF"

    log("Mock server SMMS power relay")
    log(f"device={ARGS.device} lease={ARGS.lease}s token={'diperiksa' if ARGS.token else 'bebas'}")
    log(f"lease  http://<IP-LAPTOP>:{ARGS.port}/api/v1/device/power/lease")
    log(f"report http://<IP-LAPTOP>:{ARGS.port}/api/v1/device/power/report")
    log(f"toggle http://127.0.0.1:{ARGS.port}/mock/on dan /mock/off")
    log("Tekan Ctrl+C untuk berhenti.")

    server = ThreadingHTTPServer(("0.0.0.0", ARGS.port), Handler)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        log("berhenti")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
