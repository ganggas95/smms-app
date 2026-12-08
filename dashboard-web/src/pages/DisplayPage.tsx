import { useEffect, useRef, useState, type CSSProperties, type FormEvent } from "react";
import { apiDelete, apiGet, apiPut, apiUpload, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { DisplayBackground, DisplayConfig, DisplayTheme, LowPowerConfig } from "../lib/types";
import { DISPLAY_SLIDES, SLIDE_LABEL } from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Notice, PageHeader, Tabs } from "../components/ui";

type DisplayTab = "theme-bg" | "slides" | "low-power";

const DEFAULT_DURATIONS: Record<string, number> = {
  PRAYER: 30,
  OFFICERS: 15,
  FRIDAY: 15,
  TARAWIH: 15,
  ANNOUNCEMENTS: 20,
  MEDIA: 30,
};

const MAX_IMAGE_BYTES = 8 * 1024 * 1024;
const ACCEPTED_IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

interface DisplayData {
  configs: DisplayConfig[];
  background: DisplayBackground;
  theme: DisplayTheme;
  lowPower: LowPowerConfig;
}

interface ThemePreset {
  id: string;
  name: string;
  layout: string;
  description: string;
  bg: string;
  accent: string;
  text: string;
  isLight?: boolean;
}

const THEME_PRESETS: ThemePreset[] = [
  {
    id: "AL_HIKMAH",
    name: "Al-Hikmah Klasik",
    layout: "Split Kiri",
    description: "Dark Teal & Amber, tampilan standar SMMS.",
    bg: "linear-gradient(150deg, #06131a, #0a1f2a)",
    accent: "#2dd4bf",
    text: "#ffffff",
  },
  {
    id: "ZAMRUD_NABAWI",
    name: "Zamrud Nabawi",
    layout: "Banner + Grid",
    description: "Hijau zamrud & aksen emas dengan 5 kartu waktu di bawah.",
    bg: "linear-gradient(150deg, #051c14, #0a2e20)",
    accent: "#facc15",
    text: "#f8fafc",
  },
  {
    id: "NUSANTARA_HANGAT",
    name: "Nusantara Hangat",
    layout: "Split Kanan",
    description: "Nuansa kayu gelap & oranye hangat, panel kanan.",
    bg: "linear-gradient(150deg, #1a110b, #2b1c12)",
    accent: "#fb923c",
    text: "#fffbeb",
  },
  {
    id: "MINIMALIS_SIANG",
    name: "Minimalis Terang",
    layout: "Split Kiri",
    description: "Latar terang kontras tinggi untuk ruangan bercahaya.",
    bg: "linear-gradient(150deg, #f1f5f9, #e2e8f0)",
    accent: "#0f766e",
    text: "#0f172a",
    isLight: true,
  },
  {
    id: "KUBAH_MALAM",
    name: "Kubah Malam",
    layout: "Split Kiri",
    description: "Biru malam tua & cyan modern dengan sorotan penuh.",
    bg: "linear-gradient(150deg, #090f24, #111c44)",
    accent: "#38bdf8",
    text: "#ffffff",
  },
  {
    id: "MONOKROM_KONTRAS",
    name: "Monokrom Kontras",
    layout: "Banner + Grid",
    description: "Hitam pekat & kuning tegas untuk jarak pandang jauh.",
    bg: "linear-gradient(150deg, #000000, #111111)",
    accent: "#facc15",
    text: "#ffffff",
  },
];

function normalize(configs: DisplayConfig[]): DisplayConfig[] {
  return DISPLAY_SLIDES.map((slide, index) => {
    const existing = configs.find((config) => config.slide === slide);
    return existing ?? { slide, durationSeconds: DEFAULT_DURATIONS[slide], enabled: true, order: index };
  }).sort((left, right) => left.order - right.order);
}

