import { useEffect, useState, type FormEvent } from "react";
import { apiGet, apiPost, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type { BackupInfo, BackupList, RestoreResult, SystemStatus } from "../lib/types";
import { formatDateTime } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Notice, PageHeader, Pagination, Tabs } from "../components/ui";

type BackupTab = "backup" | "restore";

interface BackupData {
  backups: BackupList;
  status: SystemStatus;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function BackupPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<BackupData>(async () => {
    const [backups, status] = await Promise.all([
      apiGet<BackupList>("/backup/list"),
      apiGet<SystemStatus>("/system/status"),
    ]);
    return { backups, status };
  }, []);
  const [passphrase, setPassphrase] = useState("");
  const [restoreFile, setRestoreFile] = useState<File | null>(null);
  const [restorePassphrase, setRestorePassphrase] = useState("");
  const [confirmRestore, setConfirmRestore] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);
  const [tab, setTab] = useState<BackupTab>("backup");
  const backupPagination = usePagination(data?.backups.items ?? [], 10);

  async function createBackup(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("create");
    try {
      await apiPost<BackupInfo>("/backup", { passphrase: passphrase.trim() || null });
      show("success", "Backup berhasil dibuat. Unduh dari daftar di bawah.");
      setPassphrase("");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function restore(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!restoreFile) {
      show("error", "Pilih file backup terlebih dahulu.");
      return;
    }
    if (!confirmRestore) {
      show("error", "Centang konfirmasi sebelum memulihkan data.");
      return;
    }
    const form = new FormData();
    form.append("file", restoreFile, restoreFile.name);
    if (restorePassphrase.trim()) form.append("passphrase", restorePassphrase.trim());
    setBusy("restore");
    try {
      const result = await apiUploadForm<RestoreResult>("/backup/restore", form);
      show(
        "success",
        `Restore berhasil: ${result.tablesRestored} tabel, ${result.filesRestored} file. Semua sesi akan berakhir; halaman dimuat ulang.`,
      );
      window.setTimeout(() => window.location.reload(), 1600);
    } catch (cause) {
      show("error", errorMessage(cause));
      setBusy(null);
    }
  }

  useEffect(() => {
    if (!data) return;
    setPassphrase("");
  }, [data]);

  if (loading && !data) return <Loading label="Memuat data backup..." />;
  if (error || !data) return <ErrorState message={error ?? "Backup tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Backup & Restore"
        description="Simpan seluruh database, jadwal, petugas, pengaturan, dan background TV ke satu file."
      />
      <Notice notice={notice} onClose={clear} />

      <div className="stat-grid">
        <div className="stat teal"><span>Backup terakhir</span><strong>{formatDateTime(data.status.lastBackupAt)}</strong></div>
        <div className="stat"><span>Jumlah file</span><strong>{data.backups.items.length}</strong></div>
        <div className="stat"><span>Retensi</span><strong>10 file</strong></div>
        <div className={`stat ${data.status.databaseHealthy ? "teal" : "amber"}`}><span>Database</span><strong>{data.status.databaseHealthy ? "Sehat" : "Perlu cek"}</strong></div>
      </div>

      <Tabs<BackupTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "backup", label: "Backup & Daftar File", badge: data.backups.items.length },
          { id: "restore", label: "Restore & Panduan" },
        ]}
      />

      {tab === "backup" ? (
        <>
        <Card title="Buat backup" description="ZIP berisi database dan file background. Passphrase opsional untuk enkripsi AES-GCM.">
          <form className="stack" onSubmit={createBackup}>
            <Field label="Passphrase enkripsi" hint="Kosongkan untuk ZIP biasa. Simpan passphrase di tempat aman; tidak dapat dipulihkan.">
              <input className="input" type="password" value={passphrase} onChange={(event) => setPassphrase(event.target.value)} autoComplete="new-password" />
            </Field>
            <div className="form-actions">
              <Button type="submit" disabled={busy !== null}>{busy === "create" ? "Membuat..." : "Buat backup sekarang"}</Button>
            </div>
          </form>
          <p className="muted small">Backup lama otomatis dihapus bila lebih dari 10 file.</p>
        </Card>

      <Card title="Daftar backup" description="Unduh atau simpan file di luar perangkat.">
        {data.backups.items.length === 0 ? (
          <EmptyState title="Belum ada backup" description="Buat backup pertama setelah data masjid diisi." />
        ) : (
          <>
            <div className="table-scroll">
              <table className="data-table">
                <thead><tr><th>Nama</th><th>Dibuat</th><th>Ukuran</th><th>Status</th><th /></tr></thead>
                <tbody>
                  {backupPagination.pageItems.map((item) => (
                    <tr key={item.name}>
                      <td><strong className="mono">{item.name}</strong></td>
                      <td>{formatDateTime(item.createdAt)}</td>
                      <td>{formatBytes(item.sizeBytes)}</td>
                      <td><Badge tone={item.encrypted ? "blue" : "neutral"}>{item.encrypted ? "Terenkripsi" : "ZIP"}</Badge></td>
                      <td className="actions-cell">
                        <a className="button ghost small" href={`/api/v1/backup/download/${encodeURIComponent(item.name)}`}>Unduh</a>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={backupPagination.page}
              totalPages={backupPagination.totalPages}
              totalItems={backupPagination.totalItems}
              pageSize={backupPagination.pageSize}
              onPageChange={backupPagination.setPage}
              onPageSizeChange={backupPagination.setPageSize}
            />
          </>
        )}
        <p className="muted small">File backup berisi data masjid. Simpan di tempat aman dan jangan bagikan passphrase.</p>
      </Card>
        </>
      ) : null}

      {tab === "restore" ? (
        <div className="split-grid">
        <Card title="Restore" description="Mengganti seluruh data saat ini dengan isi backup.">
          <form className="stack" onSubmit={restore}>
            <Field label="File backup (.smmsbackup)">
              <input className="input file-input" type="file" accept=".smmsbackup,application/octet-stream,application/zip" onChange={(event) => setRestoreFile(event.target.files?.[0] ?? null)} />
            </Field>
            <Field label="Passphrase" hint="Isi hanya jika backup terenkripsi.">
              <input className="input" type="password" value={restorePassphrase} onChange={(event) => setRestorePassphrase(event.target.value)} autoComplete="off" />
            </Field>
            <label className="checkbox-row terms-check">
              <input type="checkbox" checked={confirmRestore} onChange={(event) => setConfirmRestore(event.target.checked)} />
              <span>Saya memahami data saat ini akan diganti. Sistem membuat safety backup sebelum restore.</span>
            </label>
            <div className="form-actions">
              <Button type="submit" variant="danger" disabled={busy !== null || !restoreFile || !confirmRestore}>
                {busy === "restore" ? "Memulihkan..." : "Restore backup"}
              </Button>
            </div>
          </form>
        </Card>

      <Card title="Yang perlu diketahui">
        <ul className="check-list">
          <li>Restore menghapus semua sesi dashboard; login ulang setelah proses selesai.</li>
          <li>Safety backup dibuat otomatis sebelum restore, sehingga data lama masih bisa dipulihkan.</li>
          <li>File background TV disertakan; jadwal, petugas, Jumat, pengumuman, dan audit ikut dipulihkan.</li>
          <li>Backup tidak dapat memulihkan data setelah perangkat dihapus total tanpa file backup di luar perangkat.</li>
        </ul>
      </Card>
        </div>
      ) : null}
    </div>
  );
}
