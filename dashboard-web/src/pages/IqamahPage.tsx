import { useEffect, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { IqamahOverride, IqamahRule, IqamahRules } from "../lib/types";
import { PRAYERS, PRAYER_LABEL, formatDate, todayIso } from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Notice, PageHeader, Toolbar } from "../components/ui";

interface IqamahData {
  rules: IqamahRule[];
  overrides: IqamahOverride[];
}

export function IqamahPage() {
  const [date, setDate] = useState(todayIso());
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<IqamahData>(async () => {
    const [rulesResponse, overrides] = await Promise.all([
      apiGet<IqamahRules>("/iqamah-rules"),
      apiGet<IqamahOverride[]>(`/iqamah-overrides?date=${date}`),
    ]);
    return { rules: rulesResponse.rules, overrides };
  }, [date]);

  const [intervals, setIntervals] = useState<Record<string, number>>({});
  const [overridePrayer, setOverridePrayer] = useState("SUBUH");
  const [overrideMinutes, setOverrideMinutes] = useState(10);
  const [overrideNote, setOverrideNote] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!data) return;
    const next: Record<string, number> = {};
    PRAYERS.forEach((prayer) => {
      next[prayer] = data.rules.find((rule) => rule.prayer === prayer)?.intervalMinutes ?? 10;
    });
    setIntervals(next);
  }, [data]);

  async function saveRules(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    try {
      await apiPut<IqamahRules>("/iqamah-rules", {
        rules: PRAYERS.map((prayer) => ({ prayer, intervalMinutes: Number(intervals[prayer] ?? 0) })),
      });
      show("success", "Interval iqamah disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function addOverride(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!Number.isFinite(overrideMinutes) || overrideMinutes < 0) {
      show("error", "Interval override tidak valid.");
      return;
    }
    setBusy(true);
    try {
      await apiPost<IqamahOverride>("/iqamah-overrides", {
        date,
        prayer: overridePrayer,
        intervalMinutes: overrideMinutes,
        note: overrideNote.trim() || null,
      });
      show("success", "Override iqamah disimpan.");
      setOverrideNote("");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function removeOverride(item: IqamahOverride) {
    if (!window.confirm(`Hapus override ${PRAYER_LABEL[item.prayer] ?? item.prayer} pada ${item.date}?`)) return;
    setBusy(true);
    try {
      await apiDelete(`/iqamah-overrides/${item.id}`);
      show("success", "Override dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat pengaturan iqamah..." />;
  if (error || !data) return <ErrorState message={error ?? "Data iqamah tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader title="Iqamah" description="Atur interval default dan pengecualian pada tanggal tertentu." />
      <Notice notice={notice} onClose={clear} />

      <div className="split-grid">
        <Card title="Interval default" description="Jarak azan ke iqamah, dalam menit.">
          <form className="stack" onSubmit={saveRules}>
            <div className="iqamah-grid">
              {PRAYERS.map((prayer) => (
                <label className="field" key={prayer}>
                  <span className="field-label">{PRAYER_LABEL[prayer]}</span>
                  <input
                    className="input"
                    type="number"
                    min={0}
                    max={60}
                    value={intervals[prayer] ?? 10}
                    onChange={(event) => setIntervals({ ...intervals, [prayer]: Number(event.target.value) })}
                  />
                  <span className="field-hint">menit</span>
                </label>
              ))}
            </div>
            <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan interval"}</Button>
          </form>
        </Card>

        <Card title="Override tanggal" description="Berlaku hanya pada tanggal yang dipilih.">
          <Toolbar>
            <Field label="Tanggal">
              <input className="input" type="date" value={date} onChange={(event) => setDate(event.target.value)} />
            </Field>
            <Badge tone="neutral">{formatDate(date, { weekday: undefined })}</Badge>
          </Toolbar>
          <form className="stack" onSubmit={addOverride}>
            <div className="form-grid three">
              <Field label="Shalat">
                <select className="input" value={overridePrayer} onChange={(event) => setOverridePrayer(event.target.value)}>
                  {PRAYERS.map((prayer) => <option key={prayer} value={prayer}>{PRAYER_LABEL[prayer]}</option>)}
                </select>
              </Field>
              <Field label="Interval">
                <input className="input" type="number" min={0} max={60} value={overrideMinutes} onChange={(event) => setOverrideMinutes(Number(event.target.value))} />
              </Field>
              <Field label="Catatan">
                <input className="input" value={overrideNote} onChange={(event) => setOverrideNote(event.target.value)} placeholder="Opsional" />
              </Field>
            </div>
            <Button type="submit" variant="secondary" disabled={busy}>Tambah override</Button>
          </form>

          <div className="divider" />
          {data.overrides.length === 0 ? (
            <p className="muted">Tidak ada override pada tanggal ini.</p>
          ) : (
            <ul className="compact-list">
              {data.overrides.map((item) => (
                <li key={item.id}>
                  <div>
                    <strong>{PRAYER_LABEL[item.prayer] ?? item.prayer} · {item.intervalMinutes} menit</strong>
                    {item.note ? <span className="muted small">{item.note}</span> : null}
                  </div>
                  <Button variant="ghost" onClick={() => removeOverride(item)} disabled={busy}>Hapus</Button>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>
    </div>
  );
}
