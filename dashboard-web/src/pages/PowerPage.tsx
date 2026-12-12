import { useCallback, useEffect, useState, type FormEvent } from "react";
import { ApiError, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useNotice } from "../lib/hooks";
import type { PowerConfig, PowerStatus } from "../lib/types";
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

  const { notice, show, clear } = useNotice();

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [nextConfig, nextStatus] = await Promise.all([
        apiGet<PowerConfig>("/power/config"),
        apiGet<PowerStatus>("/power/status"),
      ]);
      setConfig(nextConfig);
      setEnabled(nextConfig.enabled);
      setDeviceUrl(nextConfig.deviceUrl);
      setToken("");
      setClearToken(false);
      setStatus(nextStatus);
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
