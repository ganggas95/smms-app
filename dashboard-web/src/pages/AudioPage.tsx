import { useEffect, useRef, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type {
  AudioEvent,
  AudioEvents,
  AudioMarker,
  AudioMarkers,
  AudioPreviewState,
  AudioPriorityEvent,
  AudioPriorityEvents,
  MediaAsset,
  MediaAssetList,
} from "../lib/types";
import { PRAYERS, PRAYER_LABEL, formatDateTime } from "../lib/format";
import { AudioMultiSelect } from "../components/AudioMultiSelect";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Notice, PageHeader, Pagination, Tabs } from "../components/ui";

type AudioTab = "pre-prayer" | "markers" | "library";

const CATEGORIES = [
  { value: "QURAN", label: "Qur'an" },
  { value: "TILAWAH", label: "Tilawah" },
  { value: "TARHIM", label: "Tarhim" },
  { value: "SHOLAWAT", label: "Sholawat" },
  { value: "ADZAN", label: "Azan" },
  { value: "IQAMAH", label: "Iqamah" },
  { value: "IMSAK", label: "Imsak" },
];

const AZAN_SLOTS = [
  { slot: "AZAN_SUBUH", label: "Subuh" },
  { slot: "AZAN_ZUHUR", label: "Zuhur" },
  { slot: "AZAN_ASAR", label: "Asar" },
  { slot: "AZAN_MAGRIB", label: "Magrib" },
  { slot: "AZAN_ISYA", label: "Isya" },
];

const EMPTY_MARKERS: AudioMarker[] = [
  ...AZAN_SLOTS.map((item) => ({ slot: item.slot, assetId: null, enabled: false })),
  { slot: "IQAMAH", assetId: null, enabled: false },
];

const EMPTY_EVENTS: AudioEvent[] = PRAYERS.map((prayer) => ({
  prayer,
  assetId: null,
  assetIds: [],
  leadMinutes: 15,
  loop: false,
  enabled: false,
}));

interface PriorityConfig {
  enabled: boolean;
  assetIds: string[];
  leadMinutes: number;
  loop: boolean;
}

const DEFAULT_PRIORITY_CONFIG: PriorityConfig = {
  enabled: false,
  assetIds: [],
  leadMinutes: 15,
  loop: true,
};

function eventAssetIds(event: AudioEvent): string[] {
  if (event.assetIds && event.assetIds.length > 0) return event.assetIds;
  return event.assetId ? [event.assetId] : [];
}

function sameIds(left: string[], right: string[]): boolean {
  if (left.length !== right.length) return false;
  const a = [...left].sort();
  const b = [...right].sort();
  return a.every((value, index) => value === b[index]);
}

function derivePriorityConfig(events: AudioPriorityEvent[]): PriorityConfig {
  const withAsset = events.filter((event) => eventAssetIds(event).length > 0);
  const picked = withAsset.find((event) => event.enabled) ?? withAsset[0] ?? events[0];
  if (!picked) return DEFAULT_PRIORITY_CONFIG;
  const assetIds = eventAssetIds(picked);
  return {
    enabled: picked.enabled && assetIds.length > 0,
    assetIds,
    leadMinutes: picked.leadMinutes,
    loop: picked.loop,
  };
}

function hasMixedPriorityConfig(events: AudioPriorityEvent[], config: PriorityConfig): boolean {
  if (events.length < 2) return false;
  return events.some((event) =>
    event.enabled !== config.enabled ||
    !sameIds(eventAssetIds(event), config.assetIds) ||
    event.leadMinutes !== config.leadMinutes ||
    event.loop !== config.loop
  );
}

interface AudioData {
  assets: MediaAsset[];
  events: AudioEvent[];
  priorityEvents: AudioPriorityEvent[];
  markers: AudioMarker[];
}