export function DisplayPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<DisplayData>(async () => {
    const [configs, background, theme, lowPower] = await Promise.all([
      apiGet<DisplayConfig[]>("/display/config"),
      apiGet<DisplayBackground>("/display/background"),
      apiGet<DisplayTheme>("/display/theme"),
      apiGet<LowPowerConfig>("/display/low-power"),
    ]);
    return { configs, background, theme, lowPower };
  }, []);
  const [configs, setConfigs] = useState<DisplayConfig[]>([]);
  const [themeId, setThemeId] = useState("AL_HIKMAH");
  const [mode, setMode] = useState("THEME");
  const [color, setColor] = useState("#06131A");
  const [dim, setDim] = useState(40);
  const [imageUrl, setImageUrl] = useState<string | null>(null);
  const [imageVersion, setImageVersion] = useState<number | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [tab, setTab] = useState<DisplayTab>("theme-bg");
  const [lowPower, setLowPower] = useState<LowPowerConfig>({
    enabled: false,
    startTime: "00:00",
    durationMinutes: 360,
    dimPercent: 30,
  });
  const fileInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!data) return;
    setConfigs(normalize(data.configs));
    setThemeId(data.theme.themeId);
    setMode(data.background.mode);
    setColor(data.background.color);
    setDim(data.background.dimPercent);
    setImageUrl(data.background.imageUrl ?? null);
    setImageVersion(data.background.imageVersion ?? null);
    setLowPower(data.lowPower);
  }, [data]);

  function update(slide: string, patch: Partial<DisplayConfig>) {
    setConfigs((current) => current.map((config) => config.slide === slide ? { ...config, ...patch } : config));
  }

  async function saveTheme(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("theme");
    try {
      const saved = await apiPut<DisplayTheme>("/display/theme", { themeId });
      setThemeId(saved.themeId);
      show("success", "Tema tampilan TV disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function saveLowPower(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("lowpower");
    try {
      const saved = await apiPut<LowPowerConfig>("/display/low-power", lowPower);
      setLowPower(saved);
      show("success", "Mode hemat daya disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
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

  const activePreset = THEME_PRESETS.find((item) => item.id === themeId) ?? THEME_PRESETS[0];

  const previewStyle: CSSProperties = mode === "IMAGE" && imageUrl
    ? { backgroundImage: `url("${imageUrl}")`, backgroundSize: "cover", backgroundPosition: "center" }
    : mode === "COLOR"
      ? { backgroundColor: color }
      : { background: activePreset.bg };

  return (
    <div className="page-stack">
      <PageHeader
        title="Tampilan TV"
        description="Atur tema, latar belakang, slide, durasi, dan urutan. Perubahan berlaku pada TV tanpa restart."
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<DisplayTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "theme-bg", label: "Tema & Latar" },
          { id: "slides", label: "Rotasi Slide", badge: configs.filter((item) => item.enabled).length },
          { id: "low-power", label: "Hemat Daya", badge: lowPower.enabled ? "Aktif" : undefined },
        ]}
      />

      {tab === "theme-bg" ? (
        <>
          <form onSubmit={saveTheme} className="page-stack">
        <Card title="Tema & template TV" description="Pilih kombinasi warna dan tata letak slide utama agar tampilan tidak membosankan.">
          <div className="theme-grid">
            {THEME_PRESETS.map((preset) => (
              <label
                key={preset.id}
                className={`theme-option ${themeId === preset.id ? "active" : ""}`.trim()}
              >
                <input
                  type="radio"
                  name="display-theme"
                  value={preset.id}
                  checked={themeId === preset.id}
                  onChange={() => setThemeId(preset.id)}
                />
                <div className="theme-swatch" style={{ background: preset.bg }}>
                  <span style={{ background: preset.accent }} />
                  <strong style={{ color: preset.text }}>11:56</strong>
                </div>
                <div className="theme-meta">
                  <div className="theme-meta-head">
                    <strong>{preset.name}</strong>
                    <Badge tone={preset.isLight ? "amber" : "neutral"}>{preset.layout}</Badge>
                  </div>
                  <p className="muted small">{preset.description}</p>
                </div>
              </label>
            ))}
          </div>
          <div className="form-actions">
            <Button type="submit" disabled={busy !== null}>
              {busy === "theme" ? "Menyimpan..." : "Simpan tema"}
            </Button>
            <Badge tone="teal">{activePreset.name}</Badge>
          </div>
        </Card>
      </form>

      <form onSubmit={saveBackground} className="page-stack">
        <Card title="Latar tampilan" description="Berlaku di belakang seluruh slide normal TV.">
          <div className="background-editor">
            <div className="tv-preview" style={previewStyle}>
              {mode !== "THEME" ? (
                <div className="tv-preview-dim" style={{ background: `rgba(0, 0, 0, ${dim / 100})` }} />
              ) : null}
              <div
                className="tv-preview-content"
                style={mode === "THEME" && activePreset.isLight ? { textShadow: "none" } : undefined}
              >
                <span style={mode === "THEME" ? { color: activePreset.accent } : undefined}>SMMS · MASJID</span>
                <strong style={mode === "THEME" ? { color: activePreset.text } : undefined}>Zuhur · 11:56</strong>
                <small style={mode === "THEME" && activePreset.isLight ? { color: "#334155" } : undefined}>
                  Shalat berikutnya · 04:12:33
                </small>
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
        </>
      ) : null}

      {tab === "low-power" ? (
      <form onSubmit={saveLowPower} className="page-stack">
        <Card
          title="Mode Hemat Daya"
          description="Malam hari TV menampilkan slide sederhana yang diredupkan. Ini peredupan visual, bukan perubahan brightness panel TV."
        >
          <div className="stack">
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={lowPower.enabled}
                onChange={(event) => setLowPower({ ...lowPower, enabled: event.target.checked })}
              />
              <span>Aktifkan mode hemat daya otomatis</span>
            </label>
            <div className="form-grid three">
              <Field label="Mulai">
                <input
                  className="input"
                  type="time"
                  value={lowPower.startTime}
                  onChange={(event) => setLowPower({ ...lowPower, startTime: event.target.value })}
                />
              </Field>
              <Field label="Durasi (menit)" hint="1–720 menit; boleh melewati tengah malam.">
                <input
                  className="input"
                  type="number"
                  min={1}
                  max={720}
                  value={lowPower.durationMinutes}
                  onChange={(event) => setLowPower({ ...lowPower, durationMinutes: Number(event.target.value) })}
                />
              </Field>
              <Field label="Peredupan" hint={`${lowPower.dimPercent}%`}>
                <input
                  className="range-input"
                  type="range"
                  min={0}
                  max={60}
                  step={5}
                  value={lowPower.dimPercent}
                  onChange={(event) => setLowPower({ ...lowPower, dimPercent: Number(event.target.value) })}
                />
              </Field>
            </div>
            <p className="muted small">
              Slide menampilkan jam, tanggal, shalat berikutnya, dan waktu mode berakhir. Priority
              azan/iqamah tetap tampil di atas mode ini.
            </p>
            <div className="form-actions">
              <Button type="submit" disabled={busy !== null}>
                {busy === "lowpower" ? "Menyimpan..." : "Simpan mode hemat daya"}
              </Button>
              <Badge tone={lowPower.enabled ? "teal" : "neutral"}>
                {lowPower.enabled ? "Aktif" : "Nonaktif"}
              </Badge>
            </div>
          </div>
        </Card>
      </form>
      ) : null}

      {tab === "slides" ? (
        <>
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
          <li>Slide Petugas, Jumat, Tarawih, dan Pengumuman dilewati bila tidak ada data.</li>
          <li>Jadwal shalat selalu menjadi slide utama dan tidak dapat dimatikan.</li>
          <li>Countdown dihitung dari waktu absolut; perubahan jam memicu peringatan.</li>
        </ul>
        <div className="inline-group">
          <Badge tone="teal">{configs.filter((item) => item.enabled).length} slide aktif</Badge>
          <Badge tone="neutral">Total durasi {configs.reduce((sum, item) => sum + (item.enabled ? item.durationSeconds : 0), 0)} detik</Badge>
        </div>
      </Card>
        </>
      ) : null}
    </div>
  );
}
