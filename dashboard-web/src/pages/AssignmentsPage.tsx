import { useEffect, useState } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { Assignment, Officer } from "../lib/types";
import { PRAYERS, PRAYER_LABEL, formatDate, todayIso } from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Notice, PageHeader, Toolbar } from "../components/ui";
import { Link } from "../lib/router";

interface AssignmentRow {
  item: Assignment | null;
  imamId: string;
  muazinId: string;
  notes: string;
}

interface AssignmentData {
  assignments: Assignment[];
  officers: Officer[];
}

export function AssignmentsPage() {
  const [date, setDate] = useState(todayIso());
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<AssignmentData>(async () => {
    const [assignments, officers] = await Promise.all([
      apiGet<Assignment[]>(`/assignments?date=${date}`),
      apiGet<Officer[]>("/officers"),
    ]);
    return { assignments, officers };
  }, [date]);
  const [rows, setRows] = useState<Record<string, AssignmentRow>>({});
  const [busyPrayer, setBusyPrayer] = useState<string | null>(null);

  useEffect(() => {
    if (!data) return;
    const next: Record<string, AssignmentRow> = {};
    PRAYERS.forEach((prayer) => {
      const item = data.assignments.find((assignment) => assignment.prayer === prayer) ?? null;
      next[prayer] = {
        item,
        imamId: item?.imamId ?? "",
        muazinId: item?.muazinId ?? "",
        notes: item?.notes ?? "",
      };
    });
    setRows(next);
  }, [data]);

  const activeOfficers = (data?.officers ?? []).filter((officer) => officer.isActive);

  function update(prayer: string, patch: Partial<AssignmentRow>) {
    setRows((current) => ({
      ...current,
      [prayer]: { ...(current[prayer] ?? { item: null, imamId: "", muazinId: "", notes: "" }), ...patch },
    }));
  }

  async function save(prayer: string) {
    const row = rows[prayer];
    if (!row) return;
    setBusyPrayer(prayer);
    try {
      const body = {
        date,
        prayer,
        imamId: row.imamId || null,
        muazinId: row.muazinId || null,
        notes: row.notes.trim() || null,
      };
      if (row.item) {
        await apiPut<Assignment>(`/assignments/${row.item.id}`, body);
      } else {
        await apiPost<Assignment>("/assignments", body);
      }
      show("success", `Penugasan ${PRAYER_LABEL[prayer] ?? prayer} disimpan.`);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusyPrayer(null);
    }
  }

  async function remove(prayer: string) {
    const row = rows[prayer];
    if (!row?.item) return;
    if (!window.confirm(`Hapus penugasan ${PRAYER_LABEL[prayer] ?? prayer} pada ${date}?`)) return;
    setBusyPrayer(prayer);
    try {
      await apiDelete(`/assignments/${row.item.id}`);
      show("success", "Penugasan dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusyPrayer(null);
    }
  }

  if (loading && !data) return <Loading label="Memuat penugasan..." />;
  if (error || !data) return <ErrorState message={error ?? "Penugasan tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader title="Penugasan Petugas" description="Tentukan imam dan muazin untuk setiap waktu shalat." />
      <Notice notice={notice} onClose={clear} />
      <Card>
        <Toolbar>
          <Field label="Tanggal">
            <input className="input" type="date" value={date} onChange={(event) => setDate(event.target.value)} />
          </Field>
          <div className="inline-group">
            <Badge tone="neutral">{formatDate(date, { weekday: undefined })}</Badge>
            <Button variant="ghost" onClick={() => setDate(todayIso())}>Hari ini</Button>
            <Button variant="secondary" onClick={reload}>Segarkan</Button>
          </div>
        </Toolbar>

        {activeOfficers.length === 0 ? (
          <div className="state-box">
            <strong>Belum ada petugas aktif</strong>
            <p>Tambahkan petugas terlebih dahulu agar dapat ditugaskan.</p>
            <Link className="button secondary" to="/officers">Buka halaman petugas</Link>
          </div>
        ) : (
          <div className="table-scroll">
            <table className="data-table assignment-table">
              <thead><tr><th>Shalat</th><th>Imam</th><th>Muazin</th><th>Catatan</th><th /></tr></thead>
              <tbody>
                {PRAYERS.map((prayer) => {
                  const row = rows[prayer] ?? { item: null, imamId: "", muazinId: "", notes: "" };
                  return (
                    <tr key={prayer}>
                      <th scope="row">{PRAYER_LABEL[prayer]}</th>
                      <td>
                        <select className="input" value={row.imamId} onChange={(event) => update(prayer, { imamId: event.target.value })}>
                          <option value="">— Belum ditentukan —</option>
                          {activeOfficers.map((officer) => <option key={officer.id} value={officer.id}>{officer.name}</option>)}
                        </select>
                      </td>
                      <td>
                        <select className="input" value={row.muazinId} onChange={(event) => update(prayer, { muazinId: event.target.value })}>
                          <option value="">— Belum ditentukan —</option>
                          {activeOfficers.map((officer) => <option key={officer.id} value={officer.id}>{officer.name}</option>)}
                        </select>
                      </td>
                      <td><input className="input" value={row.notes} onChange={(event) => update(prayer, { notes: event.target.value })} placeholder="Opsional" /></td>
                      <td className="actions-cell">
                        <Button variant="secondary" size="small" onClick={() => save(prayer)} disabled={busyPrayer === prayer}>Simpan</Button>
                        {row.item ? <Button variant="ghost" size="small" onClick={() => remove(prayer)} disabled={busyPrayer === prayer}>Hapus</Button> : null}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
}
