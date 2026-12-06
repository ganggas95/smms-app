import { useEffect, useState, type FormEvent } from "react";
import { apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type {
  SyncApplyResult,
  SyncCandidate,
  SyncConfig,
  SyncFetchResult,
  SyncPreview,
  SyncStatus,
} from "../lib/types";
import { AUXILIARY_LABEL, PRAYER_LABEL, formatDateTime } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Notice, PageHeader, Pagination, Tabs, Toolbar } from "../components/ui";

type SyncTab = "candidates" | "config";

interface SyncData {
  status: SyncStatus;
  config: SyncConfig;
  provinces: string[];
}

interface SyncForm {
  provider: string;
  province: string;
  kabkota: string;
  autoSync: boolean;
  autoApproveNew: boolean;
  acceptSource: boolean;
}

const EMPTY_FORM: SyncForm = {
  provider: "NONE",
  province: "",
  kabkota: "",
  autoSync: false,
  autoApproveNew: false,
  acceptSource: false,
};

export function SyncPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<SyncData>(async () => {
    const [status, config, provinces] = await Promise.all([
      apiGet<SyncStatus>("/sync/status"),
      apiGet<SyncConfig>("/sync/config"),
      apiGet<{ items: string[] }>("/sync/equran/provinces").catch(() => ({ items: [] })),
    ]);
    return {
      status,
      config,
      provinces: [...new Set([...provinces.items, config.province].filter((item): item is string => Boolean(item)))],
    };
  }, []);

  const [form, setForm] = useState<SyncForm>(EMPTY_FORM);
  const [cities, setCities] = useState<string[]>([]);
  const [citiesLoading, setCitiesLoading] = useState(false);
  const [preview, setPreview] = useState<SyncCandidate[]>([]);
  const [selected, setSelected] = useState<Set<string>>(new Set());
  const [monthsAhead, setMonthsAhead] = useState(1);
  const [forceRefresh, setForceRefresh] = useState(false);
  const [confirmConflicts, setConfirmConflicts] = useState(false);
  const [lastFetch, setLastFetch] = useState<SyncFetchResult | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [tab, setTab] = useState<SyncTab>("candidates");
  const [kindFilter, setKindFilter] = useState<string>("");
  const filteredPreview = preview.filter((item) => !kindFilter || item.kind === kindFilter);
  const previewPagination = usePagination(filteredPreview, 15);

  useEffect(() => {
    if (!data) return;
    setForm({
      provider: data.config.provider,
      province: data.config.province ?? "",
      kabkota: data.config.kabkota ?? "",
      autoSync: data.config.autoSync,
      autoApproveNew: data.config.autoApproveNew,
      acceptSource: data.config.termsAcceptedAt != null,
    });
    if (data.config.province) {
      void loadCities(data.config.province, data.config.kabkota ?? "");
    }
    if (data.config.provider === "EQURAN") {
      void loadPreview();
    } else {
      setPreview([]);
      setSelected(new Set());
    }
  }, [data]);

  async function loadCities(province: string, preferredCity = "") {
    if (!province) {
      setCities([]);
      return;
    }
    setCitiesLoading(true);
    try {
      const response = await apiPost<{ items: string[] }>("/sync/equran/kabkota", { province });
      setCities(response.items);
      if (preferredCity && response.items.includes(preferredCity)) {
        setForm((current) => ({ ...current, kabkota: preferredCity }));
      }
    } catch (cause) {
      setCities([]);
      show("error", errorMessage(cause));
    } finally {
      setCitiesLoading(false);
    }
  }

  function changeProvince(province: string) {
    setForm((current) => ({ ...current, province, kabkota: "" }));
    setCities([]);
    if (province) void loadCities(province);
  }

  async function saveConfig(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (form.provider === "EQURAN") {
      if (!form.province || !form.kabkota) {
        show("error", "Pilih provinsi dan kabupaten/kota terlebih dahulu.");
        return;
      }
      if (!form.acceptSource) {
        show("error", "Setujui sumber data EQuran.id sebelum mengaktifkan sync.");
        return;
      }
    }
    setBusy("config");
    try {
      await apiPut<SyncConfig>("/sync/config", {
        provider: form.provider,
        province: form.provider === "EQURAN" ? form.province : null,
        kabkota: form.provider === "EQURAN" ? form.kabkota : null,
        autoSync: form.provider === "EQURAN" ? form.autoSync : false,
        autoApproveNew: form.provider === "EQURAN" ? form.autoApproveNew : false,
        acceptSource: form.provider === "EQURAN" ? form.acceptSource : false,
      });
      show("success", "Konfigurasi sinkronisasi disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function fetchSchedules() {
    setBusy("fetch");
    try {
      const result = await apiPost<SyncFetchResult>("/sync/schedules", {
        monthsAhead,
        forceRefresh,
      });
      setLastFetch(result);
      show(
        "success",
        `Fetch selesai: ${result.newCount} baru, ${result.updateCount} update, ${result.conflictCount} konflik, ${result.usedCacheCount} dari cache.`,
      );
      reload();
      await loadPreview();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function loadPreview() {
    try {
      const response = await apiGet<SyncPreview>("/sync/preview");
      setPreview(response.items);
      setSelected(new Set());
    } catch (cause) {
      show("error", errorMessage(cause));
    }
  }

  async function applySelected(action: "approve" | "reject") {
    const ids = [...selected];
    if (ids.length === 0) {
      show("error", "Pilih minimal satu kandidat.");
      return;
    }
    if (action === "approve" && preview.some((item) => selected.has(item.id) && item.kind === "CONFLICT") && !confirmConflicts) {
      show("error", "Centang konfirmasi konflik sebelum menyetujui baris CONFLICT.");
      return;
    }
    setBusy(action);
    try {
      if (action === "approve") {
        const result = await apiPost<SyncApplyResult>("/sync/approve", {
          candidateIds: ids,
          confirmConflicts,
        });
        show("success", `${result.applied} kandidat diterapkan. Sisa pending: ${result.pending}.`);
      } else {
        await apiPost<SyncApplyResult>("/sync/reject", { candidateIds: ids });
        show("success", `${ids.length} kandidat ditolak.`);
      }
      await loadPreview();
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  function toggle(id: string) {
    setSelected((current) => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  function toggleAll() {
    if (selected.size === preview.length) {
      setSelected(new Set());
    } else {
      setSelected(new Set(preview.map((item) => item.id)));
    }
  }

  if (loading && !data) return <Loading label="Memuat status sinkronisasi..." />;
  if (error || !data) return <ErrorState message={error ?? "Sinkronisasi tidak tersedia."} onRetry={reload} />;

  const enabled = data.status.provider === "EQURAN";
  const selectedHasConflict = preview.some((item) => selected.has(item.id) && item.kind === "CONFLICT");

  return (
    <div className="page-stack">
      <PageHeader
        title="Sinkronisasi EQuran.id"
        description="Tarik jadwal dari EQuran.id sebagai kandidat, tinjau perbedaannya, lalu setujui. Data manual tetap prioritas."
      />
      <Notice notice={notice} onClose={clear} />

      {data.status.error ? <div className="notice error">{data.status.error}</div> : null}

      <div className="stat-grid">
        <div className={`stat ${enabled ? "teal" : "neutral"}`}><span>Provider</span><strong>{enabled ? "EQuran.id" : "Nonaktif"}</strong></div>
        <div className="stat"><span>Status</span><strong>{data.status.status}</strong></div>
        <div className="stat"><span>Lokasi</span><strong>{data.status.location ? data.status.location.kabkota : "—"}</strong></div>
        <div className={`stat ${data.status.pendingCount > 0 ? "amber" : "teal"}`}><span>Pending</span><strong>{data.status.pendingCount}</strong></div>
      </div>

      <Tabs<SyncTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "candidates", label: "Tarik & Preview Kandidat", badge: preview.length || undefined },
          { id: "config", label: "Status & Konfigurasi", badge: enabled ? "Aktif" : "Nonaktif" },
        ]}
      />

      {tab === "config" ? (
      <div className="split-grid">
        <Card
          title="Status & sumber data"
          description={data.status.attribution}
          actions={<Button variant="secondary" onClick={reload}>Segarkan</Button>}
        >
          <dl className="kv">
            <div><dt>Timezone masjid</dt><dd>{data.status.mosqueTimezone ?? "—"}</dd></div>
            <div><dt>Timezone kota</dt><dd>{data.status.location?.timezone ?? "—"}</dd></div>
            <div><dt>Kecocokan zona</dt><dd><Badge tone={data.status.timezoneMatches ? "teal" : "amber"}>{data.status.timezoneMatches ? "Cocok" : "Tidak cocok"}</Badge></dd></div>
            <div><dt>Auto sync</dt><dd>{data.status.autoSync ? "Aktif" : "Nonaktif"}</dd></div>
            <div><dt>Auto-approve baris baru</dt><dd>{data.status.autoApproveNew ? "Aktif" : "Nonaktif"}</dd></div>
            <div><dt>Terakhir sukses</dt><dd>{formatDateTime(data.status.lastSuccessAt)}</dd></div>
            <div><dt>Terakhir mencoba</dt><dd>{formatDateTime(data.status.lastAttemptAt)}</dd></div>
          </dl>
          <div className="notice info inline">
            Data EQuran.id berasal dari Bimas Islam Kemenag, bukan API resmi/SIHAT. Jadwal adalah
            “as-is”; tinjau sebelum disetujui. Cache 30 hari dan maksimal 3 bulan per fetch.
          </div>
        </Card>

        <Card title="Konfigurasi" description="Pilih lokasi dan perilaku sync.">
          <form className="stack" onSubmit={saveConfig}>
            <Field label="Provider">
              <select
                className="input"
                value={form.provider}
                onChange={(event) => setForm({ ...form, provider: event.target.value })}
              >
                <option value="NONE">Nonaktif (manual/CSV saja)</option>
                <option value="EQURAN">EQuran.id</option>
              </select>
            </Field>

            {form.provider === "EQURAN" ? (
              <>
                <Field label="Provinsi">
                  <select className="input" value={form.province} onChange={(event) => changeProvince(event.target.value)}>
                    <option value="">— Pilih provinsi —</option>
                    {data.provinces.map((province) => <option key={province} value={province}>{province}</option>)}
                  </select>
                </Field>
                <Field label="Kabupaten/Kota" hint={citiesLoading ? "Memuat kota..." : "Daftar mengikuti API EQuran."}>
                  <select
                    className="input"
                    value={form.kabkota}
                    onChange={(event) => setForm({ ...form, kabkota: event.target.value })}
                    disabled={!form.province || citiesLoading}
                  >
                    <option value="">— Pilih kabupaten/kota —</option>
                    {cities.map((city) => <option key={city} value={city}>{city}</option>)}
                  </select>
                </Field>
                <label className="checkbox-row">
                  <input type="checkbox" checked={form.autoSync} onChange={(event) => setForm({ ...form, autoSync: event.target.checked })} />
                  <span>Auto sync harian (WorkManager)</span>
                </label>
                <label className="checkbox-row">
                  <input type="checkbox" checked={form.autoApproveNew} onChange={(event) => setForm({ ...form, autoApproveNew: event.target.checked })} />
                  <span>Setujui otomatis baris baru (konflik tetap manual)</span>
                </label>
                <label className="checkbox-row terms-check">
                  <input type="checkbox" checked={form.acceptSource} onChange={(event) => setForm({ ...form, acceptSource: event.target.checked })} />
                  <span>Saya menyetujui penggunaan data EQuran.id/Bimas Islam Kemenag dan akan menampilkan atribusinya.</span>
                </label>
              </>
            ) : (
              <p className="muted">Dengan provider nonaktif, jadwal hanya dapat diisi manual atau CSV.</p>
            )}

            <div className="form-actions">
              <Button type="submit" disabled={busy === "config"}>{busy === "config" ? "Menyimpan..." : "Simpan konfigurasi"}</Button>
            </div>
          </form>
        </Card>
      </div>
      ) : null}

      {tab === "candidates" ? (
        <>
      <Card
        title="Tarik jadwal"
        description="Hasil fetch masuk sebagai kandidat; belum mengubah jadwal TV."
        actions={<Badge tone={data.status.timezoneMatches ? "teal" : "amber"}>{data.status.timezoneMatches ? "Zona cocok" : "Zona belum cocok"}</Badge>}
      >
        <Toolbar>
          <label className="field inline-field">
            <span className="field-label">Bulan ke depan</span>
            <select className="input" value={monthsAhead} onChange={(event) => setMonthsAhead(Number(event.target.value))}>
              <option value={0}>Bulan ini saja</option>
              <option value={1}>Bulan ini + berikutnya</option>
              <option value={2}>Tiga bulan</option>
            </select>
          </label>
          <label className="checkbox-row">
            <input type="checkbox" checked={forceRefresh} onChange={(event) => setForceRefresh(event.target.checked)} />
            <span>Abaikan cache (force refresh)</span>
          </label>
          <Button onClick={fetchSchedules} disabled={!enabled || busy === "fetch"}>
            {busy === "fetch" ? "Mengambil..." : "Tarik jadwal"}
          </Button>
        </Toolbar>
        {lastFetch ? (
          <div className="fetch-summary">
            <span><strong>{lastFetch.newCount}</strong> baru</span>
            <span><strong>{lastFetch.updateCount}</strong> update</span>
            <span><strong>{lastFetch.conflictCount}</strong> konflik</span>
            <span><strong>{lastFetch.usedCacheCount}</strong> cache</span>
            <span className="muted small">{lastFetch.months.join(", ")}</span>
          </div>
        ) : null}
        {!enabled ? <p className="muted">Aktifkan provider EQuran.id terlebih dahulu.</p> : null}
      </Card>

      <Card
        title="Preview kandidat"
        description={`${filteredPreview.length} dari ${preview.length} kandidat menunggu keputusan.`}
        actions={
          <div className="inline-group">
            <select
              className="input"
              value={kindFilter}
              onChange={(event) => {
                setKindFilter(event.target.value);
                previewPagination.setPage(1);
              }}
              aria-label="Filter jenis kandidat"
            >
              <option value="">Semua jenis</option>
              <option value="NEW">NEW</option>
              <option value="UPDATE">UPDATE</option>
              <option value="CONFLICT">CONFLICT</option>
            </select>
            <Button variant="secondary" onClick={loadPreview} disabled={!enabled}>Muat preview</Button>
            <Button variant="ghost" onClick={toggleAll} disabled={preview.length === 0}>
              {selected.size === preview.length && preview.length > 0 ? "Batal pilih" : "Pilih semua"}
            </Button>
          </div>
        }
      >
        {filteredPreview.length === 0 ? (
          <EmptyState title="Tidak ada kandidat" description="Tarik jadwal untuk membuat kandidat, atau semua sudah diputuskan." />
        ) : (
          <>
            <div className="table-scroll">
              <table className="data-table">
                <thead>
                  <tr>
                    <th><input type="checkbox" checked={selected.size === preview.length && preview.length > 0} onChange={toggleAll} aria-label="Pilih semua" /></th>
                    <th>Tanggal</th>
                    <th>Shalat</th>
                    <th>Lama</th>
                    <th>Baru</th>
                    <th>Jenis</th>
                  </tr>
                </thead>
                <tbody>
                  {previewPagination.pageItems.map((item) => (
                    <tr key={item.id} className={item.kind === "CONFLICT" ? "conflict-row" : ""}>
                      <td><input type="checkbox" checked={selected.has(item.id)} onChange={() => toggle(item.id)} aria-label={`Pilih ${item.id}`} /></td>
                      <td>{item.date}</td>
                      <td>{PRAYER_LABEL[item.prayer] ?? AUXILIARY_LABEL[item.prayer] ?? item.prayer}</td>
                      <td>{item.oldTime ? `${item.oldTime}${item.oldSource ? ` · ${item.oldSource}` : ""}` : "—"}</td>
                      <td><strong>{item.newTime}</strong></td>
                      <td><Badge tone={item.kind === "CONFLICT" ? "amber" : item.kind === "UPDATE" ? "blue" : "teal"}>{item.kind}</Badge></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={previewPagination.page}
              totalPages={previewPagination.totalPages}
              totalItems={previewPagination.totalItems}
              pageSize={previewPagination.pageSize}
              onPageChange={previewPagination.setPage}
              onPageSizeChange={previewPagination.setPageSize}
              pageSizeOptions={[15, 30, 50, 100]}
            />
            <div className="sync-actions">
              <label className="checkbox-row">
                <input type="checkbox" checked={confirmConflicts} onChange={(event) => setConfirmConflicts(event.target.checked)} />
                <span>Konfirmasi akan menimpa jadwal manual/CSV pada baris CONFLICT</span>
              </label>
              {selectedHasConflict ? <Badge tone="amber">{selected.size} dipilih · ada konflik</Badge> : null}
              <Button onClick={() => applySelected("approve")} disabled={busy !== null || selected.size === 0}>
                {busy === "approve" ? "Menerapkan..." : `Setujui ${selected.size} kandidat`}
              </Button>
              <Button variant="danger" onClick={() => applySelected("reject")} disabled={busy !== null || selected.size === 0}>
                {busy === "reject" ? "Menolak..." : "Tolak terpilih"}
              </Button>
            </div>
          </>
        )}
      </Card>
        </>
      ) : null}
    </div>
  );
}
