import { useMemo, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { CsvImportResult, Prayer, PrayerList } from "../lib/types";
import {
  PRAYERS,
  PRAYER_LABEL,
  SOURCE_LABEL,
  currentMonth,
  daysOfMonth,
  formatShortDate,
  monthLabel,
  todayIso,
} from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Modal, Notice, PageHeader, Toolbar } from "../components/ui";

interface Editor {
  date: string;
  prayer: string;
  item: Prayer | null;
  time: string;
  source: string;
  isApproved: boolean;
}

export function PrayersPage() {
  const [month, setMonth] = useState(currentMonth());
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<PrayerList>(
    () => apiGet(`/prayers/month?month=${month}`),
    [month],
  );
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [importCsv, setImportCsv] = useState("");
  const [importFileName, setImportFileName] = useState("");
  const [importResult, setImportResult] = useState<CsvImportResult | null>(null);
  const [importBusy, setImportBusy] = useState(false);

  const byKey = useMemo(() => {
    const map = new Map<string, Prayer>();
    data?.items.forEach((item) => map.set(`${item.date}:${item.prayer}`, item));
    return map;
  }, [data]);

  const days = daysOfMonth(month);
  const filled = data?.items.length ?? 0;
  const expected = days.length * PRAYERS.length;

  function open(date: string, prayer: string, item: Prayer | null) {
    setEditor({
      date,
      prayer,
      item,
      time: item?.time ?? "",
      source: item?.source ?? "MANUAL",
      isApproved: item?.isApproved ?? true,
    });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.time) {
      show("error", "Waktu shalat wajib diisi.");
      return;
    }
    setBusy(true);
    try {
      const body = {
        date: editor.date,
        prayer: editor.prayer,
        time: editor.time,
        source: editor.source,
        isApproved: editor.isApproved,
      };
      if (editor.item) {
        await apiPut<Prayer>(`/prayers/${editor.item.id}`, body);
      } else {
        await apiPost<Prayer>("/prayers", body);
      }
      show("success", `Jadwal ${PRAYER_LABEL[editor.prayer] ?? editor.prayer} tersimpan.`);
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function remove() {
    if (!editor?.item) return;
    if (!window.confirm(`Hapus jadwal ${PRAYER_LABEL[editor.prayer] ?? editor.prayer} pada ${editor.date}?`)) return;
    setBusy(true);
    try {
      await apiDelete(`/prayers/${editor.item.id}`);
      show("success", "Jadwal dihapus.");
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function chooseCsvFile(file: File | null) {
    setImportResult(null);
    if (!file) {
      setImportCsv("");
      setImportFileName("");
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      show("error", "Ukuran CSV maksimal 2 MB.");
      return;
    }
    try {
      const text = await file.text();
      setImportCsv(text);
      setImportFileName(file.name);
    } catch {
      show("error", "File CSV tidak dapat dibaca.");
    }
  }

  async function importPrayers(dryRun: boolean) {
    if (!importCsv.trim()) {
      show("error", "Pilih file CSV atau tempel isi CSV terlebih dahulu.");
      return;
    }
    setImportBusy(true);
    try {
      const result = await apiPost<CsvImportResult>("/prayers/import", { csv: importCsv, dryRun });
      setImportResult(result);
      if (result.ok && !dryRun) {
        show("success", `${result.imported} jadwal diimpor.`);
        reload();
      }
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setImportBusy(false);
    }
  }

  function shiftMonth(delta: number) {
    const [year, monthNumber] = month.split("-").map(Number);
    const next = new Date(year, monthNumber - 1 + delta, 1);
    setMonth(`${next.getFullYear()}-${String(next.getMonth() + 1).padStart(2, "0")}`);
  }

  return (
    <div className="page-stack">
      <PageHeader
        title="Jadwal Shalat"
        description="Kelola lima waktu shalat per hari. Data sync dan manual dapat diedit, tetapi konflik di TV tetap memerlukan perhatian."
        actions={
          <>
            <a className="button secondary" href={`/api/v1/prayers/export.csv?month=${month}`}>Ekspor CSV</a>
            <Button onClick={() => { setImportOpen(true); setImportResult(null); setImportCsv(""); setImportFileName(""); }}>Impor CSV</Button>
            <Button variant="secondary" onClick={() => setMonth(currentMonth())}>Bulan ini</Button>
          </>
        }
      />
      <Notice notice={notice} onClose={clear} />

      <Card>
        <Toolbar>
          <div className="inline-group">
            <Button variant="secondary" onClick={() => shiftMonth(-1)} aria-label="Bulan sebelumnya">←</Button>
            <input className="input month-input" type="month" value={month} onChange={(event) => setMonth(event.target.value)} />
            <Button variant="secondary" onClick={() => shiftMonth(1)} aria-label="Bulan berikutnya">→</Button>
          </div>
          <div className="inline-group">
            <Badge tone={filled === expected ? "teal" : "amber"}>{filled} / {expected} slot terisi</Badge>
            <Button variant="ghost" onClick={reload}>Segarkan</Button>
          </div>
        </Toolbar>
        <p className="muted">
          {monthLabel(month)} · klik waktu untuk mengubah, atau tanda + untuk menambah.
        </p>

        {loading && !data ? <Loading /> : null}
        {error ? <ErrorState message={error} onRetry={reload} /> : null}
        {data ? (
          <div className="table-scroll">
            <table className="data-table prayer-table">
              <thead>
                <tr>
                  <th>Tanggal</th>
                  {PRAYERS.map((prayer) => <th key={prayer}>{PRAYER_LABEL[prayer]}</th>)}
                </tr>
              </thead>
              <tbody>
                {days.map((date) => (
                  <tr key={date} className={date === todayIso() ? "today-row" : ""}>
                    <th scope="row">
                      <span className="day-number">{Number(date.slice(-2))}</span>
                      <span className="day-name">{formatShortDate(date)}</span>
                    </th>
                    {PRAYERS.map((prayer) => {
                      const item = byKey.get(`${date}:${prayer}`);
                      return (
                        <td key={prayer}>
                          <button type="button" className={`slot ${item ? "filled" : "empty"}`} onClick={() => open(date, prayer, item ?? null)}>
                            {item ? (
                              <>
                                <strong>{item.time}</strong>
                                <span className={`slot-source ${item.source.toLowerCase()}`}>{SOURCE_LABEL[item.source] ?? item.source}</span>
                              </>
                            ) : (
                              <span aria-label={`Tambah ${prayer}`}>+</span>
                            )}
                          </button>
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </Card>

      {editor ? (
        <Modal
          title={`${editor.item ? "Ubah" : "Tambah"} ${PRAYER_LABEL[editor.prayer] ?? editor.prayer}`}
          onClose={() => setEditor(null)}
        >
          <form className="stack" onSubmit={save}>
            <Field label="Tanggal">
              <input className="input" value={editor.date} disabled />
            </Field>
            <Field label="Waktu shalat">
              <input className="input" type="time" value={editor.time} onChange={(event) => setEditor({ ...editor, time: event.target.value })} autoFocus />
            </Field>
            <div className="form-grid two">
              <Field label="Sumber">
                <select className="input" value={editor.source} onChange={(event) => setEditor({ ...editor, source: event.target.value })}>
                  <option value="MANUAL">Manual</option>
                  <option value="CSV">CSV</option>
                  {editor.source === "SYNC" ? <option value="SYNC">Sync EQuran</option> : null}
                </select>
              </Field>
              <label className="checkbox-row">
                <input type="checkbox" checked={editor.isApproved} onChange={(event) => setEditor({ ...editor, isApproved: event.target.checked })} />
                <span>Disetujui tampil di TV</span>
              </label>
            </div>
            {editor.item?.source === "SYNC" ? (
              <p className="muted small">Jadwal ini berasal dari sync. Perubahan akan disimpan sebagai sumber yang dipilih di atas.</p>
            ) : null}
            <div className="form-actions">
              <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan"}</Button>
              {editor.item ? <Button variant="danger" onClick={remove} disabled={busy}>Hapus</Button> : null}
              <Button variant="ghost" onClick={() => setEditor(null)}>Batal</Button>
            </div>
          </form>
        </Modal>
      ) : null}

      {importOpen ? (
        <Modal title="Impor jadwal CSV" onClose={() => setImportOpen(false)} wide>
          <div className="stack">
            <div className="notice info inline">
              Format: <span className="mono">prayer_date,prayer_name,prayer_time</span>. Maksimal 2 MB,
              1000 baris, tanggal YYYY-MM-DD, waktu HH:mm. Impor bersifat all-or-nothing dan
              mengganti baris dengan tanggal + shalat yang sama.
            </div>
            <Field label="File CSV">
              <input
                className="input file-input"
                type="file"
                accept=".csv,text/csv"
                onChange={(event) => void chooseCsvFile(event.target.files?.[0] ?? null)}
              />
              {importFileName ? <span className="field-hint">{importFileName}</span> : null}
            </Field>
            <div className="form-actions">
              <Button variant="secondary" onClick={() => importPrayers(true)} disabled={importBusy || !importCsv}>
                {importBusy ? "Memeriksa..." : "Periksa (dry-run)"}
              </Button>
              <Button onClick={() => importPrayers(false)} disabled={importBusy || !importResult?.ok || !importResult.dryRun}>
                Impor sekarang
              </Button>
              <Button variant="ghost" onClick={() => setImportOpen(false)}>Tutup</Button>
            </div>

            {importResult ? (
              <div className="csv-result">
                <div className="inline-group">
                  <Badge tone={importResult.ok ? "teal" : "amber"}>{importResult.ok ? "Valid" : "Ada masalah"}</Badge>
                  <span className="muted small">{importResult.preview.length} baris terbaca</span>
                  {importResult.imported > 0 ? <span className="muted small">{importResult.imported} diimpor</span> : null}
                </div>
                {importResult.issues.length > 0 ? (
                  <ul className="csv-issues">
                    {importResult.issues.map((issue) => (
                      <li key={`${issue.line}-${issue.message}`}>Baris {issue.line}: {issue.message}</li>
                    ))}
                  </ul>
                ) : null}
                {importResult.preview.length > 0 ? (
                  <div className="table-scroll csv-preview">
                    <table className="data-table">
                      <thead><tr><th>Baris</th><th>Tanggal</th><th>Shalat</th><th>Waktu</th></tr></thead>
                      <tbody>
                        {importResult.preview.slice(0, 20).map((row) => (
                          <tr key={`${row.line}-${row.date}-${row.prayer}`}>
                            <td>{row.line}</td>
                            <td>{row.date}</td>
                            <td>{PRAYER_LABEL[row.prayer] ?? row.prayer}</td>
                            <td>{row.time}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                ) : null}
              </div>
            ) : null}
          </div>
        </Modal>
      ) : null}
    </div>
  );
}
