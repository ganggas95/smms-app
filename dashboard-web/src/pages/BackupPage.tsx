import { apiGet } from "../lib/api";
import { useAsyncData } from "../lib/hooks";
import type { SystemStatus } from "../lib/types";
import { formatDateTime } from "../lib/format";
import { Badge, Card, ErrorState, Loading, PageHeader } from "../components/ui";

export function BackupPage() {
  const { data, error, loading, reload } = useAsyncData<SystemStatus>(() => apiGet("/system/status"), []);

  if (loading && !data) return <Loading label="Memuat status backup..." />;
  if (error || !data) return <ErrorState message={error ?? "Status backup tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Backup & Restore"
        description="Fitur backup ZIP terenkripsi dijadwalkan pada Phase 5."
      />
      <div className="split-grid">
        <Card title="Status" description="Belum ada operasi backup pada Phase 4.">
          <dl className="kv">
            <div><dt>Backup terakhir</dt><dd>{formatDateTime(data.lastBackupAt)}</dd></div>
            <div><dt>Sync terakhir</dt><dd>{formatDateTime(data.lastSyncAt)}</dd></div>
            <div><dt>Database</dt><dd><Badge tone={data.databaseHealthy ? "teal" : "amber"}>{data.databaseHealthy ? "Sehat" : "Perlu cek"}</Badge></dd></div>
          </dl>
          <div className="notice warning inline">
            Tombol buat/unduh/pulihkan backup belum tersedia karena endpoint backup belum
            diimplementasikan. Halaman ini disiapkan agar navigasi Phase 4 lengkap dan tidak
            menampilkan aksi palsu.
          </div>
        </Card>
        <Card title="Rencana Phase 5">
          <ul className="check-list">
            <li>Backup ZIP berisi database, aset, dan manifest versi.</li>
            <li>Checksum dan enkripsi AES-GCM opsional via passphrase.</li>
            <li>Restore dengan validasi skema dan rollback bila gagal.</li>
            <li>Audit operasi backup/restore tanpa menyimpan secret.</li>
            <li>Unduhan dari dashboard dan pemulihan via TV/API.</li>
          </ul>
        </Card>
      </div>
    </div>
  );
}
