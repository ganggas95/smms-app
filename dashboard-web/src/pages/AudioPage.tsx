import { useEffect, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPut, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type {
  AudioEvent,
  AudioEvents,
  AudioPriorityEvent,
  AudioPriorityEvents,
  MediaAsset,
  MediaAssetList,
} from "../lib/types";
import { PRAYERS, PRAYER_LABEL, formatDateTime } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Notice, PageHeader } from "../components/ui";

const CATEGORIES = [
  { value: "QURAN", label: "Qur'an" },
  { value: "TILAWAH", label: "Tilawah" },
  { value: "TARHIM", label: "Tarhim" },
  { value: "SHOLAWAT", label: "Sholawat" },
];

const EMPTY_EVENTS: AudioEvent[] = PRAYERS.map((prayer) => ({
  prayer,
  assetId: null,
  leadMinutes: 15,
  loop: false,
  enabled: false,
}));

const EMPTY_PRIORITY_EVENTS: AudioPriorityEvent[] = PRAYERS.map((prayer) => ({
  prayer,
  assetId: null,
  leadMinutes: 15,
  loop: true,
  enabled: false,
}));

interface AudioData {
  assets: MediaAsset[];
  events: AudioEvent[];
  priorityEvents: AudioPriorityEvent[];
}

export function AudioPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<AudioData>(async () => {
    const [assets, events, priorityEvents] = await Promise.all([
      apiGet<MediaAssetList>("/media/assets?kind=AUDIO"),
      apiGet<AudioEvents>("/audio-events"),
      apiGet<AudioPriorityEvents>("/audio-priority-events"),
    ]);
    return { assets: assets.items, events: events.events, priorityEvents: priorityEvents.events };
  }, []);
  const [events, setEvents] = useState<AudioEvent[]>(EMPTY_EVENTS);
  const [priorityEvents, setPriorityEvents] = useState<AudioPriorityEvent[]>(EMPTY_PRIORITY_EVENTS);
  const [file, setFile] = useState<File | null>(null);
  const [title, setTitle] = useState("");
  const [category, setCategory] = useState("QURAN");
  const [busy, setBusy] = useState<string | null>(null);

  useEffect(() => {
    if (!data) return;
    setEvents(PRAYERS.map((prayer) => data.events.find((event) => event.prayer === prayer) ?? {
      prayer,
      assetId: null,
      leadMinutes: 15,
      loop: false,
      enabled: false,
    }));
    setPriorityEvents(PRAYERS.map((prayer) => data.priorityEvents.find((event) => event.prayer === prayer) ?? {
      prayer,
      assetId: null,
      leadMinutes: 15,
      loop: true,
      enabled: false,
    }));
  }, [data]);

  function update(prayer: string, patch: Partial<AudioEvent>) {
    setEvents((current) => current.map((event) => event.prayer === prayer ? { ...event, ...patch } : event));
  }

  function updatePriority(prayer: string, patch: Partial<AudioPriorityEvent>) {
    setPriorityEvents((current) => current.map((event) => event.prayer === prayer ? { ...event, ...patch } : event));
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
    setBusy("events");
    try {
      await apiPut<AudioEvents>("/audio-events", { events });
      show("success", "Jadwal audio sebelum shalat disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function savePriorityEvents() {
    if (priorityEvents.some((event) => event.enabled && !event.assetId)) {
      show("error", "Pilih audio untuk setiap prioritas yang aktif.");
      return;
    }
    setBusy("priority");
    try {
      await apiPut<AudioPriorityEvents>("/audio-priority-events", { events: priorityEvents });
      show("success", "Audio prioritas disimpan.");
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

  if (loading && !data) return <Loading label="Memuat audio..." />;
  if (error || !data) return <ErrorState message={error ?? "Audio tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Audio Sebelum Shalat"
        description="Atur audio utama dan audio prioritas. Audio prioritas langsung menggantikan audio utama saat waktunya tiba."
      />
      <Notice notice={notice} onClose={clear} />

      <div className="split-grid">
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
            <Button type="submit" disabled={busy !== null}>{busy === "upload" ? "Mengunggah..." : "Unggah audio"}</Button>
          </form>
        </Card>

        <Card title="Audio utama" description="Satu audio utama per waktu shalat. Audio berhenti tepat saat azan.">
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
                <select className="input" value={event.assetId ?? ""} onChange={(input) => update(event.prayer, { assetId: input.target.value || null })}>
                  <option value="">— Pilih audio —</option>
                  {data.assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.title} · {asset.category ?? ""}</option>)}
                </select>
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
      </div>

      <Card
        title="Audio prioritas"
        description="Jika aktif dan waktunya tiba, audio ini langsung menggantikan audio utama. Cocok untuk Tarhim."
      >
        <div className="audio-event-list">
          {priorityEvents.map((event) => (
            <div className="audio-event-row priority-audio-row" key={event.prayer}>
              <div>
                <div className="inline-group">
                  <strong>{PRAYER_LABEL[event.prayer]}</strong>
                  <Badge tone="amber">PRIORITAS</Badge>
                </div>
                <label className="checkbox-row">
                  <input type="checkbox" checked={event.enabled} onChange={(input) => updatePriority(event.prayer, { enabled: input.target.checked })} />
                  <span>Aktifkan prioritas</span>
                </label>
              </div>
              <select className="input" value={event.assetId ?? ""} onChange={(input) => updatePriority(event.prayer, { assetId: input.target.value || null })}>
                <option value="">— Pilih audio prioritas —</option>
                {data.assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.title} · {asset.category ?? ""}</option>)}
              </select>
              <label className="field inline-field">
                <span className="field-label">Mulai</span>
                <input className="input mini-input" type="number" min={1} max={60} value={event.leadMinutes} onChange={(input) => updatePriority(event.prayer, { leadMinutes: Number(input.target.value) })} />
                <span className="muted small">menit sebelum azan</span>
              </label>
              <label className="checkbox-row">
                <input type="checkbox" checked={event.loop} onChange={(input) => updatePriority(event.prayer, { loop: input.target.checked })} />
                <span>Ulangi sampai azan</span>
              </label>
            </div>
          ))}
        </div>
        <div className="form-actions">
          <Button onClick={savePriorityEvents} disabled={busy !== null}>{busy === "priority" ? "Menyimpan..." : "Simpan audio prioritas"}</Button>
        </div>
      </Card>

      <Card title="Daftar audio" description={`${data.assets.length} file tersimpan.`}>
        {data.assets.length === 0 ? (
          <EmptyState title="Belum ada audio" description="Unggah file audio untuk mulai mengatur audio sebelum shalat." />
        ) : (
          <div className="audio-assets">
            {data.assets.map((asset) => (
              <article className="audio-asset" key={asset.id}>
                <div>
                  <div className="inline-group">
                    <Badge tone="teal">{asset.category ?? "AUDIO"}</Badge>
                    {priorityEvents.some((event) => event.enabled && event.assetId === asset.id) ? <Badge tone="amber">PRIORITAS</Badge> : null}
                    <strong>{asset.title}</strong>
                  </div>
                  <span className="muted small">{formatDateTime(asset.createdAt)} · {(asset.sizeBytes / (1024 * 1024)).toFixed(1)} MB</span>
                  <audio controls preload="none" src={`/api/v1/media/assets/${asset.id}/stream`} />
                </div>
                <Button variant="danger" size="small" onClick={() => removeAsset(asset)} disabled={busy !== null}>Hapus</Button>
              </article>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
}
