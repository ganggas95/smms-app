import { useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { MediaAsset, MediaAssetList, MediaSlide, MediaSlideList } from "../lib/types";
import { formatDateTime, fromDateTimeLocal, toDateTimeLocal } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Modal, Notice, PageHeader, Tabs, Toolbar } from "../components/ui";

type MediaTab = "slides" | "uploads";

const SOURCE_LABELS: Record<string, string> = {
  URL: "Direct URL (HLS/DASH/MP4)",
  FILE: "Video upload",
  YOUTUBE: "YouTube Embed",
};

interface Editor {
  item: MediaSlide | null;
  title: string;
  sourceType: string;
  url: string;
  assetId: string;
  presentation: string;
  durationSeconds: number;
  activeFrom: string;
  activeUntil: string;
  priority: number;
  enabled: boolean;
}

interface MediaData {
  assets: MediaAsset[];
  slides: MediaSlide[];
}

function newEditor(): Editor {
  return {
    item: null,
    title: "",
    sourceType: "URL",
    url: "",
    assetId: "",
    presentation: "ROTATION",
    durationSeconds: 120,
    activeFrom: "",
    activeUntil: "",
    priority: 0,
    enabled: true,
  };
}

export function MediaPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<MediaData>(async () => {
    const [assets, slides] = await Promise.all([
      apiGet<MediaAssetList>("/media/assets?kind=VIDEO"),
      apiGet<MediaSlideList>("/media-slides"),
    ]);
    return { assets: assets.items, slides: slides.items };
  }, []);
  const [editor, setEditor] = useState<Editor | null>(null);
  const [videoFile, setVideoFile] = useState<File | null>(null);
  const [videoTitle, setVideoTitle] = useState("");
  const [busy, setBusy] = useState<string | null>(null);
  const [tab, setTab] = useState<MediaTab>("slides");

  function openCreate() {
    setEditor(newEditor());
  }

  function openEdit(item: MediaSlide) {
    setEditor({
      item,
      title: item.title,
      sourceType: item.sourceType,
      url: item.url ?? "",
      assetId: item.assetId ?? "",
      presentation: item.presentation,
      durationSeconds: item.durationSeconds,
      activeFrom: toDateTimeLocal(item.activeFrom),
      activeUntil: toDateTimeLocal(item.activeUntil),
      priority: item.priority,
      enabled: item.enabled,
    });
  }

  async function uploadVideo(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!videoFile || !videoTitle.trim()) {
      show("error", "Pilih file video dan isi judul.");
      return;
    }
    const form = new FormData();
    form.append("file", videoFile, videoFile.name);
    form.append("kind", "VIDEO");
    form.append("title", videoTitle.trim());
    setBusy("upload");
    try {
      await apiUploadForm<MediaAsset>("/media/assets", form);
      show("success", "Video berhasil diunggah.");
      setVideoFile(null);
      setVideoTitle("");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.title.trim()) {
      show("error", "Judul wajib diisi.");
      return;
    }
    if (editor.sourceType === "FILE" && !editor.assetId) {
      show("error", "Pilih video yang diunggah.");
      return;
    }
    if ((editor.sourceType === "URL" || editor.sourceType === "YOUTUBE") && !editor.url.trim()) {
      show("error", "Masukkan URL media.");
      return;
    }
    const activeFrom = editor.activeFrom ? fromDateTimeLocal(editor.activeFrom) : null;
    const activeUntil = editor.activeUntil ? fromDateTimeLocal(editor.activeUntil) : null;
    if (activeFrom !== null && activeUntil !== null && activeUntil <= activeFrom) {
      show("error", "Waktu selesai harus setelah waktu mulai.");
      return;
    }
    setBusy("save");
    try {
      const body = {
        title: editor.title.trim(),
        sourceType: editor.sourceType,
        url: editor.sourceType === "FILE" ? null : editor.url.trim(),
        assetId: editor.sourceType === "FILE" ? editor.assetId : null,
        presentation: editor.presentation,
        durationSeconds: editor.durationSeconds,
        activeFrom,
        activeUntil,
        priority: editor.priority,
        enabled: editor.enabled,
      };
      if (editor.item) {
        await apiPut<MediaSlide>(`/media-slides/${editor.item.id}`, body);
        show("success", "Slide media diperbarui.");
      } else {
        await apiPost<MediaSlide>("/media-slides", body);
        show("success", "Slide media ditambahkan.");
      }
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeSlide(item: MediaSlide) {
    if (!window.confirm(`Hapus slide "${item.title}"?`)) return;
    setBusy(item.id);
    try {
      await apiDelete(`/media-slides/${item.id}`);
      show("success", "Slide dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeAsset(asset: MediaAsset) {
    if (!window.confirm(`Hapus video "${asset.title}"?`)) return;
    setBusy(asset.id);
    try {
      await apiDelete(`/media/assets/${asset.id}`);
      show("success", "Video dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  if (loading && !data) return <Loading label="Memuat media..." />;
  if (error || !data) return <ErrorState message={error ?? "Media tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Video & Live"
        description="Atur slide video/live, termasuk direct stream dan YouTube Embed untuk event khusus."
        actions={<Button onClick={openCreate}>Tambah slide</Button>}
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<MediaTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "slides", label: "Slide Media", badge: data.slides.length },
          { id: "uploads", label: "Video Upload", badge: data.assets.length },
        ]}
      />

      {tab === "uploads" ? (
        <div className="page-stack">
        <Card title="Upload video" description="MP4/WebM, maksimal 128 MB. Untuk live, gunakan URL.">
          <form className="stack" onSubmit={uploadVideo}>
            <Field label="Judul">
              <input className="input" value={videoTitle} onChange={(event) => setVideoTitle(event.target.value)} placeholder="Video dokumentasi" />
            </Field>
            <Field label="File video">
              <input className="input file-input" type="file" accept="video/*,.mp4,.webm,.m4v" onChange={(event) => setVideoFile(event.target.files?.[0] ?? null)} />
            </Field>
            <div className="form-actions">
              <Button type="submit" disabled={busy !== null}>{busy === "upload" ? "Mengunggah..." : "Unggah video"}</Button>
            </div>
          </form>
        </Card>
        {data.assets.length > 0 ? (
          <Card title="Video tersimpan" description="Hapus hanya jika tidak dipakai slide.">
            <div className="audio-assets">
              {data.assets.map((asset) => (
                <article className="audio-asset" key={asset.id}>
                  <div>
                    <strong>{asset.title}</strong>
                    <span className="muted small">{(asset.sizeBytes / (1024 * 1024)).toFixed(1)} MB</span>
                    <video className="media-preview" controls preload="metadata" src={`/api/v1/media/assets/${asset.id}/stream`} />
                  </div>
                  <Button variant="danger" size="small" onClick={() => removeAsset(asset)} disabled={busy !== null}>Hapus</Button>
                </article>
              ))}
            </div>
          </Card>
        ) : (
          <EmptyState title="Belum ada video upload" description="Unggah file MP4/WebM di atas jika ingin memutar video lokal." />
        )}
        </div>
      ) : null}

      {tab === "slides" ? (
        <>
        <Card title="Daftar slide media" description={`${data.slides.length} slide · ${data.assets.length} video upload.`}>
        <Toolbar>
          <Badge tone="neutral">{data.slides.filter((item) => item.enabled).length} aktif</Badge>
          <Button variant="secondary" onClick={reload}>Segarkan</Button>
        </Toolbar>
        {data.slides.length === 0 ? (
          <EmptyState title="Belum ada slide media" description="Tambahkan direct stream, upload video, atau YouTube Embed." />
        ) : (
          <div className="media-slides">
            {data.slides.map((item) => (
              <article className="media-slide-card" key={item.id}>
                <div className="media-slide-head">
                  <div>
                    <div className="inline-group">
                      <Badge tone={item.sourceType === "YOUTUBE" ? "amber" : item.sourceType === "FILE" ? "teal" : "blue"}>{item.sourceType}</Badge>
                      <Badge tone={item.enabled ? "teal" : "neutral"}>{item.enabled ? "Aktif" : "Nonaktif"}</Badge>
                      <Badge tone={item.presentation === "TAKEOVER" ? "amber" : "neutral"}>{item.presentation}</Badge>
                    </div>
                    <h3>{item.title}</h3>
                  </div>
                  <div className="actions-cell">
                    <Button variant="ghost" onClick={() => openEdit(item)}>Ubah</Button>
                    <Button variant="danger" size="small" onClick={() => removeSlide(item)} disabled={busy !== null}>Hapus</Button>
                  </div>
                </div>
                <code className="media-source">{item.sourceType === "FILE" ? data.assets.find((asset) => asset.id === item.assetId)?.title ?? "Video tidak ditemukan" : item.url}</code>
                <div className="inline-group">
                  <span className="muted small">Durasi {item.durationSeconds} detik</span>
                  <span className="muted small">Mulai {formatDateTime(item.activeFrom)}</span>
                  <span className="muted small">Selesai {formatDateTime(item.activeUntil)}</span>
                  <span className="muted small">Prioritas {item.priority}</span>
                </div>
                {item.sourceType === "FILE" && item.assetId ? (
                  <video className="media-preview" controls preload="metadata" src={`/api/v1/media/assets/${item.assetId}/stream`} />
                ) : null}
              </article>
            ))}
          </div>
        )}
      </Card>

        <Card title="Panduan URL" description="Gunakan jenis sumber yang sesuai.">
          <ul className="check-list">
            <li><strong>Direct URL</strong>: URL HTTPS langsung ke file <span className="mono">.m3u8</span>, <span className="mono">.mpd</span>, atau <span className="mono">.mp4</span>.</li>
            <li><strong>YouTube Embed</strong>: tempel URL watch/live/embed YouTube; dashboard menyimpan URL embed resmi.</li>
            <li>URL halaman YouTube tidak bisa dimasukkan sebagai “Direct URL”.</li>
            <li>YouTube diputar lewat WebView resmi; autoplay bersuara dapat memerlukan tekan OK.</li>
            <li>Untuk sidang isbat, uji URL H-1 dan gunakan mode TAKEOVER bila perlu.</li>
          </ul>
        </Card>
        </>
      ) : null}

      {editor ? (
        <Modal title={editor.item ? "Ubah slide media" : "Tambah slide media"} onClose={() => setEditor(null)} wide>
          <form className="stack" onSubmit={save}>
            <Field label="Judul">
              <input className="input" autoFocus value={editor.title} onChange={(event) => setEditor({ ...editor, title: event.target.value })} />
            </Field>
            <div className="form-grid two">
              <Field label="Jenis sumber">
                <select className="input" value={editor.sourceType} onChange={(event) => setEditor({ ...editor, sourceType: event.target.value, url: "", assetId: "" })}>
                  {Object.entries(SOURCE_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                </select>
              </Field>
              <Field label="Presentasi">
                <select className="input" value={editor.presentation} onChange={(event) => setEditor({ ...editor, presentation: event.target.value })}>
                  <option value="ROTATION">Rotasi normal</option>
                  <option value="TAKEOVER">Ambil alih layar</option>
                </select>
              </Field>
            </div>
            {editor.sourceType === "FILE" ? (
              <Field label="Video">
                <select className="input" value={editor.assetId} onChange={(event) => setEditor({ ...editor, assetId: event.target.value })}>
                  <option value="">— Pilih video —</option>
                  {data.assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.title}</option>)}
                </select>
              </Field>
            ) : (
              <Field
                label={editor.sourceType === "YOUTUBE" ? "URL YouTube / ID video" : "URL media langsung"}
                hint={editor.sourceType === "YOUTUBE" ? "watch, live, embed, youtu.be, atau ID video 11 karakter." : "HTTPS HLS/DASH/MP4. Bukan halaman YouTube."}
              >
                <input className="input" value={editor.url} onChange={(event) => setEditor({ ...editor, url: event.target.value })} />
              </Field>
            )}
            <div className="form-grid three">
              <Field label="Durasi (detik)">
                <input className="input" type="number" min={5} max={3600} value={editor.durationSeconds} onChange={(event) => setEditor({ ...editor, durationSeconds: Number(event.target.value) })} />
              </Field>
              <Field label="Prioritas">
                <input className="input" type="number" min={0} value={editor.priority} onChange={(event) => setEditor({ ...editor, priority: Number(event.target.value) })} />
              </Field>
              <label className="checkbox-row">
                <input type="checkbox" checked={editor.enabled} onChange={(event) => setEditor({ ...editor, enabled: event.target.checked })} />
                <span>Aktif</span>
              </label>
            </div>
            <div className="form-grid two">
              <Field label="Aktif mulai" hint="Kosongkan untuk selalu aktif.">
                <input className="input" type="datetime-local" value={editor.activeFrom} onChange={(event) => setEditor({ ...editor, activeFrom: event.target.value })} />
              </Field>
              <Field label="Aktif selesai" hint="Kosongkan untuk tanpa batas.">
                <input className="input" type="datetime-local" value={editor.activeUntil} onChange={(event) => setEditor({ ...editor, activeUntil: event.target.value })} />
              </Field>
            </div>
            <div className="form-actions">
              <Button type="submit" disabled={busy !== null}>{busy === "save" ? "Menyimpan..." : "Simpan slide"}</Button>
              <Button variant="ghost" onClick={() => setEditor(null)}>Batal</Button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  );
}
