import { useMemo, useRef, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import {
  formatDate,
  formatDateTime,
  formatTimeRange,
  pengajianStatus,
  todayIso,
} from "../lib/format";
import type { DisplayResolution, PengajianEvent, PengajianList } from "../lib/types";
import {
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorState,
  Field,
  InlineNotice,
  Loading,
  Notice,
  PageHeader,
} from "../components/ui";

const ACCEPTED_BANNER_TYPES = ["image/jpeg", "image/png", "image/webp"];
const MAX_BANNER_BYTES = 8 * 1024 * 1024;
// Mirrors PengajianBannerPolicy on the server: any resolution, 16:9 ratio only.
const SIXTEEN_NINE_RATIO = 16 / 9;
const RATIO_TOLERANCE = 0.02;
const MIN_BANNER_WIDTH = 320;
const MIN_BANNER_HEIGHT = 180;

function formatRatio(ratio: number): string {
  return `${ratio.toFixed(2).replace(".", ",")}:1`;
}

function bannerRatioError(size: ImageSize): string | null {
  if (size.width < MIN_BANNER_WIDTH || size.height < MIN_BANNER_HEIGHT) {
    return `Gambar terlalu kecil (${size.width}×${size.height}). Minimal ${MIN_BANNER_WIDTH}×${MIN_BANNER_HEIGHT} dengan rasio 16:9.`;
  }
  if (Math.abs(size.width / size.height - SIXTEEN_NINE_RATIO) > RATIO_TOLERANCE) {
    return `Rasio gambar ${size.width}×${size.height} (${formatRatio(size.width / size.height)}) tidak didukung. TV masjid 16:9 — unggah banner rasio 16:9 (mis. 1920×1080, 1280×720, 3840×2160).`;
  }
  return null;
}

interface Editor {
  item: PengajianEvent | null;
  title: string;
  date: string;
  startTime: string;
  endTime: string;
  focusMode: boolean;
  isEnabled: boolean;
}

interface PengajianData {
  events: PengajianEvent[];
  resolution: DisplayResolution | null;
}

interface ImageSize {
  width: number;
  height: number;
}

function newEditor(): Editor {
  return {
    item: null,
    title: "",
    date: todayIso(),
    startTime: "",
    endTime: "",
    focusMode: false,
    isEnabled: true,
  };
}

async function readImageSize(file: File): Promise<ImageSize> {
  if (typeof createImageBitmap === "function") {
    try {
      const bitmap = await createImageBitmap(file);
      const size = { width: bitmap.width, height: bitmap.height };
      bitmap.close();
      return size;
    } catch {
      // Fall through to the <img> based decoder below.
    }
  }
  return new Promise<ImageSize>((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const image = new Image();
    image.onload = () => {
      URL.revokeObjectURL(url);
      resolve({ width: image.naturalWidth, height: image.naturalHeight });
    };
    image.onerror = () => {
      URL.revokeObjectURL(url);
      reject(new Error("Gambar tidak dapat dibaca."));
    };
    image.src = url;
  });
}

export function PengajianPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<PengajianData>(async () => {
    const [events, resolution] = await Promise.all([
      apiGet<PengajianList>("/pengajian"),
      apiGet<DisplayResolution>("/system/display").catch(() => null),
    ]);
    return { events: events.items, resolution };
  }, []);
  const [editor, setEditor] = useState<Editor>(newEditor);
  const [bannerFile, setBannerFile] = useState<File | null>(null);
  const [bannerSize, setBannerSize] = useState<ImageSize | null>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const formFileInput = useRef<HTMLInputElement>(null);
  const listFileInput = useRef<HTMLInputElement>(null);
  const listFileTarget = useRef<PengajianEvent | null>(null);

  const resolution = data?.resolution ?? null;
  const events = useMemo(
    () =>
      [...(data?.events ?? [])].sort(
        (left, right) =>
          left.date.localeCompare(right.date) || left.startTime.localeCompare(right.startTime),
      ),
    [data?.events],
  );

  function resetEditor() {
    setEditor(newEditor());
    setBannerFile(null);
    setBannerSize(null);
    if (formFileInput.current) formFileInput.current.value = "";
  }

  function openEdit(item: PengajianEvent) {
    setEditor({
      item,
      title: item.title,
      date: item.date,
      startTime: item.startTime,
      endTime: item.endTime,
      focusMode: item.focusMode,
      isEnabled: item.isEnabled,
    });
    setBannerFile(null);
    setBannerSize(null);
    if (formFileInput.current) formFileInput.current.value = "";
  }

  function pickBanner(item: PengajianEvent) {
    listFileTarget.current = item;
    listFileInput.current?.click();
  }

  async function validateBanner(file: File): Promise<string | null> {
    if (!ACCEPTED_BANNER_TYPES.includes(file.type)) {
      return "Format banner harus JPEG, PNG, atau WebP.";
    }
    if (file.size > MAX_BANNER_BYTES) {
      return "Ukuran banner maksimal 8 MB.";
    }
    let size: ImageSize;
    try {
      size = await readImageSize(file);
    } catch {
      return "Dimensi gambar tidak dapat dibaca. Pastikan file gambar valid.";
    }
    return bannerRatioError(size);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const title = editor.title.trim();
    if (!title) {
      show("error", "Judul acara wajib diisi.");
      return;
    }
    if (!editor.date) {
      show("error", "Tanggal acara wajib diisi.");
      return;
    }
    if (!editor.startTime || !editor.endTime) {
      show("error", "Waktu mulai dan waktu selesai wajib diisi.");
      return;
    }
    if (editor.endTime <= editor.startTime) {
      show("error", "Waktu selesai harus setelah waktu mulai.");
      return;
    }
    if (bannerFile) {
      const problem = await validateBanner(bannerFile);
      if (problem) {
        show("error", problem);
        return;
      }
    }
    setBusy("save");
    try {
      const body = {
        title,
        date: editor.date,
        startTime: editor.startTime,
        endTime: editor.endTime,
        focusMode: editor.focusMode,
        isEnabled: editor.isEnabled,
      };
      const saved = editor.item
        ? await apiPut<PengajianEvent>(`/pengajian/${editor.item.id}`, body)
        : await apiPost<PengajianEvent>("/pengajian", body);
      if (bannerFile) {
        const form = new FormData();
        form.append("file", bannerFile, bannerFile.name);
        try {
          await apiUploadForm<PengajianEvent>(`/pengajian/${saved.id}/image`, form);
        } catch (cause) {
          resetEditor();
          show("error", `Acara tersimpan, tetapi banner gagal diunggah: ${errorMessage(cause)}`);
          reload();
          return;
        }
      }
      resetEditor();
      show("success", editor.item ? "Acara pengajian diperbarui." : "Acara pengajian ditambahkan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function uploadBannerFor(item: PengajianEvent, file: File) {
    const problem = await validateBanner(file);
    if (problem) {
      show("error", problem);
      return;
    }
    setBusy(`image-${item.id}`);
    try {
      const form = new FormData();
      form.append("file", file, file.name);
      await apiUploadForm<PengajianEvent>(`/pengajian/${item.id}/image`, form);
      show("success", `Banner "${item.title}" diunggah.`);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeBanner(item: PengajianEvent) {
    if (!window.confirm(`Hapus banner "${item.title}"?`)) return;
    setBusy(`image-${item.id}`);
    try {
      await apiDelete<PengajianEvent>(`/pengajian/${item.id}/image`);
      show("success", `Banner "${item.title}" dihapus.`);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeEvent(item: PengajianEvent) {
    if (!window.confirm(`Hapus acara "${item.title}"?`)) return;
    setBusy(`delete-${item.id}`);
    try {
      await apiDelete(`/pengajian/${item.id}`);
      show("success", "Acara pengajian dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  if (loading && !data) return <Loading label="Memuat acara pengajian..." />;
  if (error || !data) {
    return <ErrorState message={error ?? "Data pengajian tidak tersedia."} onRetry={reload} />;
  }

  const resolutionBadge = resolution?.detected
    ? `Resolusi TV: ${resolution.width}×${resolution.height}`
    : "Resolusi TV: belum terdeteksi";

  return (
    <div className="page-stack">
      <PageHeader
        title="Pengajian & Banner Digital"
        description="Atur jadwal pengajian dan banner full-screen rasio 16:9 yang tampil di TV pada rentang waktunya."
        actions={
          <div className="inline-group">
            <Badge tone={resolution?.detected ? "teal" : "amber"}>{resolutionBadge}</Badge>
            <Button variant="secondary" onClick={reload}>Segarkan</Button>
          </div>
        }
      />
      <Notice notice={notice} onClose={clear} />

      {!resolution ? (
        <InlineNotice kind="warning">
          Resolusi TV belum dapat dibaca dari server. Unggah banner tetap dapat dilakukan; rasio
          gambar tetap divalidasi 16:9. Muat ulang halaman atau periksa koneksi ke server SMMS.
        </InlineNotice>
      ) : null}
      {resolution && !resolution.detected ? (
        <InlineNotice kind="info">
          Resolusi TV belum dilaporkan — tidak menghalangi unggah banner. Buka aplikasi SMMS di TV
          sekali agar badge menampilkan resolusi layar
          {resolution.message ? ` (${resolution.message})` : "."}
        </InlineNotice>
      ) : null}
      {resolution?.detected ? (
        <p className="muted small">
          TV masjid 16:9 dengan resolusi {resolution.width}×{resolution.height} px. Banner boleh
          resolusi apa pun asalkan rasionya 16:9; gambar yang lebih besar dikecilkan otomatis ke
          resolusi TV. Terakhir dilaporkan {formatDateTime(resolution.detectedAt)}.
        </p>
      ) : null}

      <Card
        title={editor.item ? "Ubah acara pengajian" : "Tambah acara pengajian"}
        description="Acara dengan banner tampil sebagai slide penuh di TV pada tanggal dan rentang waktunya."
      >
        <form className="stack" onSubmit={save}>
          <div className="form-grid two">
            <Field label="Judul acara">
              <input
                className="input"
                value={editor.title}
                onChange={(event) => setEditor({ ...editor, title: event.target.value })}
                placeholder="Kajian Rutin Ahad"
              />
            </Field>
            <Field label="Tanggal">
              <input
                className="input"
                type="date"
                value={editor.date}
                onChange={(event) => setEditor({ ...editor, date: event.target.value })}
              />
            </Field>
          </div>
          <div className="form-grid two">
            <Field label="Waktu mulai">
              <input
                className="input"
                type="time"
                value={editor.startTime}
                onChange={(event) => setEditor({ ...editor, startTime: event.target.value })}
              />
            </Field>
            <Field label="Waktu selesai" hint="Harus setelah waktu mulai.">
              <input
                className="input"
                type="time"
                value={editor.endTime}
                onChange={(event) => setEditor({ ...editor, endTime: event.target.value })}
              />
            </Field>
          </div>
          <div className="form-grid two">
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={editor.focusMode}
                onChange={(event) => setEditor({ ...editor, focusMode: event.target.checked })}
              />
              <span>
                <strong>Mode focus</strong>
                <span className="muted small">
                  {" "}
                  Banner tampil eksklusif dan mengambil alih layar selama rentang waktu acara.
                </span>
              </span>
            </label>
            <label className="checkbox-row">
              <input
                type="checkbox"
                checked={editor.isEnabled}
                onChange={(event) => setEditor({ ...editor, isEnabled: event.target.checked })}
              />
              <span>
                <strong>Aktifkan</strong>
                <span className="muted small"> Nonaktifkan untuk menyimpan tanpa menayangkan.</span>
              </span>
            </label>
          </div>
          <Field
            label="Banner"
            hint="JPEG, PNG, atau WebP maksimal 8 MB, rasio 16:9 (mis. 1920×1080, 1280×720, 3840×2160). Resolusi lain yang rasionya 16:9 tetap diterima; server memvalidasi rasio."
          >
            <input
              ref={formFileInput}
              className="input file-input"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              disabled={busy !== null}
              onChange={(event) => {
                const file = event.target.files?.[0] ?? null;
                setBannerFile(file);
                setBannerSize(null);
                if (file) {
                  void readImageSize(file).then(setBannerSize).catch(() => setBannerSize(null));
                }
              }}
            />
            {bannerFile && bannerSize ? (
              <span className="field-hint">
                Ukuran terpilih: {bannerSize.width}×{bannerSize.height} px (
                {bannerRatioError(bannerSize) === null
                  ? "rasio 16:9 ✓"
                  : "rasio belum 16:9 — unggahan akan ditolak"}
                )
              </span>
            ) : null}
          </Field>
          <div className="form-actions">
            <Button type="submit" disabled={busy !== null}>
              {busy === "save" ? "Menyimpan..." : editor.item ? "Simpan perubahan" : "Tambah acara"}
            </Button>
            {editor.item ? (
              <Button variant="ghost" onClick={resetEditor} disabled={busy !== null}>
                Batal
              </Button>
            ) : null}
          </div>
        </form>
      </Card>

      <Card
        title="Daftar acara pengajian"
        description={`${events.length} acara, diurutkan dari tanggal paling awal.`}
      >
        {events.length === 0 ? (
          <EmptyState
            title="Belum ada acara pengajian"
            description="Tambahkan acara beserta banner agar tampil di TV sesuai jadwalnya."
          />
        ) : (
          <div className="media-slides">
            {events.map((item) => {
              const status = pengajianStatus(item);
              const bannerSrc =
                item.imageUrl ??
                (item.hasImage
                  ? `/api/v1/pengajian/${item.id}/image?v=${item.imageVersion ?? 0}`
                  : null);
              const uploading = busy === `image-${item.id}`;
              return (
                <article className="media-slide-card" key={item.id}>
                  <div className="media-slide-head">
                    <div>
                      <div className="inline-group">
                        <Badge tone={status.tone}>{status.label}</Badge>
                        {item.focusMode ? <Badge tone="amber">Mode focus</Badge> : null}
                      </div>
                      <h3>{item.title}</h3>
                      <p className="muted small">
                        {formatDate(item.date)} · {formatTimeRange(item.startTime, item.endTime)}
                      </p>
                    </div>
                    <div className="actions-cell">
                      <Button
                        variant="secondary"
                        size="small"
                        onClick={() => pickBanner(item)}
                        disabled={busy !== null}
                      >
                        {item.hasImage ? "Ganti banner" : "Unggah banner"}
                      </Button>
                      <Button
                        variant="ghost"
                        size="small"
                        onClick={() => removeBanner(item)}
                        disabled={busy !== null || !item.hasImage}
                      >
                        Hapus banner
                      </Button>
                      <Button
                        variant="ghost"
                        size="small"
                        onClick={() => openEdit(item)}
                        disabled={busy !== null}
                      >
                        Edit
                      </Button>
                      <Button
                        variant="danger"
                        size="small"
                        onClick={() => removeEvent(item)}
                        disabled={busy !== null}
                      >
                        Hapus acara
                      </Button>
                    </div>
                  </div>
                  <div className="image-current">
                    {bannerSrc ? (
                      <img src={bannerSrc} alt={`Banner ${item.title}`} />
                    ) : null}
                    <div>
                      <strong>{bannerSrc ? "Banner tayang" : "Belum ada banner"}</strong>
                      <span className="muted small">
                        {bannerSrc
                          ? `Versi ${item.imageVersion ?? "—"}`
                          : "Unggah banner agar slide ini tampil di TV."}
                      </span>
                    </div>
                    {uploading ? <span className="muted small">Mengunggah...</span> : null}
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </Card>

      <input
        ref={listFileInput}
        type="file"
        accept="image/jpeg,image/png,image/webp"
        style={{ display: "none" }}
        onChange={(event) => {
          const file = event.target.files?.[0];
          const target = listFileTarget.current;
          if (file && target) void uploadBannerFor(target, file);
          event.target.value = "";
        }}
      />
    </div>
  );
}