export function AudioPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<AudioData>(async () => {
    const [assets, events, priorityEvents, markers] = await Promise.all([
      apiGet<MediaAssetList>("/media/assets?kind=AUDIO"),
      apiGet<AudioEvents>("/audio-events"),
      apiGet<AudioPriorityEvents>("/audio-priority-events"),
      apiGet<AudioMarkers>("/audio-markers"),
    ]);
    return {
      assets: assets.items,
      events: events.events,
      priorityEvents: priorityEvents.events,
      markers: markers.markers,
    };
  }, []);
  const [events, setEvents] = useState<AudioEvent[]>(EMPTY_EVENTS);
  const [priorityConfig, setPriorityConfig] = useState<PriorityConfig>(DEFAULT_PRIORITY_CONFIG);
  const [priorityMixed, setPriorityMixed] = useState(false);
  const [markers, setMarkers] = useState<AudioMarker[]>(EMPTY_MARKERS);
  const [file, setFile] = useState<File | null>(null);
  const [title, setTitle] = useState("");
  const [category, setCategory] = useState("QURAN");
  const [busy, setBusy] = useState<string | null>(null);
  const [tab, setTab] = useState<AudioTab>("pre-prayer");
  const assetPagination = usePagination(data?.assets ?? [], 10);
  const [tvTargets, setTvTargets] = useState<Record<string, boolean>>({});
  const [browserAssetId, setBrowserAssetId] = useState<string | null>(null);
  const [tvPreview, setTvPreview] = useState<AudioPreviewState | null>(null);
  const [previewBusy, setPreviewBusy] = useState<string | null>(null);
  const browserAudioRef = useRef<HTMLAudioElement | null>(null);

  useEffect(() => {
    if (!data) return;
    setEvents(PRAYERS.map((prayer) => {
      const found = data.events.find((event) => event.prayer === prayer);
      if (found) return { ...found, assetIds: eventAssetIds(found) };
      return { prayer, assetId: null, assetIds: [], leadMinutes: 15, loop: false, enabled: false };
    }));
    const config = derivePriorityConfig(data.priorityEvents);
    setPriorityConfig(config);
    setPriorityMixed(hasMixedPriorityConfig(data.priorityEvents, config));
    setMarkers(EMPTY_MARKERS.map((marker) => data.markers.find((item) => item.slot === marker.slot) ?? marker));
  }, [data]);

  function update(prayer: string, patch: Partial<AudioEvent>) {
    setEvents((current) => current.map((event) => event.prayer === prayer ? { ...event, ...patch } : event));
  }

  function updateMarker(slot: string, patch: Partial<AudioMarker>) {
    setMarkers((current) => current.map((marker) => marker.slot === slot ? { ...marker, ...patch } : marker));
  }

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!file) {
      show("error", "Pilih file audio terlebih dahulu.");
      return;
    }
    if (!title.trim()) {
      show("error", "Judul audio wajib diisi.");
      return;
    }
    const form = new FormData();
    form.append("file", file, file.name);
    form.append("kind", "AUDIO");
    form.append("category", category);
    form.append("title", title.trim());
    setBusy("upload");
    try {
      await apiUploadForm<MediaAsset>("/media/assets", form);
      show("success", "Audio berhasil diunggah.");
      setFile(null);
      setTitle("");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function saveEvents() {
    const missing = events.find((event) => event.enabled && eventAssetIds(event).length === 0);
    if (missing) {
      show("error", `Pilih minimal satu audio untuk ${PRAYER_LABEL[missing.prayer] ?? missing.prayer}.`);
      return;
    }
    setBusy("events");
    try {
      const payload = events.map((event) => {
        const assetIds = eventAssetIds(event);
        return { ...event, assetIds, assetId: assetIds[0] ?? null };
      });
      await apiPut<AudioEvents>("/audio-events", { events: payload });
      show("success", "Jadwal audio sebelum shalat disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function savePriority() {
    if (priorityConfig.enabled && priorityConfig.assetIds.length === 0) {
      show("error", "Pilih audio prioritas atau nonaktifkan mode prioritas.");
      return;
    }
    setBusy("priority");
    try {
      const events = PRAYERS.map((prayer) => ({
        prayer,
        enabled: priorityConfig.enabled,
        assetIds: priorityConfig.assetIds,
        assetId: priorityConfig.assetIds[0] ?? null,
        leadMinutes: priorityConfig.leadMinutes,
        loop: priorityConfig.loop,
      }));
      await apiPut<AudioPriorityEvents>("/audio-priority-events", { events });
      show("success", "Audio prioritas global disimpan untuk semua shalat.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function saveMarkers() {
    if (markers.some((marker) => marker.enabled && !marker.assetId)) {
      show("error", "Pilih audio untuk setiap penanda yang aktif.");
      return;
    }
    setBusy("markers");
    try {
      await apiPut<AudioMarkers>("/audio-markers", { markers });
      show("success", "Audio penanda disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeAsset(asset: MediaAsset) {
    if (!window.confirm(`Hapus audio "${asset.title}"?`)) return;
    setBusy(asset.id);
    try {
      await apiDelete(`/media/assets/${asset.id}`);
      show("success", "Audio dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  useEffect(() => {
    if (tab !== "library") return;
    let cancelled = false;
    async function refresh() {
      try {
        const next = await apiGet<AudioPreviewState>("/media/audio-preview");
        if (!cancelled) {
          setTvPreview(next.state === "PLAYING" ? next : null);
        }
      } catch {
        // Polling is best effort; an explicit action reports errors through the notice.
      }
    }
    void refresh();
    const timer = window.setInterval(refresh, 3000);
    return () => {
      cancelled = true;
      window.clearInterval(timer);
    };
  }, [tab]);

  useEffect(() => () => {
    browserAudioRef.current?.pause();
  }, []);

  function isTvActive(assetId: string): boolean {
    return tvPreview?.state === "PLAYING" && tvPreview.assetId === assetId;
  }

  function isBrowserActive(assetId: string): boolean {
    return browserAssetId === assetId;
  }

  function stopBrowserAudio() {
    const audio = browserAudioRef.current;
    if (audio) {
      audio.pause();
      audio.removeAttribute("src");
      audio.load();
    }
    setBrowserAssetId(null);
  }

  async function stopTvPreview(assetId?: string) {
    setPreviewBusy(assetId ?? tvPreview?.assetId ?? "tv");
    try {
      await apiDelete("/media/audio-preview");
      setTvPreview(null);
      show("success", "Pemutaran audio di TV dihentikan.");
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setPreviewBusy(null);
    }
  }

  async function playOnTv(asset: MediaAsset) {
    stopBrowserAudio();
    setPreviewBusy(asset.id);
    try {
      const next = await apiPost<AudioPreviewState>(`/media/assets/${asset.id}/play-on-tv`);
      setTvPreview(next.state === "PLAYING" ? next : null);
      show("success", `Memutar "${asset.title}" di TV.`);
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setPreviewBusy(null);
    }
  }

  async function playInBrowser(asset: MediaAsset) {
    if (tvPreview) {
      try {
        await apiDelete("/media/audio-preview");
        setTvPreview(null);
      } catch (cause) {
        show("error", errorMessage(cause));
        return;
      }
    }
    const audio = browserAudioRef.current;
    if (!audio) return;
    stopBrowserAudio();
    audio.src = `/api/v1/media/assets/${asset.id}/stream`;
    audio.load();
    try {
      await audio.play();
      setBrowserAssetId(asset.id);
    } catch {
      show("error", "Audio tidak dapat diputar di perangkat ini.");
    }
  }

  async function playAsset(asset: MediaAsset) {
    if (isTvActive(asset.id) || isBrowserActive(asset.id)) {
      if (isTvActive(asset.id)) {
        await stopTvPreview(asset.id);
      } else {
        stopBrowserAudio();
      }
      return;
    }
    if (tvTargets[asset.id]) {
      await playOnTv(asset);
    } else {
      await playInBrowser(asset);
    }
  }

  if (loading && !data) return <Loading label="Memuat audio..." />;
  if (error || !data) return <ErrorState message={error ?? "Audio tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Audio Sebelum Shalat"
        description="Atur audio utama dan audio prioritas. Audio prioritas langsung menggantikan audio utama saat waktunya tiba."
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<AudioTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "pre-prayer", label: "Audio Pra-Shalat", badge: events.filter((e) => e.enabled).length },
          { id: "markers", label: "Penanda Azan & Iqamah", badge: markers.filter((m) => m.enabled).length },
          { id: "library", label: "Daftar & Unggah Audio", badge: data.assets.length },
        ]}
      />

      {tab === "pre-prayer" ? (
        <>
        <Card title="Audio utama" description="Pilih satu atau beberapa audio per waktu shalat. Audio diputar acak dan berhenti tepat saat azan.">
          <div className="audio-event-list">
            {events.map((event) => (
              <div className="audio-event-row" key={event.prayer}>
                <div>
                  <strong>{PRAYER_LABEL[event.prayer]}</strong>
                  <label className="checkbox-row">
                    <input type="checkbox" checked={event.enabled} onChange={(input) => update(event.prayer, { enabled: input.target.checked })} />
                    <span>Aktif</span>
                  </label>
                </div>
                <AudioMultiSelect
                  assets={data.assets}
                  value={eventAssetIds(event)}
                  onChange={(assetIds) => update(event.prayer, { assetIds })}
                  title={`Audio ${PRAYER_LABEL[event.prayer] ?? event.prayer}`}
                />
                <label className="field inline-field">
                  <span className="field-label">Mulai</span>
                  <input className="input mini-input" type="number" min={1} max={60} value={event.leadMinutes} onChange={(input) => update(event.prayer, { leadMinutes: Number(input.target.value) })} />
                  <span className="muted small">menit sebelum azan</span>
                </label>
                <label className="checkbox-row">
                  <input type="checkbox" checked={event.loop} onChange={(input) => update(event.prayer, { loop: input.target.checked })} />
                  <span>Ulangi sampai azan</span>
                </label>
              </div>
            ))}
          </div>
          <div className="form-actions">
            <Button onClick={saveEvents} disabled={busy !== null}>{busy === "events" ? "Menyimpan..." : "Simpan aturan"}</Button>
          </div>
        </Card>

      <Card
        title="Audio prioritas"
        description="Satu atau beberapa audio untuk semua waktu shalat. Audio ini menggantikan audio utama saat window prioritas dimulai dan berhenti tepat saat azan."
      >
        <div className="stack">
          {priorityMixed ? (
            <div className="notice info inline">
              Konfigurasi prioritas lama berbeda per shalat. Menyimpan form ini akan menyamakan
              semuanya untuk Subuh, Zuhur, Asar, Magrib, dan Isya.
            </div>
          ) : null}
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={priorityConfig.enabled}
              onChange={(input) => setPriorityConfig({ ...priorityConfig, enabled: input.target.checked })}
            />
            <span>Aktifkan audio prioritas untuk semua shalat</span>
          </label>
          <div className="form-grid two">
            <Field label="Audio prioritas" hint="Berlaku untuk semua waktu shalat.">
              <AudioMultiSelect
                assets={data.assets}
                value={priorityConfig.assetIds}
                onChange={(assetIds) => setPriorityConfig({ ...priorityConfig, assetIds })}
                title="Audio prioritas"
              />
            </Field>
            <Field label="Mulai" hint="Menit sebelum azan, 1–60.">
              <input
                className="input"
                type="number"
                min={1}
                max={60}
                value={priorityConfig.leadMinutes}
                onChange={(input) => setPriorityConfig({ ...priorityConfig, leadMinutes: Number(input.target.value) })}
              />
            </Field>
          </div>
          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={priorityConfig.loop}
              onChange={(input) => setPriorityConfig({ ...priorityConfig, loop: input.target.checked })}
            />
            <span>Ulangi audio sampai azan</span>
          </label>
          <p className="muted small">
            Audio utama tetap diatur per shalat di atas. Audio prioritas ini dipakai untuk semua
            shalat ketika window-nya tiba; jika lebih dari satu, urutannya diacak dan berlanjut
            otomatis sampai azan.
          </p>
          <div className="form-actions">
            <Button onClick={savePriority} disabled={busy !== null}>
              {busy === "priority" ? "Menyimpan..." : "Simpan audio prioritas"}
            </Button>
            <Badge tone={priorityConfig.enabled ? "amber" : "neutral"}>
              {priorityConfig.enabled ? "AKTIF" : "NONAKTIF"}
            </Badge>
          </div>
        </div>
      </Card>
        </>
      ) : null}

      {tab === "markers" ? (
      <div className="split-grid">
        <Card
          title="Penanda azan"
          description="Satu audio khusus untuk setiap waktu shalat. Berbunyi tepat saat azan, menggantikan audio sebelum shalat."
        >
          <div className="audio-event-list">
            {AZAN_SLOTS.map((item) => {
              const marker = markers.find((row) => row.slot === item.slot) ?? {
                slot: item.slot,
                assetId: null,
                enabled: false,
              };
              return (
                <div className="audio-event-row" key={item.slot}>
                  <div>
                    <strong>{item.label}</strong>
                    <label className="checkbox-row">
                      <input type="checkbox" checked={marker.enabled} onChange={(input) => updateMarker(item.slot, { enabled: input.target.checked })} />
                      <span>Aktif</span>
                    </label>
                  </div>
                  <select className="input" value={marker.assetId ?? ""} onChange={(input) => updateMarker(item.slot, { assetId: input.target.value || null })}>
                    <option value="">— Pilih audio —</option>
                    {data.assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.title} · {asset.category ?? ""}</option>)}
                  </select>
                </div>
              );
            })}
          </div>
          <div className="form-actions">
            <Button onClick={saveMarkers} disabled={busy !== null}>{busy === "markers" ? "Menyimpan..." : "Simpan penanda azan"}</Button>
          </div>
        </Card>

        <Card
          title="Penanda iqamah"
          description="Satu audio yang sama dipakai untuk semua iqamah. Tidak diputar pada Zuhur hari Jumat."
        >
          {(() => {
            const marker = markers.find((row) => row.slot === "IQAMAH") ?? {
              slot: "IQAMAH",
              assetId: null,
              enabled: false,
            };
            return (
              <div className="audio-event-list">
                <div className="audio-event-row priority-audio-row">
                  <div>
                    <strong>Iqamah</strong>
                    <label className="checkbox-row">
                      <input type="checkbox" checked={marker.enabled} onChange={(input) => updateMarker("IQAMAH", { enabled: input.target.checked })} />
                      <span>Aktif</span>
                    </label>
                  </div>
                  <select className="input" value={marker.assetId ?? ""} onChange={(input) => updateMarker("IQAMAH", { assetId: input.target.value || null })}>
                    <option value="">— Pilih audio iqamah —</option>
                    {data.assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.title} · {asset.category ?? ""}</option>)}
                  </select>
                </div>
              </div>
            );
          })()}
          <div className="form-actions">
            <Button onClick={saveMarkers} disabled={busy !== null}>{busy === "markers" ? "Menyimpan..." : "Simpan penanda iqamah"}</Button>
          </div>
        </Card>
      </div>
      ) : null}

      {tab === "library" ? (
        <>
          <Card title="Unggah audio" description="MP3, M4A, AAC, OGG, atau Opus. Maksimal 32 MB.">
            <form className="stack" onSubmit={upload}>
              <div className="form-grid two">
                <Field label="Judul">
                  <input className="input" value={title} onChange={(event) => setTitle(event.target.value)} placeholder="Tarhim Subuh" />
                </Field>
                <Field label="Kategori">
                  <select className="input" value={category} onChange={(event) => setCategory(event.target.value)}>
                    {CATEGORIES.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                  </select>
                </Field>
              </div>
              <Field label="File audio">
                <input className="input file-input" type="file" accept="audio/*,.mp3,.m4a,.aac,.ogg,.opus" onChange={(event) => setFile(event.target.files?.[0] ?? null)} />
              </Field>
              <div className="form-actions">
                <Button type="submit" disabled={busy !== null}>{busy === "upload" ? "Mengunggah..." : "Unggah audio"}</Button>
              </div>
            </form>
          </Card>

      <Card title="Daftar audio" description={`${data.assets.length} file tersimpan. Pilih target putar per file.`}>
        {tvPreview ? (
          <div className="audio-preview-banner">
            <span>TV sedang memutar <strong>{tvPreview.title ?? "audio"}</strong>.</span>
            <Button
              size="small"
              variant="secondary"
              onClick={() => void stopTvPreview()}
              disabled={previewBusy !== null}
            >
              Hentikan di TV
            </Button>
          </div>
        ) : null}
        {data.assets.length === 0 ? (
          <EmptyState title="Belum ada audio" description="Unggah file audio untuk mulai mengatur audio sebelum shalat." />
        ) : (
          <>
            <div className="audio-assets">
              {assetPagination.pageItems.map((asset) => {
                const tvActive = isTvActive(asset.id);
                const browserActive = isBrowserActive(asset.id);
                const active = tvActive || browserActive;
                return (
                  <article className="audio-asset" key={asset.id}>
                    <div>
                      <div className="inline-group">
                        <Badge tone="teal">{asset.category ?? "AUDIO"}</Badge>
                        {priorityConfig.enabled && priorityConfig.assetIds.includes(asset.id) ? <Badge tone="amber">PRIORITAS</Badge> : null}
                        <strong>{asset.title}</strong>
                      </div>
                      <span className="muted small">{formatDateTime(asset.createdAt)} · {(asset.sizeBytes / (1024 * 1024)).toFixed(1)} MB</span>
                      <div className="audio-preview-controls">
                        <label className="checkbox-row audio-preview-target">
                          <input
                            type="checkbox"
                            checked={tvTargets[asset.id] ?? false}
                            disabled={previewBusy !== null || active}
                            onChange={(event) => setTvTargets((current) => ({
                              ...current,
                              [asset.id]: event.target.checked,
                            }))}
                          />
                          <span>Putar di TV</span>
                        </label>
                        <Button
                          size="small"
                          variant={active ? "danger" : "secondary"}
                          onClick={() => void playAsset(asset)}
                          disabled={previewBusy !== null}
                        >
                          {active ? "Hentikan" : "Putar"}
                        </Button>
                        {tvActive ? <Badge tone="teal">TV</Badge> : null}
                        {browserActive ? <Badge tone="neutral">Perangkat ini</Badge> : null}
                      </div>
                    </div>
                    <Button
                      variant="danger"
                      size="small"
                      onClick={() => removeAsset(asset)}
                      disabled={busy !== null || tvActive || browserActive}
                    >
                      Hapus
                    </Button>
                  </article>
                );
              })}
            </div>
            <Pagination
              page={assetPagination.page}
              totalPages={assetPagination.totalPages}
              totalItems={assetPagination.totalItems}
              pageSize={assetPagination.pageSize}
              onPageChange={assetPagination.setPage}
              onPageSizeChange={assetPagination.setPageSize}
            />
          </>
        )}
      </Card>
        </>
      ) : null}

      <audio
        ref={browserAudioRef}
        preload="none"
        className="audio-preview-element"
        onEnded={() => setBrowserAssetId(null)}
        onError={() => {
          if (browserAudioRef.current?.getAttribute("src")) {
            setBrowserAssetId(null);
            show("error", "Audio tidak dapat diputar di perangkat ini.");
          }
        }}
      />
    </div>
  );
}
