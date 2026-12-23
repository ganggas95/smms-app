import { useState } from "react";
import { apiGet, apiPost, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type { AuditPage, NetworkInfo, SystemStatus, TimeSyncResult, VersionInfo } from "../lib/types";
import { formatDateTime, formatDuration } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, InlineNotice, Loading, Notice, PageHeader, Pagination, Tabs, Toolbar } from "../components/ui";

type SystemTab = "overview" | "audit";

const TIME_TRUST_LABEL: Record<string, string> = {
  SYNCING: "Menyinkronkan...",
  TRUSTED: "Tersinkron",
  UNVERIFIED: "Belum terverifikasi",
  INVALID: "Tidak valid",
};

const TIME_TRUST_TONE: Record<string, string> = {
  SYNCING: "neutral",
  TRUSTED: "teal",
  UNVERIFIED: "amber",
  INVALID: "amber",
};

function trustLabel(value: string | null | undefined): string {
  if (!value) return "—";
  return TIME_TRUST_LABEL[value] ?? value;
}

function trustTone(value: string | null | undefined): string {
  if (!value) return "neutral";
  return TIME_TRUST_TONE[value] ?? "neutral";
}

interface SystemData {
  status: SystemStatus;
  network: NetworkInfo;
  version: VersionInfo;
  audit: AuditPage;
}

