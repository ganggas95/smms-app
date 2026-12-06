import { useEffect, useRef, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPatch, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { Mosque } from "../lib/types";
import { Button, Card, ErrorState, Field, FormActions, Loading, Notice, PageHeader } from "../components/ui";

const TIMEZONES = [
  { value: "Asia/Jakarta", label: "WIB · Asia/Jakarta" },
  { value: "Asia/Makassar", label: "WITA · Asia/Makassar" },
  { value: "Asia/Jayapura", label: "WIT · Asia/Jayapura" },
];

type MosqueForm = Omit<Mosque, "id" | "createdAt" | "updatedAt" | "logoPath">;

const EMPTY: MosqueForm = {
  name: "",
  address: "",
  village: "",
  district: "",
  regency: "",
  province: "",
  latitude: null,
  longitude: null,
  timezone: "Asia/Makassar",
  contact: "",
  hijriOffsetDays: 0,
};

export function MosquePage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<Mosque>(() => apiGet("/mosque/profile"), []);
  const [form, setForm] = useState<MosqueForm>(EMPTY);
  const [busy, setBusy] = useState(false);
  const [logoFile, setLogoFile] = useState<File | null>(null);
  const [logoBusy, setLogoBusy] = useState<"upload" | "delete" | null>(null);
  const logoInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (data) {
      setForm({
        name: data.name,
        address: data.address ?? "",
        village: data.village ?? "",
        district: data.district ?? "",
        regency: data.regency ?? "",
        province: data.province ?? "",
        latitude: data.latitude,
        longitude: data.longitude,
        timezone: data.timezone,
        contact: data.contact ?? "",
        hijriOffsetDays: data.hijriOffsetDays,
      });
    }
  }, [data]);

  function update<K extends keyof MosqueForm>(key: K, value: MosqueForm[K]) {
    setForm((current) => ({ ...current, [key]: value }));
  }

  async function uploadLogo() {
    if (!logoFile) {
      show("error", "Pilih file logo terlebih dahulu.");
      return;
    }
    if (logoFile.size > 2 * 1024 * 1024) {
      show("error", "Ukuran logo maksimal 2 MB.");
      return;
    }
    setLogoBusy("upload");
    try {
      const body = new FormData();
      body.append("file", logoFile, logoFile.name);
      await apiUploadForm<Mosque>("/mosque/logo", body);
      setLogoFile(null);
      if (logoInputRef.current) logoInputRef.current.value = "";
      show("success", "Logo masjid berhasil diunggah.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setLogoBusy(null);
    }
  }

  async function deleteLogo() {
    if (!data?.logoPath) return;
    if (!window.confirm("Hapus logo masjid?")) return;
    setLogoBusy("delete");
    try {
      await apiDelete("/mosque/logo");
      show("success", "Logo masjid dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setLogoBusy(null);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!form.name.trim()) {
      show("error", "Nama masjid wajib diisi.");
      return;
    }
    setBusy(true);
    try {
      await apiPatch<Mosque>("/mosque/profile", {
        ...form,
        name: form.name.trim(),
        address: blankToNull(form.address),
        village: blankToNull(form.village),
        district: blankToNull(form.district),
        regency: blankToNull(form.regency),
        province: blankToNull(form.province),
        contact: blankToNull(form.contact),
      });
      show("success", "Profil masjid berhasil disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat profil masjid..." />;
  if (error || !data) return <ErrorState message={error ?? "Profil tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Data Masjid"
        description="Identitas, logo, lokasi, dan zona waktu yang dipakai TV serta sinkronisasi."
      />
      <Notice notice={notice} onClose={clear} />
      <form onSubmit={submit} className="page-stack">
        <Card title="Identitas" description="Nama ini tampil di layar TV dan dashboard.">
          <div className="form-grid two">
            <Field label="Nama masjid">
              <input className="input" value={form.name} onChange={(event) => update("name", event.target.value)} />
            </Field>
            <Field label="Kontak" hint="Nomor HP atau email takmir.">
              <input className="input" value={form.contact ?? ""} onChange={(event) => update("contact", event.target.value)} />
            </Field>
          </div>
          <Field label="Alamat">
            <input className="input" value={form.address ?? ""} onChange={(event) => update("address", event.target.value)} />
          </Field>
          <div className="form-grid three">
            <Field label="Desa/Kelurahan">
              <input className="input" value={form.village ?? ""} onChange={(event) => update("village", event.target.value)} />
            </Field>
            <Field label="Kecamatan">
              <input className="input" value={form.district ?? ""} onChange={(event) => update("district", event.target.value)} />
            </Field>
            <Field label="Kabupaten/Kota">
              <input className="input" value={form.regency ?? ""} onChange={(event) => update("regency", event.target.value)} />
            </Field>
          </div>
          <Field label="Provinsi">
            <input className="input" value={form.province ?? ""} onChange={(event) => update("province", event.target.value)} />
          </Field>
        </Card>

        <Card title="Lokasi & waktu" description="Timezone harus sama dengan kota pada provider sync.">
          <div className="form-grid three">
            <Field label="Latitude" hint="Opsional, -90 sampai 90.">
              <input
                className="input"
                type="number"
                step="0.000001"
                value={form.latitude ?? ""}
                onChange={(event) => update("latitude", numberOrNull(event.target.value))}
              />
            </Field>
            <Field label="Longitude" hint="Opsional, -180 sampai 180.">
              <input
                className="input"
                type="number"
                step="0.000001"
                value={form.longitude ?? ""}
                onChange={(event) => update("longitude", numberOrNull(event.target.value))}
              />
            </Field>
            <Field label="Zona waktu">
              <select className="input" value={form.timezone} onChange={(event) => update("timezone", event.target.value)}>
                {TIMEZONES.map((zone) => <option key={zone.value} value={zone.value}>{zone.label}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Offset Hijriah" hint="Geser tanggal Hijriah antara -2 dan +2 hari.">
            <input
              className="input"
              type="number"
              min={-2}
              max={2}
              value={form.hijriOffsetDays}
              onChange={(event) => update("hijriOffsetDays", Number(event.target.value))}
            />
          </Field>
          <p className="muted small">
            Logo dikelola sebagai file gambar dan tampil di kiri nama serta alamat masjid pada layar TV.
          </p>
        </Card>

        <Card title="Logo masjid" description="PNG transparan disarankan. Maksimal 2 MB; logo ditampilkan di header layar TV.">
          <div className="logo-editor">
            {data.logoPath ? (
              <div className="logo-preview">
                <img src={`/api/v1/mosque/logo?v=${data.updatedAt}`} alt="Logo masjid" />
              </div>
            ) : (
              <div className="logo-preview empty">Belum ada logo</div>
            )}
            <div className="stack">
              <Field label="Unggah file logo" hint="PNG, JPG, atau WebP. File akan diperkecil dan disimpan sebagai PNG.">
                <input
                  ref={logoInputRef}
                  className="input file-input"
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  onChange={(event) => setLogoFile(event.target.files?.[0] ?? null)}
                />
              </Field>
              <div className="form-actions">
                <Button onClick={() => void uploadLogo()} disabled={!logoFile || logoBusy !== null}>
                  {logoBusy === "upload" ? "Mengunggah..." : "Unggah logo"}
                </Button>
                {data.logoPath ? (
                  <Button variant="danger" onClick={() => void deleteLogo()} disabled={logoBusy !== null}>
                    {logoBusy === "delete" ? "Menghapus..." : "Hapus logo"}
                  </Button>
                ) : null}
              </div>
            </div>
          </div>
        </Card>

        <FormActions>
          <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan profil"}</Button>
          <Button variant="secondary" onClick={reload} disabled={busy}>Muat ulang</Button>
        </FormActions>
      </form>
    </div>
  );
}

function blankToNull(value: string | null): string | null {
  const trimmed = value?.trim() ?? "";
  return trimmed ? trimmed : null;
}

function numberOrNull(value: string): number | null {
  if (!value.trim()) return null;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}
