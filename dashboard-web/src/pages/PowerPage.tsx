import { useCallback, useEffect, useState, type FormEvent } from "react";
import { ApiError, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useNotice } from "../lib/hooks";
import type { PowerAutomationConfig, PowerConfig, PowerStatus } from "../lib/types";
import { formatDateTime, formatDuration } from "../lib/format";
import {
  Badge,
  Button,
  Card,
  ErrorState,
  Field,
  InlineNotice,
  Loading,
  Notice,
  PageHeader,
} from "../components/ui";

const AUTO_REFRESH_MS = 15_000;

const RESET_REASON_LABELS: Record<string, string> = {
  POWERON: "Power-on normal",
  EXT: "Reset eksternal",
  SW: "Software reset",
  PANIC: "Panic (exception)",
  INT_WDT: "Interrupt watchdog",
  TASK_WDT: "Task watchdog",
  WDT: "Watchdog lain",
  DEEPSLEEP: "Bangun dari deep sleep",
  BROWNOUT: "Brownout (tegangan turun)",
  SDIO: "Reset SDIO",
  UNKNOWN: "Tidak diketahui",
};

function resetReasonLabel(reason?: string | null): string {
  if (!reason) return "—";
  return RESET_REASON_LABELS[reason.trim().toUpperCase()] ?? reason;
}

const TEMPERATURE_STATUS_LABELS: Record<string, string> = {
  OK: "Normal",
  WARN: "Peringatan",
  CRITICAL: "Kritis",
  NO_SENSOR: "Sensor tidak terdeteksi",
  DISABLED: "Sensor nonaktif",
  STALE: "Pembacaan terakhir",
  UNKNOWN: "Belum ada data",
};

function temperatureStatusLabel(status?: string | null): string {
  if (!status) return "—";
  return TEMPERATURE_STATUS_LABELS[status.trim().toUpperCase()] ?? status;
}

function temperatureTone(status?: string | null): string {
  switch (status?.trim().toUpperCase()) {
    case "OK":
      return "teal";
    case "WARN":
    case "CRITICAL":
      return "amber";
    default:
      return "neutral";
  }
}