export function SystemPage() {
  const { data, error, loading, reload } = useAsyncData<SystemData>(async () => {
    const [status, network, version, audit] = await Promise.all([
      apiGet<SystemStatus>("/system/status"),
      apiGet<NetworkInfo>("/system/network"),
      apiGet<VersionInfo>("/system/version"),
      apiGet<AuditPage>("/audit-logs?limit=50"),
    ]);
    return { status, network, version, audit };
  }, []);
  const { notice, show, clear } = useNotice();
  const [timeBusy, setTimeBusy] = useState<string | null>(null);
  const [typeFilter, setTypeFilter] = useState("");
  const [search, setSearch] = useState("");
  const [tab, setTab] = useState<SystemTab>("overview");

  const needle = search.trim().toLowerCase();
  const audit = (data?.audit.items ?? []).filter((entry) => {
    if (typeFilter && entry.entityType !== typeFilter) return false;
    if (!needle) return true;
    return (
      entry.action.toLowerCase().includes(needle) ||
      entry.entityType.toLowerCase().includes(needle) ||
      (entry.changeSummary?.toLowerCase().includes(needle) ?? false) ||
      (entry.ip?.toLowerCase().includes(needle) ?? false)
    );
  });
  const auditPagination = usePagination(audit, 10);

  if (loading && !data) return <Loading label="Memuat status sistem..." />;
  if (error || !data) return <ErrorState message={error ?? "Status sistem tidak tersedia."} onRetry={reload} />;

  const types = [...new Set(data.audit.items.map((entry) => entry.entityType))].sort();
  const timeTrust = data.status.timeTrust ?? (data.status.clockWarning ? "INVALID" : "TRUSTED");

  async function syncAutomatically() {
    setTimeBusy("auto");
    try {
      const result = await apiPost<TimeSyncResult>("/system/time/sync");
      show("success", `Sinkronisasi waktu selesai: ${trustLabel(result.trust)}.`);
      await reload();
    } catch (syncError) {
      show("error", errorMessage(syncError));
    } finally {
      setTimeBusy(null);
    }
  }

  async function syncFromThisDevice() {
    const applied = window.confirm(
      "Gunakan jam dari perangkat ini untuk TV? Pastikan jam HP/PC ini sudah benar. " +
        "Jika dashboard meminta login ulang setelahnya, masuk kembali.",
    );
    if (!applied) return;
    setTimeBusy("manual");
    try {
      await apiPost<TimeSyncResult>("/system/time", { epochMillis: Date.now() });
      show("success", "Jam TV diperbarui dari perangkat ini.");
      await reload();
    } catch (syncError) {
      show("error", errorMessage(syncError));
    } finally {
      setTimeBusy(null);
    }
  }

  return (
    <div className="page-stack">
      <PageHeader
        title="Sistem & Audit"
        description="Status server lokal, jaringan, versi aplikasi, dan jejak perubahan."
        actions={<Button variant="secondary" onClick={reload}>Segarkan</Button>}
      />
      <Notice notice={notice} onClose={clear} />
      <div className="stat-grid">
        <div className={`stat ${data.status.databaseHealthy ? "teal" : "amber"}`}><span>Database</span><strong>{data.status.databaseHealthy ? "Sehat" : "Perlu cek"}</strong></div>
        <div className="stat"><span>Uptime</span><strong>{formatDuration(data.status.uptimeSeconds)}</strong></div>
        <div className="stat"><span>Port server</span><strong>{data.status.serverPort}</strong></div>
        <div className="stat"><span>Versi</span><strong>{data.version.version}</strong></div>
        <div className={`stat ${trustTone(timeTrust)}`}><span>Jam perangkat</span><strong>{trustLabel(timeTrust)}</strong></div>
        <div className={`stat ${data.status.homeLauncher ? "teal" : "amber"}`}><span>Auto-start</span><strong>{data.status.homeLauncher ? "SMMS Home" : "Belum"}</strong></div>
      </div>

      <Card
        title="Sinkronisasi waktu"
        description="SMMS memakai jam aplikasi sendiri yang diverifikasi lewat NTP/HTTP, dengan fallback RTC ESP32 di LAN. Jam sistem Android tidak diubah."
        actions={<Badge tone={trustTone(timeTrust)}>{trustLabel(timeTrust)}</Badge>}
      >
        {data.status.clockWarning ? (
          <InlineNotice kind="warning">
            Jam perangkat terbukti tidak sesuai. Jadwal shalat dan audio ditahan sampai jam benar.
            Sambungkan internet, pastikan RTC ESP32 aktif, atau gunakan tombol di bawah.
          </InlineNotice>
        ) : null}
        <dl className="kv">
          <div><dt>Jam TV saat ini</dt><dd>{formatDateTime(data.status.deviceNow)}</dd></div>
          <div><dt>Sumber jam</dt><dd>{data.status.timeSource ?? "—"}</dd></div>
          <div><dt>Sinkron terakhir</dt><dd>{formatDateTime(data.status.lastTimeSyncAt)}</dd></div>
          {data.status.timeSyncError ? (
            <div><dt>Kendala terakhir</dt><dd>{data.status.timeSyncError}</dd></div>
          ) : null}
        </dl>
        <div className="inline-group">
          <Button onClick={syncAutomatically} disabled={timeBusy !== null}>
            {timeBusy === "auto" ? "Menyinkronkan..." : "Sinkronkan otomatis"}
          </Button>
          <Button variant="secondary" onClick={syncFromThisDevice} disabled={timeBusy !== null}>
            {timeBusy === "manual" ? "Menerapkan..." : "Gunakan jam perangkat ini"}
          </Button>
        </div>
        <p className="muted small">
          Tombol terakhir berguna jika TV tidak punya internet dan RTC ESP32 belum tersedia; pastikan jam HP/PC ini benar.
          Untuk sinkronisasi EQuran lewat HTTPS, jam sistem TV tetap harus diatur otomatis.
          Sinkronisasi otomatis hanya mengirim permintaan waktu NTP/HTTP atau membaca RTC perangkat ESP32 di LAN, tanpa data pribadi.
        </p>
      </Card>

      <Tabs<SystemTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "overview", label: "Ringkasan Sistem" },
          { id: "audit", label: "Audit Log", badge: data.audit.total },
        ]}
      />

      {tab === "overview" ? (
        <>
      <div className="split-grid">
        <Card title="Jaringan" description="Alamat yang dipakai dashboard dan QR TV.">
          <dl className="kv">
            <div><dt>URL LAN</dt><dd className="mono">{data.network.url ?? "—"}</dd></div>
            <div><dt>IP</dt><dd>{data.network.ip ?? "—"}</dd></div>
            <div><dt>Port</dt><dd>{data.network.port}</dd></div>
            <div><dt>Status</dt><dd><Badge tone={data.network.connected ? "teal" : "amber"}>{data.network.connected ? "Terhubung" : "Tidak terhubung"}</Badge></dd></div>
          </dl>
          <div className="qr-wrap">
            <img className="qr small-qr" src="/api/v1/system/qr.png" alt="QR alamat dashboard" />
            <p className="muted small">QR mengikuti alamat IP TV saat ini.</p>
          </div>
        </Card>

        <Card title="Status aplikasi" description="Ringkasan konfigurasi dan aktivitas.">
          <dl className="kv">
            <div><dt>Setup selesai</dt><dd>{data.status.setupCompleted ? "Ya" : "Belum"}</dd></div>
            <div><dt>Backup terakhir</dt><dd>{formatDateTime(data.status.lastBackupAt)}</dd></div>
            <div><dt>Sync terakhir</dt><dd>{formatDateTime(data.status.lastSyncAt)}</dd></div>
            <div><dt>Tipe build</dt><dd>{data.version.buildType ?? "—"}</dd></div>
            <div><dt>Status jam</dt><dd>{trustLabel(timeTrust)}</dd></div>
          </dl>
          <p className="muted small">
            Server berjalan di perangkat TV. Tidak ada data yang dikirim ke layanan eksternal selain
            permintaan sync EQuran.id bila diaktifkan dan permintaan waktu NTP/HTTP untuk
            sinkronisasi jam.
          </p>
        </Card>
      </div>

      <Card
        title="Auto-start setelah reboot"
        description="Google TV tidak mengizinkan aplikasi biasa membuka layar dari background. Jadikan SMMS sebagai aplikasi Home agar layar, server, dan audio otomatis berjalan setelah listrik kembali."
      >
        <div className="inline-group">
          <Badge tone={data.status.homeLauncher ? "teal" : "amber"}>
            {data.status.homeLauncher ? "SMMS SUDAH MENJADI HOME" : "BELUM MENJADI HOME"}
          </Badge>
        </div>
        <p className="muted small">
          {data.status.homeLauncher
            ? "Auto-start aktif. Setelah reboot, SMMS akan dibuka sebagai Home dan server berjalan otomatis."
            : "Pilih SMMS sebagai aplikasi Home/default launcher di Settings TV, atau gunakan perintah ADB di bawah."}
        </p>
        <p className="muted small">Lewat ADB:</p>
        <p className="command-line">adb shell cmd package set-home-activity --user 0 com.alhikmah.smms/.MainActivity</p>
        <p className="muted small">Kembalikan ke Google TV launcher:</p>
        <p className="command-line">adb shell cmd package set-home-activity --user 0 com.google.android.tvlauncher/.MainActivity</p>
        <p className="muted small">
          Jika TV menolak launcher pihak ketiga, aktifkan opsi Auto-start/Startup app bawaan TV
          atau gunakan MDM/device owner untuk kiosk.
        </p>
      </Card>

      <Card title="Catatan operasional" description="Hal yang perlu diketahui takmir.">
        <ul className="check-list">
          <li>Jangan mematikan TV saat proses backup/restore berjalan.</li>
          <li>Jika TV berganti IP, QR dan alamat dashboard mengikuti otomatis.</li>
          <li>Audit log tidak menyimpan password atau token sesi.</li>
          <li>Untuk keamanan, dashboard hanya menerima koneksi dari jaringan lokal.</li>
        </ul>
      </Card>
        </>
      ) : null}

      {tab === "audit" ? (
      <Card
        title="Audit log"
        description={`${data.audit.total} entri tersimpan, menampilkan 50 terbaru.`}
      >
        <Toolbar>
          <div className="filter-group">
            <input
              className="input search-input"
              placeholder="Cari aksi, ringkasan, atau IP..."
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                auditPagination.setPage(1);
              }}
            />
            <select
              className="input"
              style={{ width: "auto", minWidth: 160 }}
              value={typeFilter}
              onChange={(event) => {
                setTypeFilter(event.target.value);
                auditPagination.setPage(1);
              }}
              aria-label="Filter tipe entitas"
            >
              <option value="">Semua tipe</option>
              {types.map((type) => <option key={type} value={type}>{type}</option>)}
            </select>
          </div>
          <Badge tone="neutral">{audit.length} entri</Badge>
        </Toolbar>
        {audit.length === 0 ? (
          <EmptyState title="Tidak ada audit" description="Perubahan data akan tercatat di sini." />
        ) : (
          <>
            <div className="table-scroll">
              <table className="data-table audit-table">
                <thead><tr><th>Waktu</th><th>Aksi</th><th>Entitas</th><th>Ringkasan</th><th>IP</th></tr></thead>
                <tbody>
                  {auditPagination.pageItems.map((entry) => (
                    <tr key={entry.id}>
                      <td>{formatDateTime(entry.createdAt)}</td>
                      <td><strong>{entry.action}</strong></td>
                      <td>{entry.entityType}{entry.entityId ? <div className="muted small mono">{entry.entityId}</div> : null}</td>
                      <td className="wrap">{entry.changeSummary ?? "—"}</td>
                      <td className="mono small">{entry.ip ?? "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={auditPagination.page}
              totalPages={auditPagination.totalPages}
              totalItems={auditPagination.totalItems}
              pageSize={auditPagination.pageSize}
              onPageChange={auditPagination.setPage}
              onPageSizeChange={auditPagination.setPageSize}
              pageSizeOptions={[10, 25, 50]}
            />
          </>
        )}
      </Card>
      ) : null}
    </div>
  );
}
