import { useEffect, useRef, useState, type CSSProperties, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, apiUpload, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { CountdownCopy, CountdownWording, DisplayBackground, DisplayConfig, DisplayTheme, FocusBackground, LowPowerConfig } from "../lib/types";
import { DISPLAY_SLIDES, SLIDE_LABEL } from "../lib/format";
import { DEFAULT_COUNTDOWN_WORDING, type CountdownKind } from "../lib/countdown";
import { Badge, Button, Card, ErrorState, Field, Loading, Notice, PageHeader, Tabs } from "../components/ui";
import { CountdownWordingEditor } from "../components/CountdownWordingEditor";
import { TvHeroPreview } from "../components/TvHeroPreview";

type DisplayTab = "theme-bg" | "countdown" | "focus-bg" | "slides" | "low-power";

const DEFAULT_DURATIONS: Record<string, number> = {
  PRAYER: 30,
  OFFICERS: 15,
  FRIDAY: 15,
  TARAWIH: 15,
  ANNOUNCEMENTS: 20,
  MEDIA: 30,
  PENGAJIAN: 20,
};

const MAX_IMAGE_BYTES = 8 * 1024 * 1024;
const ACCEPTED_IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

interface FocusPreviewResponse {
  durationSeconds: number;
  expiresAt: number;
}

const FOCUS_STATE_BY_KIND: Record<CountdownKind, string> = {
  preAzan: "PRE_AZAN",
  azan: "AZAN_TIME",
  preIqamah: "PRE_IQAMAH",
  iqamah: "IQAMAH_TIME",
  recovery: "RECOVERY",
  fridayKhutbah: "FRIDAY_KHUTBAH",
  fridayShalat: "FRIDAY_SHALAT",
};

interface DisplayData {
  configs: DisplayConfig[];
  background: DisplayBackground;
  focusBackground: FocusBackground;
  theme: DisplayTheme;
  lowPower: LowPowerConfig;
  countdown: CountdownWording;
}

interface ThemePreset {
  id: string;
  name: string;
  layout: string;
  description: string;
  bg: string;
  accent: string;
  text: string;
  solid: string;
  panel: string;
  border: string;
  isLight?: boolean;
  template?: "standard" | "hero";
}

// Keep this list in sync with DisplayThemeId in the Android app.
const THEME_PRESETS: ThemePreset[] = [
  {
    id: "AL_HIKMAH",
    name: "Al-Hikmah Klasik",
    layout: "Split Kiri",
    description: "Dark Teal & Amber, tampilan standar SMMS.",
    bg: "linear-gradient(150deg, #06131a, #0a1f2a)",
    accent: "#2dd4bf",
    text: "#ffffff",
    solid: "#06131A",
    panel: "#0B2230",
    border: "#FFD166",
  },
  {
    id: "ZAMRUD_NABAWI",
    name: "Zamrud Nabawi",
    layout: "Banner + Grid",
    description: "Hijau zamrud & aksen emas dengan 5 kartu waktu di bawah.",
    bg: "linear-gradient(150deg, #051c14, #0a2e20)",
    accent: "#facc15",
    text: "#f8fafc",
    solid: "#051C14",
    panel: "#0B2B1E",
    border: "#FACC15",
  },
  {
    id: "NUSANTARA_HANGAT",
    name: "Nusantara Hangat",
    layout: "Split Kanan",
    description: "Nuansa kayu gelap & oranye hangat, panel kanan.",
    bg: "linear-gradient(150deg, #1a110b, #2b1c12)",
    accent: "#fb923c",
    text: "#fffbeb",
    solid: "#1A110B",
    panel: "#281910",
    border: "#FB923C",
  },
  {
    id: "MINIMALIS_SIANG",
    name: "Minimalis Terang",
    layout: "Split Kiri",
    description: "Latar terang kontras tinggi untuk ruangan bercahaya.",
    bg: "linear-gradient(150deg, #f1f5f9, #e2e8f0)",
    accent: "#0f766e",
    text: "#0f172a",
    solid: "#F1F5F9",
    panel: "#FFFFFF",
    border: "#D97706",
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
    solid: "#090F24",
    panel: "#111B3D",
    border: "#FDE047",
  },
  {
    id: "MONOKROM_KONTRAS",
    name: "Monokrom Kontras",
    layout: "Banner + Grid",
    description: "Hitam pekat & kuning tegas untuk jarak pandang jauh.",
    bg: "linear-gradient(150deg, #000000, #111111)",
    accent: "#facc15",
    text: "#ffffff",
    solid: "#000000",
    panel: "#111111",
    border: "#FFFFFF",
  },
  {
    id: "SINEMATIK",
    name: "Sinematik Masjid",
    layout: "Layar Penuh",
    description: "Foto layar penuh, header atas, dan bar jadwal shalat di bawah.",
    bg: "linear-gradient(150deg, #0b1e2a, #1e3a4a)",
    accent: "#f59e0b",
    text: "#ffffff",
    solid: "#0B1E2A",
    panel: "#F8FAFC",
    border: "#F59E0B",
    template: "hero",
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
    const [configs, background, focusBackground, theme, lowPower, countdown] = await Promise.all([
      apiGet<DisplayConfig[]>("/display/config"),
      apiGet<DisplayBackground>("/display/background"),
      apiGet<FocusBackground>("/display/focus-background"),
      apiGet<DisplayTheme>("/display/theme"),
      apiGet<LowPowerConfig>("/display/low-power"),
      apiGet<CountdownWording>("/display/countdown-wording"),
    ]);
    return { configs, background, focusBackground, theme, lowPower, countdown };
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
  const [focusBackground, setFocusBackground] = useState<FocusBackground>({
    opacityPercent: 40,
    panelOpacityPercent: 100,
    imageVersion: null,
    imageUrl: null,
  });
  const [focusOpacity, setFocusOpacity] = useState(40);
  const [focusPanelOpacity, setFocusPanelOpacity] = useState(100);
  const [focusFile, setFocusFile] = useState<File | null>(null);
  const [testingFocus, setTestingFocus] = useState(false);
  const [tab, setTab] = useState<DisplayTab>("theme-bg");
  const [lowPower, setLowPower] = useState<LowPowerConfig>({
    enabled: false,
    startTime: "00:00",
    durationMinutes: 360,
    dimPercent: 30,
  });
  const [countdown, setCountdown] = useState<CountdownWording>(DEFAULT_COUNTDOWN_WORDING);
  const fileInput = useRef<HTMLInputElement>(null);
  const focusFileInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!data) return;
    setConfigs(normalize(data.configs));
    setThemeId(data.theme.themeId);
    setMode(data.background.mode);
    setColor(data.background.color);
    setDim(data.background.dimPercent);
    setImageUrl(data.background.imageUrl ?? null);
    setImageVersion(data.background.imageVersion ?? null);
    setFocusBackground(data.focusBackground);
    setFocusOpacity(data.focusBackground.opacityPercent);
    setFocusPanelOpacity(data.focusBackground.panelOpacityPercent);
    setLowPower(data.lowPower);
    setCountdown(data.countdown);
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

  async function saveCountdown(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("countdown");
    try {
      const saved = await apiPut<CountdownWording>("/display/countdown-wording", countdown);
      setCountdown(saved);
      show("success", "Wording mode fokus disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  function resetCountdown(kind: CountdownKind) {
    setCountdown((current) => ({ ...current, [kind]: DEFAULT_COUNTDOWN_WORDING[kind] }));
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

  async function saveFocusOpacity(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy("focus-bg");
    try {
      const saved = await apiPut<FocusBackground>("/display/focus-background", {
        opacityPercent: focusOpacity,
        panelOpacityPercent: focusPanelOpacity,
      });
      setFocusBackground(saved);
      setFocusOpacity(saved.opacityPercent);
      setFocusPanelOpacity(saved.panelOpacityPercent);
      show("success", "Opacity background fokus disimpan.");
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function uploadFocusImage() {
    if (!focusFile) return;
    setBusy("focus-upload");
    try {
      const saved = await apiUpload<FocusBackground>("/display/focus-background/image", focusFile);
      setFocusBackground(saved);
      setFocusOpacity(saved.opacityPercent);
      setFocusPanelOpacity(saved.panelOpacityPercent);
      setFocusFile(null);
      if (focusFileInput.current) focusFileInput.current.value = "";
      show("success", "Background fokus diunggah.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeFocusImage() {
    if (!window.confirm("Hapus background fokus dan kembali ke solid tema?")) return;
    setBusy("focus-delete");
    try {
      const saved = await apiDelete<FocusBackground>("/display/focus-background/image");
      setFocusBackground(saved);
      show("success", "Background fokus dihapus; layar kembali solid.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function testFocus(kind: CountdownKind, copy: CountdownCopy) {
    setTestingFocus(true);
    try {
      const result = await apiPost<FocusPreviewResponse>("/display/focus-preview", {
        state: FOCUS_STATE_BY_KIND[kind],
        copy,
        opacityPercent: focusOpacity,
        panelOpacityPercent: focusPanelOpacity,
      });
      show("success", `Sampel slide fokus tampil di TV selama ${result.durationSeconds} detik.`);
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setTestingFocus(false);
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

  const countdownPreviewTheme = {
    name: activePreset.name,
    solid: activePreset.solid,
    panel: activePreset.panel,
    border: activePreset.border,
    text: activePreset.text,
  };

  return (
    <div className="page-stack">
      <PageHeader
        title="Tampilan TV"
        description="Atur tema, wording countdown, latar belakang, slide, durasi, dan urutan. Perubahan berlaku pada TV tanpa restart."
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<DisplayTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "theme-bg", label: "Tema & Latar" },
          { id: "countdown", label: "Countdown" },
          { id: "focus-bg", label: "Latar Fokus" },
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
                    <Badge tone={preset.isLight ? "amber" : preset.template === "hero" ? "blue" : "neutral"}>
                      {preset.layout}
                    </Badge>
                  </div>
                  <p className="muted small">{preset.description}</p>
                </div>
              </label>
            ))}
          </div>
          {activePreset.template === "hero" && mode !== "IMAGE" ? (
            <p className="muted small">
              Tema ini paling optimal dengan mode <strong>Gambar</strong>. Unggah foto masjid pada
              panel latar di bawah agar komponen terbaca seperti contoh.
            </p>
          ) : null}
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
            <div className={`tv-preview ${activePreset.template === "hero" ? "hero" : ""}`.trim()} style={previewStyle}>
              {mode !== "THEME" ? (
                <div className="tv-preview-dim" style={{ background: `rgba(0, 0, 0, ${dim / 100})` }} />
              ) : null}
              {activePreset.template === "hero" ? (
                <TvHeroPreview />
              ) : (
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
              )}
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

      {tab === "countdown" ? (
        <CountdownWordingEditor
          value={countdown}
          previewTheme={countdownPreviewTheme}
          busy={busy === "countdown"}
          onChange={setCountdown}
          onReset={resetCountdown}
          onSave={saveCountdown}
          onTest={testFocus}
          testing={testingFocus}
        />
      ) : null}

      {tab === "focus-bg" ? (
        <form onSubmit={saveFocusOpacity} className="page-stack">
          <Card
            title="Latar Fokus Full-Screen"
            description="Background hanya untuk layar fokus Pre-Azan, Azan, Khutbah, dan Shalat Jumat. Tanpa gambar, layar memakai solid warna tema."
          >
            <div className="background-controls">
              {focusBackground.imageUrl ? (
                <div className="image-current">
                  <img src={focusBackground.imageUrl} alt="Background fokus saat ini" />
                  <div>
                    <strong>Gambar fokus tersimpan</strong>
                    <span className="muted small">Versi {focusBackground.imageVersion ?? "—"}</span>
                  </div>
                  <Button
                    variant="danger"
                    size="small"
                    onClick={removeFocusImage}
                    disabled={busy !== null}
                  >
                    Hapus
                  </Button>
                </div>
              ) : (
                <p className="muted small">
                  Belum ada gambar. Layar fokus memakai solid tema. Unggah JPEG, PNG, atau WebP
                  maksimal 8 MB.
                </p>
              )}
              <div className="upload-row">
                <input
                  ref={focusFileInput}
                  className="input file-input"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  onChange={(event) => setFocusFile(event.target.files?.[0] ?? null)}
                />
                <Button
                  type="button"
                  onClick={uploadFocusImage}
                  disabled={!focusFile || busy !== null}
                >
                  {busy === "focus-upload" ? "Mengunggah..." : "Unggah background"}
                </Button>
              </div>
              <label className="field">
                <span className="field-label">Opacity background · {focusOpacity}%</span>
                <input
                  className="range-input"
                  type="range"
                  min={0}
                  max={100}
                  step={5}
                  value={focusOpacity}
                  onChange={(event) => setFocusOpacity(Number(event.target.value))}
                />
                <span className="field-hint">
                  0% = solid tema, 100% = gambar penuh di belakang kartu fokus.
                </span>
              </label>
              <label className="field">
                <span className="field-label">Opacity panel tengah · {focusPanelOpacity}%</span>
                <input
                  className="range-input"
                  type="range"
                  min={0}
                  max={100}
                  step={5}
                  value={focusPanelOpacity}
                  onChange={(event) => setFocusPanelOpacity(Number(event.target.value))}
                />
                <span className="field-hint">
                  100% = kartu solid; turunkan untuk melihat background di area tengah.
                </span>
              </label>
              <div className="form-actions">
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => testFocus("preAzan", countdown.preAzan)}
                  disabled={busy !== null || testingFocus}
                >
                  {testingFocus ? "Mengirim..." : "Tes di TV"}
                </Button>
                <Button type="submit" disabled={busy !== null || testingFocus}>
                  {busy === "focus-bg" ? "Menyimpan..." : "Simpan opacity"}
                </Button>
                <Badge tone={focusBackground.imageUrl ? "blue" : "neutral"}>
                  {focusBackground.imageUrl ? "GAMBAR" : "SOLID"}
                </Badge>
              </div>
            </div>
          </Card>
        </form>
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
          <li>Background berlaku global; countdown pra-azan/pra-iqamah memakai layar solid tema dan kartu ornamen.</li>
          <li>Layar waktu azan/iqamah, recovery, khutbah/shalat Jumat, dan overlay QR tetap memakai panel gelap.</li>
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
