import { useEffect, useState, type FormEvent } from "react";
import { apiGet, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { DisplayConfig } from "../lib/types";
import { DISPLAY_SLIDES, SLIDE_LABEL } from "../lib/format";
import { Badge, Button, Card, ErrorState, Loading, Notice, PageHeader } from "../components/ui";

const DEFAULT_DURATIONS: Record<string, number> = {
  PRAYER: 30,
  OFFICERS: 15,
  FRIDAY: 15,
  ANNOUNCEMENTS: 20,
};

function normalize(configs: DisplayConfig[]): DisplayConfig[] {
  return DISPLAY_SLIDES.map((slide, index) => {
    const existing = configs.find((config) => config.slide === slide);
    return existing ?? { slide, durationSeconds: DEFAULT_DURATIONS[slide], enabled: true, order: index };
  }).sort((left, right) => left.order - right.order);
}

export function DisplayPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<DisplayConfig[]>(() => apiGet("/display/config"), []);
  const [configs, setConfigs] = useState<DisplayConfig[]>([]);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (data) setConfigs(normalize(data));
  }, [data]);

  function update(slide: string, patch: Partial<DisplayConfig>) {
    setConfigs((current) => current.map((config) => config.slide === slide ? { ...config, ...patch } : config));
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    try {
      const saved = await apiPut<DisplayConfig[]>("/display/config", { configs });
      setConfigs(normalize(saved));
      show("success", "Konfigurasi tampilan TV disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat konfigurasi tampilan..." />;
  if (error || !data) return <ErrorState message={error ?? "Konfigurasi tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Tampilan TV"
        description="Atur slide mana yang tampil, durasinya, dan urutannya. Perubahan berlaku pada rotasi berikutnya."
      />
      <Notice notice={notice} onClose={clear} />
      <form onSubmit={save} className="page-stack">
        <Card title="Rotasi slide" description="Slide tanpa data akan dilewati otomatis oleh TV.">
          <div className="display-configs">
            {configs.map((config) => (
              <article className={`display-config ${config.enabled ? "" : "disabled"}`.trim()} key={config.slide}>
                <div className="display-config-head">
                  <div>
                    <h3>{SLIDE_LABEL[config.slide] ?? config.slide}</h3>
                    <span className="muted small">{config.slide}</span>
                  </div>
                  <label className="switch">
                    <input
                      type="checkbox"
                      checked={config.enabled}
                      onChange={(event) => update(config.slide, { enabled: event.target.checked })}
                    />
                    <span>{config.enabled ? "Aktif" : "Nonaktif"}</span>
                  </label>
                </div>
                <div className="form-grid two">
                  <label className="field">
                    <span className="field-label">Durasi (detik)</span>
                    <input
                      className="input"
                      type="number"
                      min={5}
                      max={300}
                      value={config.durationSeconds}
                      onChange={(event) => update(config.slide, { durationSeconds: Number(event.target.value) })}
                    />
                  </label>
                  <label className="field">
                    <span className="field-label">Urutan</span>
                    <input
                      className="input"
                      type="number"
                      min={0}
                      max={20}
                      value={config.order}
                      onChange={(event) => update(config.slide, { order: Number(event.target.value) })}
                    />
                  </label>
                </div>
              </article>
            ))}
          </div>
          <div className="form-actions">
            <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan tampilan"}</Button>
            <Button variant="secondary" onClick={() => setConfigs(normalize([]))} disabled={busy}>Kembalikan default</Button>
          </div>
        </Card>

        <Card title="Catatan perilaku TV" description="Aturan yang sudah diterapkan di layar.">
          <ul className="check-list">
            <li>Slide priority azan/iqamah selalu mengalahkan rotasi biasa.</li>
            <li>Slide Petugas, Jumat, dan Pengumuman dilewati bila tidak ada data.</li>
            <li>Jadwal shalat selalu menjadi slide utama dan tidak dapat dimatikan.</li>
            <li>Countdown dihitung dari waktu absolut; perubahan jam memicu peringatan.</li>
          </ul>
          <div className="inline-group">
            <Badge tone="teal">4 slide</Badge>
            <Badge tone="neutral">Total durasi {configs.reduce((sum, item) => sum + (item.enabled ? item.durationSeconds : 0), 0)} detik</Badge>
          </div>
        </Card>
      </form>
    </div>
  );
}
