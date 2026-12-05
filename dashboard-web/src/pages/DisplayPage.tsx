import { useEffect, useRef, useState, type CSSProperties, type FormEvent } from "react";
import { apiDelete, apiGet, apiPut, apiUpload, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { DisplayBackground, DisplayConfig } from "../lib/types";
import { DISPLAY_SLIDES, SLIDE_LABEL } from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Notice, PageHeader } from "../components/ui";

const DEFAULT_DURATIONS: Record<string, number> = {
  PRAYER: 30,
  OFFICERS: 15,
  FRIDAY: 15,
  ANNOUNCEMENTS: 20,
  MEDIA: 30,
};

const MAX_IMAGE_BYTES = 8 * 1024 * 1024;
const ACCEPTED_IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

interface DisplayData {
  configs: DisplayConfig[];
  background: DisplayBackground;
}

function normalize(configs: DisplayConfig[]): DisplayConfig[] {
  return DISPLAY_SLIDES.map((slide, index) => {
    const existing = configs.find((config) => config.slide === slide);
    return existing ?? { slide, durationSeconds: DEFAULT_DURATIONS[slide], enabled: true, order: index };
  }).sort((left, right) => left.order - right.order);
}

export function DisplayPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<DisplayData>(async () => {
    const [configs, background] = await Promise.all([
      apiGet<DisplayConfig[]>("/display/config"),
      apiGet<DisplayBackground>("/display/background"),
    ]);
    return { configs, background };
  }, []);
  const [configs, setConfigs] = useState<DisplayConfig[]>([]);
  const [mode, setMode] = useState("THEME");
  const [color, setColor] = useState("#06131A");
  const [dim, setDim] = useState(40);
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [imageVersion, setImageVersion] = useState<number | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!data) return;
    setConfigs(normalize(data.configs));
    setMode(data.background.mode);
    setColor(data.background.color);
    setDim(data.background.dimPercent);
    setImageUrl(data.background.imageUrl ?? null);
    setImageVersion(data.background.imageVersion ?? null);
  }, [data]);

  function update(slide: string, patch: Partial<DisplayConfig>) {
    setConfigs((current) => current.map((config) => config.slide === slide ? { ...config, ...patch } : config));
  }

  async function saveSlides(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("slides");
    try {
      const saved = await apiPut<DisplayConfig[]>("/display/config", { configs });
      setConfigs(normalize(saved));
      show("success", "Konfigurasi rotasi slide disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function saveBackground(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!/^#[0-9a-fA-F]{6}$/.test(color)) {
      show("error", "Warna harus berformat #RRGGBB.");
      return;
    }
    if (mode === "IMAGE" && !imageUrl) {
      show("error", "Unggah gambar terlebih dahulu atau pilih mode lain.");
      return;
    }
    setBusy("background");
    try {
      const saved = await apiPut<DisplayBackground>("/display/background", {
        mode,
        color: color.toUpperCase(),
        dimPercent: dim,
      });
      setMode(saved.mode);
      setColor(saved.color);
      setDim(saved.dimPercent);
      setImageUrl(saved.imageUrl ?? null);
      setImageVersion(saved.imageVersion ?? null);
      show("success", "Latar tampilan TV disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function uploadImage() {
    if (!file) {
      show("error", "Pilih file gambar terlebih dahulu.");
      return;
    }
    if (!ACCEPTED_IMAGE_TYPES.includes(file.type)) {
      show("error", "Format harus JPEG, PNG, atau WebP.");
      return;
    }
    if (file.size > MAX_IMAGE_BYTES) {
      show("error", "Ukuran gambar maksimal 8 MB.");
      return;
    }
    setBusy("upload");
    try {
      const saved = await apiUpload<DisplayBackground>("/display/background/image", file);
      setImageUrl(saved.imageUrl ?? null);
      setImageVersion(saved.imageVersion ?? null);
      setMode("IMAGE");
      setFile(null);
      if (fileInput.current) fileInput.current.value = "";
      show("success", "Gambar diunggah. Tekan Simpan latar untuk mengaktifkan.");
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeImage() {
    if (!window.confirm("Hapus gambar latar dan kembali ke tema bawaan?")) return;
    setBusy("delete");
    try {
      const saved = await apiDelete<DisplayBackground>("/display/background/image");
      setMode(saved.mode);
      setImageUrl(saved.imageUrl ?? null);
      setImageVersion(saved.imageVersion ?? null);
      show("success", "Gambar latar dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  if (loading && !data) return <Loading label="Memuat konfigurasi tampilan..." />;
  if (error || !data) return <ErrorState message={error ?? "Konfigurasi tidak tersedia."} onRetry={reload} />;

  const previewStyle: CSSProperties = mode === "IMAGE" && imageUrl
    ? { backgroundImage: `url("${imageUrl}")`, backgroundSize: "cover", backgroundPosition: "center" }
    : mode === "COLOR"
      ? { backgroundColor: color }
      : { background: "linear-gradient(150deg, #06131a, #0a1f2a)" };

  return (
    <div className="page-stack">
      <PageHeader
        title="Tampilan TV"
        description="Atur latar belakang, slide, durasi, dan urutan. Perubahan background berlaku pada TV tanpa restart."
      />
      <Notice notice={notice} onClose={clear} />

      <form onSubmit={saveBackground} className="page-stack">
        <Card title="Latar tampilan" description="Berlaku di belakang seluruh slide normal TV.">
          <div className="background-editor">
            <div className="tv-preview" style={previewStyle}>
              {mode !== "THEME" ? (
                <div className="tv-preview-dim" style={{ background: `rgba(0, 0, 0, ${dim / 100})` }} />
              ) : null}
              <div className="tv-preview-content">
                <span>SMMS · MASJID</span>
                <strong>Zuhur · 11:56</strong>
                <small>Shalat berikutnya · 04:12:33</small>
              </div>
            </div>
            <div className="background-controls">
              <div className="background-modes">
                {[
                  { value: "THEME", label: "Tema bawaan" },
                  { value: "COLOR", label: "Warna solid" },
                  { value: "IMAGE", label: "Gambar" },
                ].map((option) => (
                  <label key={option.value} className={`mode-option ${mode === option.value ? "active" : ""}`.trim()}>
                    <input
                      type="radio"
                      name="background-mode"
                      value={option.value}
                      checked={mode === option.value}
                      onChange={() => setMode(option.value)}
                    />
                    <span>{option.label}</span>
                  </label>
                ))}
              </div>

              {mode === "COLOR" ? (
                <div className="color-row">
                  <input
                    type="color"
                    className="color-well"
                    value={color}
                    onChange={(event) => setColor(event.target.value.toUpperCase())}
                    aria-label="Pilih warna latar"
                  />
                  <Field label="Kode warna">
                    <input className="input" value={color} onChange={(event) => setColor(event.target.value.toUpperCase())} maxLength={7} />
                  </Field>
                </div>
              ) : null}

              {mode === "IMAGE" ? (
                <div className="image-control">
                  {imageUrl ? (
                    <div className="image-current">
                      <img src={imageUrl} alt="Latar TV saat ini" />
                      <div>
                        <strong>Gambar tersimpan</strong>
                        <span className="muted small">Versi {imageVersion ?? "—"}</span>
                      </div>
                      <Button variant="danger" size="small" onClick={removeImage} disabled={busy !== null}>Hapus</Button>
                    </div>
                  ) : (
                    <p className="muted small">Belum ada gambar. Unggah JPEG, PNG, atau WebP maksimal 8 MB.</p>
                  )}
                  <div className="upload-row">
                    <input
                      ref={fileInput}
                      className="input file-input"
                      type="file"
                      accept="image/jpeg,image/png,image/webp"
                      onChange={(event) => setFile(event.target.files?.[0] ?? null)}
                    />
                    <Button onClick={uploadImage} disabled={!file || busy !== null}>
                      {busy === "upload" ? "Mengunggah..." : "Unggah gambar"}
                    </Button>
                  </div>
                  <p className="muted small">Gambar diperkecil otomatis, dipotong tengah, dan diberi peredup.</p>
                </div>
              ) : null}

              <label className="field">
                <span className="field-label">Peredup latar · {dim}%</span>
                <input
                  className="range-input"
                  type="range"
                  min={0}
                  max={80}
                  step={5}
                  value={dim}
                  onChange={(event) => setDim(Number(event.target.value))}
                />
                <span className="field-hint">Naikkan bila gambar terlalu terang agar teks tetap terbaca.</span>
              </label>

              <div className="form-actions">
                <Button type="submit" disabled={busy !== null}>
                  {busy === "background" ? "Menyimpan..." : "Simpan latar"}
                </Button>
                <Badge tone={mode === "IMAGE" ? "blue" : mode === "COLOR" ? "teal" : "neutral"}>{mode}</Badge>
              </div>
            </div>
          </div>
        </Card>
      </form>

      <form onSubmit={saveSlides} className="page-stack">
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
            <Button type="submit" disabled={busy !== null}>{busy === "slides" ? "Menyimpan..." : "Simpan rotasi"}</Button>
            <Button variant="secondary" onClick={() => setConfigs(normalize([]))} disabled={busy !== null}>Kembalikan default</Button>
          </div>
        </Card>
      </form>

      <Card title="Catatan perilaku TV" description="Aturan yang sudah diterapkan di layar.">
        <ul className="check-list">
          <li>Background berlaku global; priority azan/iqamah dan overlay QR tetap memakai panel gelap.</li>
          <li>Slide Petugas, Jumat, dan Pengumuman dilewati bila tidak ada data.</li>
          <li>Jadwal shalat selalu menjadi slide utama dan tidak dapat dimatikan.</li>
          <li>Countdown dihitung dari waktu absolut; perubahan jam memicu peringatan.</li>
        </ul>
        <div className="inline-group">
          <Badge tone="teal">4 slide</Badge>
          <Badge tone="neutral">Total durasi {configs.reduce((sum, item) => sum + (item.enabled ? item.durationSeconds : 0), 0)} detik</Badge>
        </div>
      </Card>
    </div>
  );
}
