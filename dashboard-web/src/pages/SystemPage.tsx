import { useState } from "react";
import { apiGet } from "../lib/api";
import { useAsyncData, usePagination } from "../lib/hooks";
import type { AuditPage, NetworkInfo, SystemStatus, VersionInfo } from "../lib/types";
import { formatDateTime, formatDuration } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Loading, PageHeader, Pagination, Tabs, Toolbar } from "../components/ui";

type SystemTab = "overview" | "audit";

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

  return (
    <div className="page-stack">
      <PageHeader
        title="Sistem & Audit"
        description="Status server lokal, jaringan, versi aplikasi, dan jejak perubahan."
        actions={<Button variant="secondary" onClick={reload}>Segarkan</Button>}
      />
      <div className="stat-grid">
        <div className={`stat ${data.status.databaseHealthy ? "teal" : "amber"}`}><span>Database</span><strong>{data.status.databaseHealthy ? "Sehat" : "Perlu cek"}</strong></div>
        <div className="stat"><span>Uptime</span><strong>{formatDuration(data.status.uptimeSeconds)}</strong></div>
        <div className="stat"><span>Port server</span><strong>{data.status.serverPort}</strong></div>
        <div className="stat"><span>Versi</span><strong>{data.version.version}</strong></div>
        <div className={`stat ${data.status.clockWarning ? "amber" : "teal"}`}><span>Jam perangkat</span><strong>{data.status.clockWarning ? "Perlu dicek" : "Normal"}</strong></div>
        <div className={`stat ${data.status.homeLauncher ? "teal" : "amber"}`}><span>Auto-start</span><strong>{data.status.homeLauncher ? "SMMS Home" : "Belum"}</strong></div>
      </div>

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
            <div><dt>Peringatan jam</dt><dd>{data.status.clockWarning ? "Aktif" : "Tidak ada"}</dd></div>
          </dl>
          <p className="muted small">
            Server berjalan di perangkat TV. Tidak ada data yang dikirim ke layanan eksternal selain
            permintaan sync EQuran.id bila diaktifkan.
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