export function PowerPage() {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [config, setConfig] = useState<PowerConfig | null>(null);
  const [status, setStatus] = useState<PowerStatus | null>(null);

  const [enabled, setEnabled] = useState(false);
  const [deviceUrl, setDeviceUrl] = useState("");
  const [token, setToken] = useState("");
  const [clearToken, setClearToken] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saving, setSaving] = useState(false);
  const [pending, setPending] = useState(false);
  const [autoOnEnabled, setAutoOnEnabled] = useState(false);
  const [autoOnLeadSeconds, setAutoOnLeadSeconds] = useState(60);
  const [autoOffEnabled, setAutoOffEnabled] = useState(false);
  const [savingAutomation, setSavingAutomation] = useState(false);
  const [automationErrors, setAutomationErrors] = useState<Record<string, string>>({});

  const { notice, show, clear } = useNotice();

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [nextConfig, nextStatus, nextAutomation] = await Promise.all([
        apiGet<PowerConfig>("/power/config"),
        apiGet<PowerStatus>("/power/status"),
        apiGet<PowerAutomationConfig>("/power/automation"),
      ]);
      setConfig(nextConfig);
      setEnabled(nextConfig.enabled);
      setDeviceUrl(nextConfig.deviceUrl);
      setToken("");
      setClearToken(false);
      setStatus(nextStatus);
      setAutoOnEnabled(nextAutomation.autoOnEnabled);
      setAutoOnLeadSeconds(nextAutomation.autoOnLeadSeconds);
      setAutoOffEnabled(nextAutomation.autoOffEnabled);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    const timer = window.setInterval(() => {
      apiGet<PowerStatus>("/power/status")
        .then(setStatus)
        .catch(() => {
          // Status terakhir dipertahankan; error ditampilkan saat refresh manual.
        });
    }, AUTO_REFRESH_MS);
    return () => window.clearInterval(timer);
  }, []);

  async function refreshStatus() {
    try {
      setStatus(await apiGet<PowerStatus>("/power/status?refresh=1"));
      show("success", "Status perangkat diperbarui.");
    } catch (cause) {
      show("error", errorMessage(cause));
    }
  }

  async function switchRelay(on: boolean) {
    if (!on && !window.confirm("Matikan daya sound system?")) return;
    setPending(true);
    try {
      setStatus(await apiPost<PowerStatus>("/power/switch", { on }));
      show("success", on ? "Daya sound system dinyalakan." : "Daya sound system dimatikan.");
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setPending(false);
    }
  }

  async function saveConfig(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setFieldErrors({});
    try {
      const next = await apiPut<PowerConfig>("/power/config", {
        enabled,
        deviceUrl,
        token: clearToken ? "" : token.trim() === "" ? null : token.trim(),
      });
      setConfig(next);
      setEnabled(next.enabled);
      setDeviceUrl(next.deviceUrl);
      setToken("");
      setClearToken(false);
      show("success", "Konfigurasi perangkat disimpan.");
      setStatus(await apiGet<PowerStatus>("/power/status?refresh=1"));
    } catch (cause) {
      if (cause instanceof ApiError) {
        setFieldErrors(cause.fields ?? {});
      }
      show("error", errorMessage(cause));
    } finally {
      setSaving(false);
    }
  }

  async function saveAutomation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (autoOnLeadSeconds < 0 || autoOnLeadSeconds > 3600) {
      setAutomationErrors({ autoOnLeadSeconds: "Lead time harus 0–3600 detik." });
      show("error", "Lead time tidak valid.");
      return;
    }
    setSavingAutomation(true);
    setAutomationErrors({});
    try {
      const next = await apiPut<PowerAutomationConfig>("/power/automation", {
        autoOnEnabled,
        autoOnLeadSeconds,
        autoOffEnabled,
      });
      setAutoOnEnabled(next.autoOnEnabled);
      setAutoOnLeadSeconds(next.autoOnLeadSeconds);
      setAutoOffEnabled(next.autoOffEnabled);
      show("success", "Otomatisasi daya disimpan.");
    } catch (cause) {
      if (cause instanceof ApiError) {
        setAutomationErrors(cause.fields ?? {});
      }
      show("error", errorMessage(cause));
    } finally {
      setSavingAutomation(false);
    }
  }

  if (loading && !status) {
    return <Loading label="Memuat status daya..." />;
  }
  if (error || !status) {
    return <ErrorState message={error ?? "Status daya tidak tersedia."} onRetry={() => void load()} />;
  }

  const configured = status.configured;
  const canControl = configured && status.enabled && status.online;
  const relayLabel = status.relayOn == null ? "—" : status.relayOn ? "NYALA" : "MATI";
  const badge = !configured
    ? { tone: "amber", label: "Belum dikonfigurasi" }
    : !status.enabled
      ? { tone: "neutral", label: "Nonaktif" }
      : status.online
        ? { tone: "teal", label: "Online" }
        : { tone: "amber", label: "Offline" };
  const brownout = status.resetReason?.trim().toUpperCase() === "BROWNOUT";
  const hasResetTelemetry =
    status.resetReason != null || status.bootCount != null || status.brownoutCount != null;
  const telemetryPlaceholder = !configured
    ? "Perangkat ESP32 belum dikonfigurasi."
    : !status.enabled
      ? "Kontrol daya sedang nonaktif. Aktifkan kontrol daya untuk membaca diagnostik."
      : !status.online
        ? "Perangkat sedang offline. Data diagnostik akan muncul setelah perangkat terhubung."
        : "Firmware ESP32 belum menyediakan data reset reason. Perbarui firmware ke versi 1.2.0 atau lebih baru.";
  const temperatureStatus = status.temperatureStatus?.trim().toUpperCase() ?? null;
  const hasTemperatureTelemetry =
    status.temperatureC != null ||
    status.temperatureSensorReady != null ||
    temperatureStatus != null;
  const temperaturePlaceholder = !configured
    ? "Perangkat ESP32 belum dikonfigurasi."
    : !status.enabled
      ? "Kontrol daya sedang nonaktif. Aktifkan kontrol daya untuk membaca sensor suhu."
      : !status.online
        ? "Perangkat sedang offline. Data suhu terakhir akan muncul setelah perangkat terhubung."
        : "Firmware ESP32 belum menyediakan data suhu. Perbarui firmware ke versi 1.3.0 atau lebih baru.";
  const temperatureAgeLabel =
    status.temperatureAgeSeconds == null
      ? "—"
      : status.temperatureAgeSeconds < 60
        ? `${status.temperatureAgeSeconds} detik lalu`
        : `${formatDuration(status.temperatureAgeSeconds)} lalu`;
  const temperatureSensorLabel = status.temperatureSensorReady
    ? `${status.temperatureSensorCount ?? 1} sensor${
        status.temperatureSensor ? ` · ${status.temperatureSensor}` : ""
      }`
    : "Tidak terdeteksi";

  return (
    <div className="page-stack">
      <Notice notice={notice} onClose={clear} />
      <PageHeader
        title="Daya & Sound System"
        description="Kontrol relay ESP32 yang menyalakan daya amplifier dan sound system masjid."
        actions={
          <Button variant="secondary" onClick={() => void refreshStatus()}>
            Segarkan status
          </Button>
        }
      />

      <Card
        title="Status perangkat"
        description="Status relay adalah perintah firmware, bukan sensor beban."
        actions={<Badge tone={badge.tone}>{badge.label}</Badge>}
      >
        <div className="stat-grid">
          <div
            className={`stat ${
              status.relayOn === true ? "teal" : status.relayOn === false ? "amber" : "neutral"
            }`}
          >
            <span>Relay</span>
            <strong>{relayLabel}</strong>
          </div>
          <div className={`stat ${status.online ? "teal" : "amber"}`}>
            <span>Koneksi</span>
            <strong>{status.online ? "Online" : status.enabled ? "Offline" : "Nonaktif"}</strong>
          </div>
          <div className="stat">
            <span>IP perangkat</span>
            <strong>{status.ip ?? "—"}</strong>
          </div>
          <div className="stat">
            <span>RSSI</span>
            <strong>{status.rssiDbm != null ? `${status.rssiDbm} dBm` : "—"}</strong>
          </div>
          <div className="stat">
            <span>Uptime</span>
            <strong>{status.uptimeSeconds != null ? formatDuration(status.uptimeSeconds) : "—"}</strong>
          </div>
          <div className="stat">
            <span>Firmware</span>
            <strong>{status.firmware ?? "—"}</strong>
          </div>
        </div>

        <dl className="kv" style={{ marginTop: 18 }}>
          <div>
            <dt>Alamat perangkat</dt>
            <dd className="mono">{status.deviceUrl ?? config?.deviceUrl ?? "—"}</dd>
          </div>
          <div>
            <dt>Nama perangkat</dt>
            <dd>{status.deviceName ?? "—"}</dd>
          </div>
          <div>
            <dt>Terakhir terlihat</dt>
            <dd>{formatDateTime(status.lastSeenAt)}</dd>
          </div>
          <div>
            <dt>Kontrol daya</dt>
            <dd>{status.enabled ? "Aktif" : "Nonaktif"}</dd>
          </div>
        </dl>

        {status.lastError ? <InlineNotice kind="warning">{status.lastError}</InlineNotice> : null}

        <div className="inline-group" style={{ marginTop: 18 }}>
          <Button onClick={() => void switchRelay(true)} disabled={!canControl || pending}>
            Nyalakan Sound System
          </Button>
          <Button
            variant="danger"
            onClick={() => void switchRelay(false)}
            disabled={!canControl || pending}
          >
            Matikan Sound System
          </Button>
        </div>
        {!canControl ? (
          <p className="muted small" style={{ marginTop: 10 }}>
            {!configured
              ? "Isi alamat perangkat dan aktifkan kontrol daya terlebih dahulu."
              : !status.enabled
                ? "Kontrol daya sedang dinonaktifkan."
                : "Perangkat sedang offline. Periksa IP, daya, dan jaringan ESP32."}
          </p>
        ) : null}
      </Card>

      <Card
        title="Diagnostik mikrokontroler"
        description="Data reset terakhir ESP32. Berguna untuk mendeteksi brownout saat relay/amplifier switching."
        actions={
          <Badge tone={brownout ? "amber" : "neutral"}>
            {brownout ? "BROWNOUT TERDETEKSI" : "TIDAK ADA BROWNOUT"}
          </Badge>
        }
      >
        {hasResetTelemetry ? (
          <>
            <div className="stat-grid">
              <div className={`stat ${brownout ? "amber" : "neutral"}`}>
                <span>Reset terakhir</span>
                <strong>{resetReasonLabel(status.resetReason)}</strong>
              </div>
              <div className="stat">
                <span>Jumlah boot</span>
                <strong>
                  {status.bootCount != null ? status.bootCount.toLocaleString("id-ID") : "—"}
                </strong>
              </div>
              <div className={`stat ${(status.brownoutCount ?? 0) > 0 ? "amber" : "teal"}`}>
                <span>Brownout</span>
                <strong>{status.brownoutCount != null ? `${status.brownoutCount} kali` : "—"}</strong>
              </div>
              <div className="stat">
                <span>Uptime</span>
                <strong>
                  {status.uptimeSeconds != null ? formatDuration(status.uptimeSeconds) : "—"}
                </strong>
              </div>
            </div>
            {brownout ? (
              <InlineNotice kind="warning">
                ESP32 terakhir reset karena brownout. Periksa catu 5 V/3,3 V, koil relay, dan jalur
                kontaktor. Jika brownout berulang tepat saat amplifier dinyalakan, tambahkan
                soft-start atau pisahkan catu koil relay.
              </InlineNotice>
            ) : null}
            <p className="muted small" style={{ marginTop: 12 }}>
              Reset reason dibaca dari ESP32 dan dihitung per boot. Brownout menandakan tegangan
              suplai sempat drop; ini indikasi awal gangguan catu daya, bukan kerusakan chip.
            </p>
          </>
        ) : (
          <p className="muted small">{telemetryPlaceholder}</p>
        )}
      </Card>

      <Card
        title="Suhu & sensor DS18B20"
        description="Pemantauan suhu box dari probe DS18B20 di ESP32."
        actions={
          <Badge tone={temperatureTone(temperatureStatus)}>
            {temperatureStatusLabel(temperatureStatus)}
          </Badge>
        }
      >
        {hasTemperatureTelemetry ? (
          <>
            <div className="stat-grid">
              <div
                className={`stat ${
                  temperatureStatus === "OK"
                    ? "teal"
                    : temperatureStatus
                      ? "amber"
                      : "neutral"
                }`}
              >
                <span>Suhu</span>
                <strong>
                  {status.temperatureC != null ? `${status.temperatureC.toFixed(1)} °C` : "—"}
                </strong>
              </div>
              <div className="stat">
                <span>Status</span>
                <strong>{temperatureStatusLabel(temperatureStatus)}</strong>
              </div>
              <div className="stat">
                <span>Sensor</span>
                <strong>{temperatureSensorLabel}</strong>
              </div>
              <div className="stat">
                <span>Pembaruan</span>
                <strong>{temperatureAgeLabel}</strong>
              </div>
            </div>
            {temperatureStatus === "WARN" || temperatureStatus === "CRITICAL" ? (
              <InlineNotice kind="warning">
                Suhu box {temperatureStatus === "CRITICAL" ? "kritis" : "mulai tinggi"}. Periksa
                ventilasi box, jauhkan probe/PSU dari kontaktor, dan pertimbangkan fan 5 V/12 V
                terpisah bila suhu terus naik.
              </InlineNotice>
            ) : null}
            {temperatureStatus === "NO_SENSOR" ? (
              <InlineNotice kind="warning">
                Sensor DS18B20 tidak terdeteksi. Periksa wiring VDD 3,3 V, GND, DQ ke GPIO4, dan
                pull-up 4,7 kΩ antara DQ dan 3,3 V.
              </InlineNotice>
            ) : null}
            {temperatureStatus === "STALE" ? (
              <InlineNotice kind="warning">
                Pembacaan terakhir gagal; nilai yang tampil adalah data valid terakhir. Periksa
                kabel probe dan koneksi 1-Wire.
              </InlineNotice>
            ) : null}
            <p className="muted small" style={{ marginTop: 12 }}>
              DS18B20 mengukur suhu di titik probe, bukan rata-rata seluruh isi box. Ambang
              peringatan {status.temperatureWarnC ?? 45} °C, kritis{" "}
              {status.temperatureCriticalC ?? 60} °C.
            </p>
          </>
        ) : (
          <p className="muted small">{temperaturePlaceholder}</p>
        )}
      </Card>

      <Card
        title="Otomatisasi daya"
        description="Integrasi langsung dengan jadwal audio dan jendela shalat. Tombol manual di atas tetap selalu dapat dipakai."
      >
        <form className="form-grid" onSubmit={saveAutomation}>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={autoOnEnabled}
              onChange={(event) => setAutoOnEnabled(event.target.checked)}
            />
            Nyalakan otomatis sebelum audio
          </label>

          <Field
            label="Nyalakan sebelum audio (detik)"
            hint="0 = tepat saat audio mulai. Contoh 60 = 1 menit sebelum audio pertama untuk shalat tersebut. Maksimal 3600."
            error={automationErrors.autoOnLeadSeconds}
          >
            <input
              className="input"
              type="number"
              min={0}
              max={3600}
              value={autoOnLeadSeconds}
              onChange={(event) => setAutoOnLeadSeconds(Number(event.target.value))}
            />
          </Field>

          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={autoOffEnabled}
              onChange={(event) => setAutoOffEnabled(event.target.checked)}
            />
            Matikan otomatis setelah shalat selesai
          </label>

          <div className="inline-group">
            <Button type="submit" disabled={savingAutomation}>
              {savingAutomation ? "Menyimpan..." : "Simpan otomatisasi"}
            </Button>
          </div>
        </form>
        <p className="muted small">
          Auto-on memakai audio pertama yang dijadwalkan untuk shalat tersebut, termasuk audio
          utama, prioritas, penanda azan/iqamah, Jumat, dan Imsak. Auto-off mengikuti akhir jendela
          shalat/recovery; jika audio masih diputar, relay baru dimatikan setelah audio selesai.
          Mematikan relay secara manual pada sesi yang sama tidak akan dinyalakan ulang otomatis
          sampai sesi shalat berikutnya. Otomatisasi memerlukan kontrol daya perangkat diaktifkan
          dan aplikasi SMMS berjalan.
        </p>
      </Card>

      <Card
        title="Konfigurasi perangkat"
        description="Alamat ESP32 di LAN masjid. Disarankan memakai DHCP reservation agar IP tidak berubah."
      >
        <form className="form-grid" onSubmit={saveConfig}>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={enabled}
              onChange={(event) => setEnabled(event.target.checked)}
            />
            Aktifkan kontrol daya dari SMMS
          </label>

          <div className="form-grid two">
            <Field
              label="Alamat perangkat"
              hint="Contoh: 192.168.1.50 atau 192.168.1.50:8000"
              error={fieldErrors.deviceUrl}
            >
              <input
                className="input"
                value={deviceUrl}
                onChange={(event) => setDeviceUrl(event.target.value)}
                placeholder="192.168.1.50"
                autoComplete="off"
              />
            </Field>

            <Field
              label="Token perangkat"
              hint={
                config?.hasToken
                  ? "Token sudah tersimpan. Kosongkan bila tidak diubah."
                  : "Opsional; samakan dengan API_TOKEN di firmware."
              }
              error={fieldErrors.token}
            >
              <input
                className="input"
                type="password"
                value={token}
                onChange={(event) => setToken(event.target.value)}
                placeholder={config?.hasToken ? "Tidak berubah" : "Kosong = tanpa token"}
                autoComplete="new-password"
              />
            </Field>
          </div>

          {config?.hasToken ? (
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={clearToken}
                onChange={(event) => setClearToken(event.target.checked)}
              />
              Hapus token tersimpan
            </label>
          ) : null}

          <div className="inline-group">
            <Button type="submit" disabled={saving}>
              {saving ? "Menyimpan..." : "Simpan konfigurasi"}
            </Button>
            <Button variant="secondary" onClick={() => void load()} disabled={saving}>
              Muat ulang
            </Button>
          </div>
        </form>
        <p className="muted small">
          ESP32 hanya mendukung Wi-Fi 2,4 GHz. Bila token diisi, halaman web perangkat menjadi
          read-only dan kontrol dilakukan dari dashboard ini.
        </p>
      </Card>

      <Card title="Catatan operasional" description="Hal yang perlu diketahui takmir.">
        <ul className="check-list">
          <li>
            Status relay adalah status perintah firmware, bukan sensor beban. Amplifier bisa saja
            mati walaupun relay menyala.
          </li>
          <li>Sakelar fisik di panel tetap berlaku; perubahannya terlihat setelah status disegarkan.</li>
          <li>
            Relay hanya boleh menggerakkan koil kontaktor. Instalasi 220 V wajib dikerjakan teknisi
            berkompeten.
          </li>
          <li>Perangkat hanya diakses dari LAN. Gunakan token bila jaringan dipakai bersama.</li>
        </ul>
      </Card>
    </div>
  );
}
