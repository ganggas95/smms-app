import { useEffect, useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import { Link } from "../lib/router";
import type { FridayConfig, FridayService, MediaAsset, MediaAssetList, Officer } from "../lib/types";
import { FRIDAY_ROLES, ROLE_LABEL, formatDate, nextFridayIso, todayIso } from "../lib/format";
import { AudioMultiSelect } from "../components/AudioMultiSelect";
import { Badge, Button, Card, EmptyState, ErrorState, Field, InlineNotice, Loading, Modal, Notice, PageHeader, Tabs, Toolbar } from "../components/ui";

type FridayTab = "schedule" | "config";

const TARHIM_CATEGORY = "TARHIM";

function isTarhim(asset: MediaAsset): boolean {
  return asset.category?.toUpperCase() === TARHIM_CATEGORY;
}

interface FridayData {
  services: { items: FridayService[] };
  officers: Officer[];
  audioAssets: MediaAsset[];
  config: FridayConfig;
}

interface Editor {
  item: FridayService | null;
  date: string;
  topic: string;
  notes: string;
  roles: Record<string, string>;
}

export function FridayPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<FridayData>(async () => {
    const [services, officers, assets, config] = await Promise.all([
      apiGet<{ items: FridayService[] }>(`/friday-services?from=${todayIso()}&limit=20`),
      apiGet<Officer[]>("/officers"),
      apiGet<MediaAssetList>("/media/assets?kind=AUDIO"),
      apiGet<FridayConfig>("/friday/config"),
    ]);
    return { services, officers, audioAssets: assets.items, config };
  }, []);
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);
  const [config, setConfig] = useState<FridayConfig>({
    enabled: true,
    audioEnabled: false,
    audioAssetId: null,
    audioLeadMinutes: 15,
    audioLoop: false,
    mainAudioEnabled: false,
    mainAudioAssetId: null,
    mainAudioLeadMinutes: 30,
    mainAudioLoop: true,
    preAzanSeconds: 60,
    azanMinutes: 15,
    khutbahMinutes: 20,
    shalatMinutes: 10,
    audioAssetIds: [],
    mainAudioAssetIds: [],
  });
  const [configBusy, setConfigBusy] = useState(false);
  const [tab, setTab] = useState<FridayTab>("schedule");

  useEffect(() => {
    if (!data) return;
    const audioAssetIds = data.config.audioAssetIds?.length
      ? data.config.audioAssetIds
      : data.config.audioAssetId
        ? [data.config.audioAssetId]
        : [];
    const mainAudioAssetIds = data.config.mainAudioAssetIds?.length
      ? data.config.mainAudioAssetIds
      : data.config.mainAudioAssetId
        ? [data.config.mainAudioAssetId]
        : [];
    setConfig({ ...data.config, audioAssetIds, mainAudioAssetIds });
  }, [data]);

  const activeOfficers = (data?.officers ?? []).filter((officer) => officer.isActive);
  const tarhimAssets = (data?.audioAssets ?? []).filter(isTarhim);
  const otherAudioAssets = (data?.audioAssets ?? []).filter((asset) => !isTarhim(asset));
  const selectedAudio = data?.audioAssets.find(
    (asset) => asset.id === (config.audioAssetIds ?? [])[0],
  );
  const selectedMainAudio = data?.audioAssets.find(
    (asset) => asset.id === (config.mainAudioAssetIds ?? [])[0],
  );
  const mainAudioCandidates = [...(data?.audioAssets ?? [])].sort((left, right) => {
    const rank = (asset: MediaAsset) => asset.category === "QURAN"
      ? 0
      : asset.category === "TILAWAH"
        ? 1
        : isTarhim(asset)
          ? 3
          : 2;
    return rank(left) - rank(right);
  });

  function toggleMainAudio(enabled: boolean) {
    setConfig((current) => ({
      ...current,
      mainAudioEnabled: enabled,
      mainAudioAssetIds: enabled && (current.mainAudioAssetIds ?? []).length === 0
        ? [mainAudioCandidates[0]?.id ?? ""].filter(Boolean)
        : (current.mainAudioAssetIds ?? []),
    }));
  }

  function toggleFridayAudio(enabled: boolean) {
    setConfig((current) => ({
      ...current,
      audioEnabled: enabled,
      // Tarhim is the usual Friday priority audio; preselect the first one when enabling.
      audioAssetIds: enabled && (current.audioAssetIds ?? []).length === 0
        ? [tarhimAssets[0]?.id ?? ""].filter(Boolean)
        : (current.audioAssetIds ?? []),
    }));
  }

  function openCreate() {
    const roles: Record<string, string> = {};
    FRIDAY_ROLES.forEach((role) => { roles[role] = ""; });
    setEditor({ item: null, date: nextFridayIso(), topic: "", notes: "", roles });
  }

  function openEdit(item: FridayService) {
    const roles: Record<string, string> = {};
    FRIDAY_ROLES.forEach((role) => {
      roles[role] = item.assignments.find((assignment) => assignment.role === role)?.officerId ?? "";
    });
    setEditor({
      item,
      date: item.date,
      topic: item.khutbahTopic ?? "",
      notes: item.notes ?? "",
      roles,
    });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.date) {
      show("error", "Tanggal Jumat wajib diisi.");
      return;
    }
    setBusy(true);
    try {
      const body = {
        date: editor.date,
        khutbahTopic: editor.topic.trim() || null,
        notes: editor.notes.trim() || null,
        assignments: Object.fromEntries(
          FRIDAY_ROLES.map((role) => [role, editor.roles[role] || null]),
        ),
      };
      if (editor.item) {
        await apiPut<FridayService>(`/friday-services/${editor.item.id}`, body);
        show("success", "Jadwal Jumat diperbarui.");
      } else {
        await apiPost<FridayService>("/friday-services", body);
        show("success", "Jadwal Jumat ditambahkan.");
      }
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function saveConfig() {
    if (config.audioEnabled && (config.audioAssetIds ?? []).length === 0) {
      show("error", "Pilih audio tarhim atau nonaktifkan audio prioritas Jumat.");
      return;
    }
    if (config.audioEnabled && (config.audioLeadMinutes < 1 || config.audioLeadMinutes > 60)) {
      show("error", "Waktu mulai audio prioritas Jumat harus 1–60 menit sebelum azan.");
      return;
    }
    if (config.mainAudioEnabled && (config.mainAudioAssetIds ?? []).length === 0) {
      show("error", "Pilih audio utama Jumat atau nonaktifkan audio utama.");
      return;
    }
    if (config.mainAudioEnabled && (config.mainAudioLeadMinutes < 1 || config.mainAudioLeadMinutes > 60)) {
      show("error", "Waktu mulai audio utama Jumat harus 1–60 menit sebelum azan.");
      return;
    }
    if (config.mainAudioEnabled && config.audioEnabled &&
      config.mainAudioLeadMinutes <= config.audioLeadMinutes) {
      show("error", "Audio utama harus mulai lebih awal dari audio prioritas Jumat.");
      return;
    }
    setConfigBusy(true);
    try {
      const audioAssetIds = config.audioAssetIds ?? [];
      const mainAudioAssetIds = config.mainAudioAssetIds ?? [];
      const payload: FridayConfig = {
        ...config,
        audioAssetIds,
        mainAudioAssetIds,
        audioAssetId: audioAssetIds[0] ?? null,
        mainAudioAssetId: mainAudioAssetIds[0] ?? null,
      };
      const saved = await apiPut<FridayConfig>("/friday/config", payload);
      setConfig(saved);
      show("success", "Pengaturan Jumat disimpan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setConfigBusy(false);
    }
  }

  async function remove(item: FridayService) {
    if (!window.confirm(`Hapus jadwal Jumat ${item.date}?`)) return;
    setBusy(true);
    try {
      await apiDelete(`/friday-services/${item.id}`);
      show("success", "Jadwal Jumat dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat jadwal Jumat..." />;
  if (error || !data) return <ErrorState message={error ?? "Jadwal Jumat tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Jadwal Jumat"
        description="Kelola khutbah dan petugas Jumat. Jadwal hari ini tampil di TV."
        actions={<Button onClick={openCreate}>Tambah jadwal</Button>}
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<FridayTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "schedule", label: "Jadwal Jumat", badge: data.services.items.length },
          { id: "config", label: "Pengaturan Jumat", badge: config.enabled ? "Aktif" : "Nonaktif" },
        ]}
      />

      {tab === "config" ? (
      <Card
        title="Pengaturan Jumat"
        description="Hari Jumat memakai jadwal Zuhur sebagai waktu azan. Alur fokus: Pre-Azan singkat, Azan, Khutbah, lalu Shalat Jumat. Semua durasi dapat diatur; tidak ada iqamah/recovery Jumat."
      >
        <div className="stack">
          <label className="checkbox-row">
            <input type="checkbox" checked={config.enabled} onChange={(event) => setConfig({ ...config, enabled: event.target.checked })} />
            <span>Aktifkan alur khusus Jumat (tanpa iqamah)</span>
          </label>
          <div className="form-grid two">
            <Field label="Durasi pre-azan (detik)" hint="30–60 detik; menampilkan Muazin.">
              <input
                className="input"
                type="number"
                min={30}
                max={60}
                value={config.preAzanSeconds}
                onChange={(event) => setConfig({ ...config, preAzanSeconds: Number(event.target.value) })}
              />
            </Field>
            <Field label="Durasi azan (menit)" hint="5–30 menit; satu slide untuk azan pertama, ba’diah, dan azan kedua.">
              <input
                className="input"
                type="number"
                min={5}
                max={30}
                value={config.azanMinutes}
                onChange={(event) => setConfig({ ...config, azanMinutes: Number(event.target.value) })}
              />
            </Field>
            <Field label="Durasi khutbah (menit)" hint="15–20 menit; menampilkan Khatib.">
              <input
                className="input"
                type="number"
                min={15}
                max={20}
                value={config.khutbahMinutes}
                onChange={(event) => setConfig({ ...config, khutbahMinutes: Number(event.target.value) })}
              />
            </Field>
            <Field label="Durasi shalat Jumat (menit)" hint="5–10 menit; menampilkan Imam.">
              <input
                className="input"
                type="number"
                min={5}
                max={10}
                value={config.shalatMinutes}
                onChange={(event) => setConfig({ ...config, shalatMinutes: Number(event.target.value) })}
              />
            </Field>
          </div>
          <InlineNotice kind="info">
            Alur fokus: Pre-Azan {config.preAzanSeconds} detik → Azan {config.azanMinutes} menit →
            Khutbah {config.khutbahMinutes} menit → Shalat Jumat {config.shalatMinutes} menit.
            Semua slide memakai full-screen dan petugas tampil otomatis.
          </InlineNotice>
          <div className="divider" />
          {!config.enabled ? (
            <InlineNotice kind="info">
              Aktifkan alur khusus Jumat agar audio utama dan audio prioritas diputar.
            </InlineNotice>
          ) : null}
          <div className="inline-group">
            <h3>Audio utama Jumat</h3>
            <Badge tone={config.mainAudioEnabled ? "teal" : "neutral"}>
              {config.mainAudioEnabled ? "AKTIF" : "NONAKTIF"}
            </Badge>
            <Link className="text-link" to="/audio">Kelola audio →</Link>
          </div>
          <p className="muted small">
            Audio utama diputar lebih awal sebelum tarhim. Saat window audio prioritas (tarhim)
            dimulai, audio utama diganti tarhim; keduanya berhenti tepat saat azan. Jika memilih
            beberapa audio, urutannya diacak dan berlanjut otomatis.
          </p>
          <label className="checkbox-row">
            <input type="checkbox" checked={config.mainAudioEnabled} onChange={(event) => toggleMainAudio(event.target.checked)} />
            <span>Aktifkan audio utama Jumat</span>
          </label>
          <div className="form-grid two">
            <Field
              label="Audio utama"
              hint="Qur'an/Tilawah diurutkan lebih dulu; audio prioritas Jumat tetap tersedia."
            >
              <AudioMultiSelect
                assets={mainAudioCandidates}
                value={config.mainAudioAssetIds ?? []}
                onChange={(mainAudioAssetIds) => setConfig({ ...config, mainAudioAssetIds })}
                title="Audio utama Jumat"
              />
            </Field>
            <Field label="Mulai (menit sebelum azan)" hint="1–60 menit; harus lebih awal dari audio prioritas.">
              <input
                className="input"
                type="number"
                min={1}
                max={60}
                value={config.mainAudioLeadMinutes}
                onChange={(event) => setConfig({ ...config, mainAudioLeadMinutes: Number(event.target.value) })}
              />
            </Field>
          </div>
          <label className="checkbox-row">
            <input type="checkbox" checked={config.mainAudioLoop} onChange={(event) => setConfig({ ...config, mainAudioLoop: event.target.checked })} />
            <span>Ulangi audio utama sampai tarhim/azan</span>
          </label>
          {selectedMainAudio ? (
            <audio
              className="audio-preview"
              controls
              preload="none"
              src={`/api/v1/media/assets/${selectedMainAudio.id}/stream`}
            />
          ) : null}
          <div className="divider" />
          <div className="inline-group">
            <h3>Audio prioritas Jumat (Tarhim)</h3>
            <Badge tone={config.audioEnabled ? "amber" : "neutral"}>
              {config.audioEnabled ? "AKTIF" : "NONAKTIF"}
            </Badge>
            {tarhimAssets.length > 0 ? <Badge tone="teal">{tarhimAssets.length} tarhim</Badge> : null}
            <Link className="text-link" to="/audio">Kelola audio →</Link>
          </div>
          <p className="muted small">
            Tarhim mulai setelah audio utama dan menggantikan audio utama serta audio global pada
            Zuhur Jumat. Audio berhenti tepat saat azan; beberapa file diputar acak dan berlanjut
            otomatis.
          </p>
          {tarhimAssets.length === 0 ? (
            <InlineNotice kind="warning">
              Belum ada audio kategori Tarhim. Unggah atau ubah kategori audio di halaman Audio.
            </InlineNotice>
          ) : null}
          {config.mainAudioEnabled && config.audioEnabled &&
          config.mainAudioLeadMinutes <= config.audioLeadMinutes ? (
            <InlineNotice kind="warning">
              Audio utama harus mulai lebih awal dari audio prioritas. Naikkan menit audio utama
              atau turunkan menit tarhim.
            </InlineNotice>
          ) : null}
          <label className="checkbox-row">
            <input type="checkbox" checked={config.audioEnabled} onChange={(event) => toggleFridayAudio(event.target.checked)} />
            <span>Aktifkan audio prioritas Jumat (tarhim)</span>
          </label>
          <div className="form-grid two">
            <Field
              label="Audio tarhim"
              hint={tarhimAssets.length === 0
                ? "Belum ada audio kategori Tarhim."
                : "Tarhim muncul lebih dulu; audio kategori lain tetap tersedia."}
            >
              <AudioMultiSelect
                assets={[...tarhimAssets, ...otherAudioAssets]}
                value={config.audioAssetIds ?? []}
                onChange={(audioAssetIds) => setConfig({ ...config, audioAssetIds })}
                title="Audio prioritas Jumat (tarhim)"
              />
            </Field>
            <Field label="Mulai (menit sebelum azan)" hint="1–60 menit.">
              <input
                className="input"
                type="number"
                min={1}
                max={60}
                value={config.audioLeadMinutes}
                onChange={(event) => setConfig({ ...config, audioLeadMinutes: Number(event.target.value) })}
              />
            </Field>
          </div>
          <label className="checkbox-row">
            <input type="checkbox" checked={config.audioLoop} onChange={(event) => setConfig({ ...config, audioLoop: event.target.checked })} />
            <span>Ulangi tarhim sampai azan</span>
          </label>
          {selectedAudio ? (
            <audio
              className="audio-preview"
              controls
              preload="none"
              src={`/api/v1/media/assets/${selectedAudio.id}/stream`}
            />
          ) : null}
          <div className="form-actions">
            <Button onClick={saveConfig} disabled={configBusy}>{configBusy ? "Menyimpan..." : "Simpan pengaturan Jumat"}</Button>
          </div>
        </div>
      </Card>
      ) : null}

      {tab === "schedule" ? (
      <Card>
        <Toolbar>
          <Badge tone="neutral">{data.services.items.length} jadwal mendatang</Badge>
          <Button variant="secondary" onClick={reload}>Segarkan</Button>
        </Toolbar>
        {data.services.items.length === 0 ? (
          <EmptyState title="Belum ada jadwal Jumat" description="Tambahkan jadwal agar informasi khatib dan petugas tampil di TV." />
        ) : (
          <div className="friday-list">
            {data.services.items.map((service) => (
              <article className="friday-item" key={service.id}>
                <div className="friday-date">
                  <span>{formatDate(service.date, { weekday: "long", year: undefined })}</span>
                  <strong>{service.date}</strong>
                </div>
                <div className="friday-body">
                  <h3>{service.khutbahTopic || "Tema khutbah belum diisi"}</h3>
                  <div className="role-chips">
                    {FRIDAY_ROLES.map((role) => {
                      const assignment = service.assignments.find((item) => item.role === role);
                      const officer = data.officers.find((item) => item.id === assignment?.officerId);
                      return (
                        <span className="role-chip" key={role}>
                          <span>{ROLE_LABEL[role]}</span>
                          <strong>{officer?.name ?? "Belum ditentukan"}</strong>
                        </span>
                      );
                    })}
                  </div>
                  {service.notes ? <p className="muted small">{service.notes}</p> : null}
                </div>
                <div className="actions-cell">
                  <Button variant="ghost" onClick={() => openEdit(service)}>Ubah</Button>
                  <Button variant="danger" onClick={() => remove(service)} disabled={busy}>Hapus</Button>
                </div>
              </article>
            ))}
          </div>
        )}
      </Card>
      ) : null}

      {editor ? (
        <Modal title={editor.item ? "Ubah jadwal Jumat" : "Tambah jadwal Jumat"} onClose={() => setEditor(null)} wide>
          <form className="stack" onSubmit={save}>
            <div className="form-grid two">
              <Field label="Tanggal Jumat">
                <input className="input" type="date" value={editor.date} onChange={(event) => setEditor({ ...editor, date: event.target.value })} />
              </Field>
              <Field label="Tema khutbah">
                <input className="input" value={editor.topic} onChange={(event) => setEditor({ ...editor, topic: event.target.value })} placeholder="Opsional" />
              </Field>
            </div>
            <div className="form-grid two">
              {FRIDAY_ROLES.map((role) => (
                <Field key={role} label={ROLE_LABEL[role]}>
                  <select
                    className="input"
                    value={editor.roles[role] ?? ""}
                    onChange={(event) => setEditor({ ...editor, roles: { ...editor.roles, [role]: event.target.value } })}
                  >
                    <option value="">— Belum ditentukan —</option>
                    {activeOfficers.map((officer) => <option key={officer.id} value={officer.id}>{officer.name}</option>)}
                  </select>
                </Field>
              ))}
            </div>
            <Field label="Catatan">
              <textarea className="input textarea" rows={3} value={editor.notes} onChange={(event) => setEditor({ ...editor, notes: event.target.value })} />
            </Field>
            <div className="form-actions">
              <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Simpan"}</Button>
              <Button variant="ghost" onClick={() => setEditor(null)}>Batal</Button>
            </div>
          </form>
        </Modal>
      ) : null}
    </div>
  );
}
