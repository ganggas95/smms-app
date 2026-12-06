import { useEffect, useMemo, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type { AuxiliaryTime, AuxiliaryTimeList, AuxiliaryVisibility, CsvImportResult, Prayer, PrayerList } from "../lib/types";
import {
  AUXILIARY_LABEL,
  AUXILIARY_TIMES,
  PRAYERS,
  PRAYER_LABEL,
  SOURCE_LABEL,
  currentMonth,
  daysOfMonth,
  formatShortDate,
  monthLabel,
  todayIso,
} from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Modal, Notice, PageHeader, Pagination, Tabs, Toolbar } from "../components/ui";

type PrayerTab = "mandatory" | "auxiliary";

interface Editor {
  date: string;
  prayer: string;
  item: Prayer | null;
  time: string;
  source: string;
  isApproved: boolean;
}

interface AuxiliaryEditor {
  date: string;
  timeName: string;
  item: AuxiliaryTime | null;
  time: string;
  source: string;
}

export function PrayersPage() {
  const [month, setMonth] = useState(currentMonth());
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<PrayerList>(
    () => apiGet(`/prayers/month?month=${month}`),
    [month],
  );
  const {
    data: auxiliaryData,
    reload: reloadAuxiliary,
  } = useAsyncData<AuxiliaryTimeList>(
    () => apiGet(`/auxiliary-times/month?month=${month}`),
    [month],
  );
  const {
    data: auxiliaryVisibility,
    reload: reloadVisibility,
  } = useAsyncData<AuxiliaryVisibility>(
    () => apiGet("/display/auxiliary-times"),
    [],
  );
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [importCsv, setImportCsv] = useState("");
  const [importFileName, setImportFileName] = useState("");
  const [importResult, setImportResult] = useState<CsvImportResult | null>(null);
  const [importBusy, setImportBusy] = useState(false);
  const [auxEditor, setAuxEditor] = useState<AuxiliaryEditor | null>(null);
  const [auxBusy, setAuxBusy] = useState(false);
  const [auxEnabled, setAuxEnabled] = useState<string[]>([]);
  const [tab, setTab] = useState<PrayerTab>("mandatory");

  const byKey = useMemo(() => {
    const map = new Map<string, Prayer>();
    data?.items.forEach((item) => map.set(`${item.date}:${item.prayer}`, item));
    return map;
  }, [data]);

  const days = useMemo(() => daysOfMonth(month), [month]);
  const prayerPagination = usePagination(days, 10);
  const auxPagination = usePagination(days, 10);
  const csvPagination = usePagination(importResult?.preview ?? [], 10);

  function jumpToToday() {
    const today = todayIso();
    const current = currentMonth();
    if (month !== current) {
      setMonth(current);
    }
    const currentDays = daysOfMonth(current);
    const index = currentDays.indexOf(today);
    if (index >= 0) {
      prayerPagination.setPage(Math.floor(index / prayerPagination.pageSize) + 1);
      auxPagination.setPage(Math.floor(index / auxPagination.pageSize) + 1);
    }
  }
  const filled = data?.items.length ?? 0;
  const expected = days.length * PRAYERS.length;
  const auxiliaryByKey = useMemo(() => {
    const map = new Map<string, AuxiliaryTime>();
    auxiliaryData?.items.forEach((item) => map.set(`${item.date}:${item.timeName}`, item));
    return map;
  }, [auxiliaryData]);

  useEffect(() => {
    if (auxiliaryVisibility) setAuxEnabled(auxiliaryVisibility.enabled);
  }, [auxiliaryVisibility]);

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

  function openAuxiliary(date: string, timeName: string, item: AuxiliaryTime | null) {
    setAuxEditor({
      date,
      timeName,
      item,
      time: item?.time ?? "",
      source: item?.source ?? "MANUAL",
    });
  }

  async function saveAuxiliary(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!auxEditor) return;
    if (!auxEditor.time) {
      show("error", "Waktu tambahan wajib diisi.");
      return;
    }
    setAuxBusy(true);
    try {
      const body = {
        date: auxEditor.date,
        timeName: auxEditor.timeName,
        time: auxEditor.time,
        source: auxEditor.source,
      };
      if (auxEditor.item) {
        await apiPut<AuxiliaryTime>(`/auxiliary-times/${auxEditor.item.id}`, body);
      } else {
        await apiPost<AuxiliaryTime>("/auxiliary-times", body);
      }
      show("success", `${AUXILIARY_LABEL[auxEditor.timeName] ?? auxEditor.timeName} tersimpan.`);
      setAuxEditor(null);
      reloadAuxiliary();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setAuxBusy(false);
    }
  }

  async function removeAuxiliary() {
    if (!auxEditor?.item) return;
    if (!window.confirm(`Hapus ${AUXILIARY_LABEL[auxEditor.timeName] ?? auxEditor.timeName} pada ${auxEditor.date}?`)) return;
    setAuxBusy(true);
    try {
      await apiDelete(`/auxiliary-times/${auxEditor.item.id}`);
      show("success", "Waktu tambahan dihapus.");
      setAuxEditor(null);
      reloadAuxiliary();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setAuxBusy(false);
    }
  }

  async function saveVisibility() {
    setAuxBusy(true);
    try {
      await apiPut<AuxiliaryVisibility>("/display/auxiliary-times", { enabled: auxEnabled });
      show("success", "Tampilan waktu tambahan disimpan.");
      reloadVisibility();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setAuxBusy(false);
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

      <Tabs<PrayerTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "mandatory", label: "Shalat Wajib", badge: `${filled}/${expected}` },
          { id: "auxiliary", label: "Waktu Tambahan", badge: auxEnabled.length > 0 ? `${auxEnabled.length} aktif` : undefined },
        ]}
      />

      {tab === "mandatory" ? (
      <Card>
        <Toolbar>
          <div className="inline-group">
            <Button variant="secondary" onClick={() => shiftMonth(-1)} aria-label="Bulan sebelumnya">←</Button>
            <input className="input month-input" type="month" value={month} onChange={(event) => setMonth(event.target.value)} />
            <Button variant="secondary" onClick={() => shiftMonth(1)} aria-label="Bulan berikutnya">→</Button>
            <Button variant="ghost" size="small" onClick={jumpToToday}>Hari ini</Button>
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
          <>
            <div className="table-scroll">
              <table className="data-table prayer-table">
                <thead>
                  <tr>
                    <th>Tanggal</th>
                    {PRAYERS.map((prayer) => <th key={prayer}>{PRAYER_LABEL[prayer]}</th>)}
                  </tr>
                </thead>
                <tbody>
                  {prayerPagination.pageItems.map((date) => (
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
            <Pagination
              page={prayerPagination.page}
              totalPages={prayerPagination.totalPages}
              totalItems={prayerPagination.totalItems}
              pageSize={prayerPagination.pageSize}
              onPageChange={prayerPagination.setPage}
              onPageSizeChange={prayerPagination.setPageSize}
              pageSizeOptions={[10, 15, 31]}
            />
          </>
        ) : null}
      </Card>
      ) : null}

      {tab === "auxiliary" ? (
      <Card
        title="Waktu Tambahan (opsional)"
        description="Imsak, Terbit, dan Dhuha hanya informasi. Tidak memengaruhi countdown, iqamah, atau audio shalat."
      >
        <Toolbar>
          <div className="inline-group">
            <Button variant="secondary" onClick={() => shiftMonth(-1)} aria-label="Bulan sebelumnya">←</Button>
            <input className="input month-input" type="month" value={month} onChange={(event) => setMonth(event.target.value)} />
            <Button variant="secondary" onClick={() => shiftMonth(1)} aria-label="Bulan berikutnya">→</Button>
            <Button variant="ghost" size="small" onClick={jumpToToday}>Hari ini</Button>
          </div>
          <div className="inline-group">
            {AUXILIARY_TIMES.map((name) => (
              <label className="checkbox-row" key={name} style={{ paddingTop: 0 }}>
                <input
                  type="checkbox"
                  checked={auxEnabled.includes(name)}
                  onChange={(event) => setAuxEnabled((current) => (
                    event.target.checked ? [...current, name] : current.filter((item) => item !== name)
                  ))}
                />
                <span>{AUXILIARY_LABEL[name]}</span>
              </label>
            ))}
            <Button variant="secondary" size="small" onClick={saveVisibility} disabled={auxBusy}>Simpan visibilitas</Button>
          </div>
        </Toolbar>
        <p className="muted small">
          Default nonaktif. Baris yang aktif tetapi belum punya waktu tidak akan ditampilkan di TV.
        </p>
        <div className="table-scroll">
          <table className="data-table prayer-table">
            <thead>
              <tr>
                <th>Tanggal</th>
                {AUXILIARY_TIMES.map((name) => <th key={name}>{AUXILIARY_LABEL[name]}</th>)}
              </tr>
            </thead>
            <tbody>
              {auxPagination.pageItems.map((date) => (
                <tr key={date} className={date === todayIso() ? "today-row" : ""}>
                  <th scope="row">
                    <span className="day-number">{Number(date.slice(-2))}</span>
                    <span className="day-name">{formatShortDate(date)}</span>
                  </th>
                  {AUXILIARY_TIMES.map((name) => {
                    const item = auxiliaryByKey.get(`${date}:${name}`);
                    return (
                      <td key={name}>
                        <button type="button" className={`slot ${item ? "filled" : "empty"}`} onClick={() => openAuxiliary(date, name, item ?? null)}>
                          {item ? <strong>{item.time}</strong> : <span aria-label={`Tambah ${name}`}>+</span>}
                        </button>
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <Pagination
          page={auxPagination.page}
          totalPages={auxPagination.totalPages}
          totalItems={auxPagination.totalItems}
          pageSize={auxPagination.pageSize}
          onPageChange={auxPagination.setPage}
          onPageSizeChange={auxPagination.setPageSize}
          pageSizeOptions={[10, 15, 31]}
        />
      </Card>
      ) : null}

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
                  <>
                    <div className="table-scroll csv-preview">
                      <table className="data-table">
                        <thead><tr><th>Baris</th><th>Tanggal</th><th>Shalat</th><th>Waktu</th></tr></thead>
                        <tbody>
                          {csvPagination.pageItems.map((row) => (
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
                    <Pagination
                      page={csvPagination.page}
                      totalPages={csvPagination.totalPages}
                      totalItems={csvPagination.totalItems}
                      pageSize={csvPagination.pageSize}
                      onPageChange={csvPagination.setPage}
                      onPageSizeChange={csvPagination.setPageSize}
                    />
                  </>
                ) : null}
              </div>
            ) : null}
          </div>
        </Modal>
      ) : null}

      {auxEditor ? (
        <Modal
          title={`${auxEditor.item ? "Ubah" : "Tambah"} ${AUXILIARY_LABEL[auxEditor.timeName] ?? auxEditor.timeName}`}
          onClose={() => setAuxEditor(null)}
        >
          <form className="stack" onSubmit={saveAuxiliary}>
            <Field label="Tanggal">
              <input className="input" value={auxEditor.date} disabled />
            </Field>
            <Field label="Waktu">
              <input className="input" type="time" value={auxEditor.time} onChange={(event) => setAuxEditor({ ...auxEditor, time: event.target.value })} autoFocus />
            </Field>
            <Field label="Sumber">
              <select className="input" value={auxEditor.source} onChange={(event) => setAuxEditor({ ...auxEditor, source: event.target.value })}>
                <option value="MANUAL">Manual</option>
                <option value="CSV">CSV</option>
              </select>
            </Field>
            <div className="form-actions">
              <Button type="submit" disabled={auxBusy}>{auxBusy ? "Menyimpan..." : "Simpan"}</Button>
              {auxEditor.item ? <Button variant="danger" onClick={removeAuxiliary} disabled={auxBusy}>Hapus</Button> : null}
              <Button variant="ghost" onClick={() => setAuxEditor(null)}>Batal</Button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  );
}
