import { useEffect, useMemo, useState } from "react";
import { apiDelete, apiGet, apiPut, apiUploadForm, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import {
  RAMADHAN_ROLE_LABEL,
  RAMADHAN_ROLES,
  formatDate,
  todayIso,
} from "../lib/format";
import type {
  Inspiration,
  InspirationList,
  MediaAsset,
  MediaAssetList,
  Mosque,
  Officer,
  RamadhanConfig,
  RamadhanOfficer,
  RamadhanOfficerList,
} from "../lib/types";
import {
  Badge,
  Button,
  Card,
  ErrorState,
  Field,
  InlineNotice,
  Loading,
  Notice,
  PageHeader,
  Tabs,
} from "../components/ui";
import { Link } from "../lib/router";

type RamadhanTab = "officers" | "imsak";

interface RamadhanData {
  config: RamadhanConfig;
  officers: RamadhanOfficer[];
  officersList: Officer[];
  inspirations: Inspiration[];
  audioAssets: MediaAsset[];
  mosque: Mosque | null;
}

const AUDIO_SLOTS: Array<{
  key: keyof Pick<
    RamadhanConfig,
    "imsak20AssetId" | "imsak10AssetId" | "imsak5AssetId" | "imsakNowAssetId"
  >;
  label: string;
  title: string;
}> = [
  { key: "imsak20AssetId", label: "Imsak − 20 menit", title: "Imsak 20 menit" },
  { key: "imsak10AssetId", label: "Imsak − 10 menit", title: "Imsak 10 menit" },
  { key: "imsak5AssetId", label: "Imsak − 5 menit", title: "Imsak 5 menit" },
  { key: "imsakNowAssetId", label: "Waktu Imsak tiba", title: "Imsak tiba" },
];

function pad(value: number): string {
  return String(value).padStart(2, "0");
}

function isoDate(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function addDays(iso: string, days: number): string {
  const date = new Date(`${iso}T12:00:00`);
  date.setDate(date.getDate() + days);
  return isoDate(date);
}

function nightDates(config: RamadhanConfig): string[] {
  if (!config.firstNightDate) return [];
  const count = config.nights === 29 ? 29 : 30;
  return Array.from({ length: count }, (_, index) => addDays(config.firstNightDate!, index));
}

function statusOf(config: RamadhanConfig, timeZone?: string): { label: string; tone: string } {
  if (!config.enabled) return { label: "Nonaktif", tone: "neutral" };
  if (!config.firstNightDate) return { label: "Belum diatur", tone: "amber" };
  const today = todayIso(timeZone);
  const start = config.firstNightDate;
  const lastFastDay = addDays(start, config.nights);
  if (today < start) return { label: "Akan datang", tone: "blue" };
  if (today <= lastFastDay) return { label: "Aktif", tone: "teal" };
  return { label: "Selesai", tone: "neutral" };
}

export function RamadhanPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<RamadhanData>(async () => {
    const [config, officers, officersList, inspirations, audioAssets, mosque] =
      await Promise.all([
        apiGet<RamadhanConfig>("/ramadhan/config"),
        apiGet<RamadhanOfficerList>("/ramadhan/officers"),
        apiGet<Officer[]>("/officers"),
        apiGet<InspirationList>("/inspirations"),
        apiGet<MediaAssetList>("/media/assets?kind=AUDIO"),
        apiGet<Mosque>("/mosque/profile").catch(() => null),
      ]);
    return {
      config,
      officers: officers.items,
      officersList,
      inspirations: inspirations.items,
      audioAssets: audioAssets.items,
      mosque,
    };
  }, []);
  const [tab, setTab] = useState<RamadhanTab>("officers");
  const [config, setConfig] = useState<RamadhanConfig | null>(null);
  const [roles, setRoles] = useState<Record<string, Record<string, string>>>({});
  const [ramadhanFlags, setRamadhanFlags] = useState<Record<string, boolean>>({});
  const [busy, setBusy] = useState<string | null>(null);

  useEffect(() => {
    if (!data) return;
    setConfig(data.config);
    const nextRoles: Record<string, Record<string, string>> = {};
    data.officers.forEach((officer) => {
      nextRoles[officer.date] = {
        ...(nextRoles[officer.date] ?? {}),
        [officer.role]: officer.officerId,
      };
    });
    setRoles(nextRoles);
    setRamadhanFlags(
      Object.fromEntries(data.inspirations.map((item) => [item.id, item.ramadhanOnly])),
    );
  }, [data]);

  const activeOfficers = useMemo(
    () => (data?.officersList ?? []).filter((officer) => officer.isActive),
    [data?.officersList],
  );
  const officerNames = useMemo(
    () => Object.fromEntries((data?.officersList ?? []).map((officer) => [officer.id, officer.name])),
    [data?.officersList],
  );
  const nights = config ? nightDates(config) : [];
  const audioAssets = data?.audioAssets ?? [];
  const inspirations = data?.inspirations ?? [];
  const status = config ? statusOf(config, data?.mosque?.timezone) : null;

  function updateConfig(patch: Partial<RamadhanConfig>) {
    setConfig((current) => (current ? { ...current, ...patch } : current));
  }

  function setRole(date: string, role: string, officerId: string) {
    setRoles((current) => ({
      ...current,
      [date]: { ...(current[date] ?? {}), [role]: officerId },
    }));
  }

  async function saveConfig(next: RamadhanConfig): Promise<RamadhanConfig | null> {
    if (next.nights !== 29 && next.nights !== 30) {
      show("error", "Jumlah malam harus 29 atau 30.");
      return null;
    }
    if (next.imsakOffsetMinutes < 1 || next.imsakOffsetMinutes > 30) {
      show("error", "Offset Imsak harus 1–30 menit.");
      return null;
    }
    const saved = await apiPut<RamadhanConfig>("/ramadhan/config", next);
    setConfig(saved);
    return saved;
  }

  async function saveOfficers() {
    if (!config?.firstNightDate) {
      show("error", "Isi tanggal malam pertama Tarawih terlebih dahulu.");
      return;
    }
    if (nights.length === 0) {
      show("error", "Belum ada malam yang bisa disimpan.");
      return;
    }
    setBusy("officers");
    try {
      const saved = await saveConfig(config);
      if (!saved) return;
      const assignments = nights.flatMap((date) =>
        RAMADHAN_ROLES.flatMap((role) => {
          const officerId = roles[date]?.[role];
          return officerId ? [{ date, role, officerId }] : [];
        }),
      );
      await apiPut<RamadhanOfficerList>("/ramadhan/officers", { assignments });
      show("success", `Petugas ${nights.length} malam berhasil disimpan.`);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function saveImsakSettings() {
    if (!config) return;
    setBusy("imsak");
    try {
      const saved = await saveConfig(config);
      if (saved) {
        show("success", "Pengaturan Imsak disimpan.");
        reload();
      }
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function uploadSlot(
    key: (typeof AUDIO_SLOTS)[number]["key"],
    slotTitle: string,
    file: File,
  ) {
    if (!config) return;
    setBusy(key);
    try {
      const form = new FormData();
      form.append("file", file, file.name);
      form.append("kind", "AUDIO");
      form.append("category", "IMSAK");
      form.append("title", slotTitle);
      const asset = await apiUploadForm<MediaAsset>("/media/assets", form);
      const saved = await saveConfig({ ...config, [key]: asset.id });
      if (saved) {
        show("success", "Audio Imsak diunggah dan disimpan.");
        reload();
      }
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function removeSlot(key: (typeof AUDIO_SLOTS)[number]["key"]) {
    if (!config) return;
    const oldAssetId = config[key];
    setBusy(key);
    try {
      const saved = await saveConfig({ ...config, [key]: null });
      if (!saved) return;
      if (oldAssetId) {
        await apiDelete(`/media/assets/${oldAssetId}`).catch(() => undefined);
      }
      show("success", "Audio Imsak dihapus dari slot.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(null);
    }
  }

  async function toggleRamadhan(item: Inspiration, checked: boolean) {
    setRamadhanFlags((current) => ({ ...current, [item.id]: checked }));
    try {
      await apiPut<Inspiration>(`/inspirations/${item.id}`, {
        category: item.category,
        arabicText: item.arabicText,
        text: item.text,
        source: item.source,
        sortOrder: item.sortOrder,
        isActive: item.isActive,
        fridayOnly: item.fridayOnly,
        ramadhanOnly: checked,
      });
      show("success", checked ? "Teks ditandai Ramadhan." : "Centang Ramadhan dilepas.");
    } catch (cause) {
      setRamadhanFlags((current) => ({ ...current, [item.id]: !checked }));
      show("error", errorMessage(cause));
    }
  }

  if (loading && !data) return <Loading label="Memuat pengaturan Ramadhan..." />;
  if (error || !data || !config) {
    return <ErrorState message={error ?? "Pengaturan Ramadhan tidak tersedia."} onRetry={reload} />;
  }

  return (
    <div className="page-stack">
      <PageHeader
        title="Ramadhan"
        description="Kelola petugas Tarawih per malam, audio hitung mundur Imsak, dan running text Ramadhan."
        actions={
          status ? (
            <Badge tone={status.tone}>{status.label}</Badge>
          ) : null
        }
      />
      <Notice notice={notice} onClose={clear} />

      <Tabs<RamadhanTab>
        active={tab}
        onChange={setTab}
        tabs={[
          { id: "officers", label: "Petugas Tarawih", badge: nights.length || "—" },
          { id: "imsak", label: "Countdown Imsak" },
        ]}
      />

      {tab === "officers" ? (
        <>
          <Card
            title="Pengaturan Petugas Tarawih"
            description="Isi petugas untuk setiap malam selama satu bulan penuh. Malam 1 adalah malam pertama Tarawih; Imsak pertama jatuh pagi berikutnya."
          >
            <div className="stack">
              <label className="checkbox-row">
                <input
                  type="checkbox"
                  checked={config.enabled}
                  onChange={(event) => updateConfig({ enabled: event.target.checked })}
                />
                <span>Aktifkan fitur Ramadhan</span>
              </label>
              <div className="form-grid three">
                <Field label="Tanggal malam pertama Tarawih">
                  <input
                    className="input"
                    type="date"
                    value={config.firstNightDate ?? ""}
                    onChange={(event) =>
                      updateConfig({ firstNightDate: event.target.value || null })
                    }
                  />
                </Field>
                <Field label="Jumlah malam" hint="29 atau 30 malam.">
                  <select
                    className="input"
                    value={config.nights}
                    onChange={(event) => updateConfig({ nights: Number(event.target.value) })}
                  >
                    <option value={29}>29 malam</option>
                    <option value={30}>30 malam</option>
                  </select>
                </Field>
                <Field label="Imsak pertama" hint="Dihitung otomatis dari malam pertama.">
                  <input
                    className="input"
                    value={config.firstNightDate ? formatDate(addDays(config.firstNightDate, 1)) : "—"}
                    disabled
                  />
                </Field>
              </div>
              {config.firstNightDate ? (
                <InlineNotice kind="info">
                  Malam 1–{config.nights} berakhir {formatDate(addDays(config.firstNightDate, config.nights - 1))}.
                  Imsak terakhir {formatDate(addDays(config.firstNightDate, config.nights))}.
                </InlineNotice>
              ) : (
                <InlineNotice kind="warning">
                  Isi tanggal malam pertama Tarawih agar tabel malam dan Imsak dapat dihitung.
                </InlineNotice>
              )}
              <div className="form-actions">
                <Button onClick={saveOfficers} disabled={busy !== null}>
                  {busy === "officers" ? "Menyimpan..." : "Simpan petugas sebulan"}
                </Button>
              </div>
            </div>
          </Card>

          {nights.length > 0 ? (
            <Card
              title="Daftar petugas per malam"
              description="Kosongkan pilihan bila petugas belum ditentukan. Daftar petugas aktif diambil dari halaman Petugas."
            >
              <div className="ramadhan-nights">
                {nights.map((date, index) => (
                  <article className="ramadhan-night" key={date}>
                    <div className="ramadhan-night-head">
                      <strong>Malam ke-{index + 1}</strong>
                      <span className="muted small">
                        {formatDate(date, { weekday: "long" })}
                      </span>
                    </div>
                    <div className="ramadhan-role-grid">
                      {RAMADHAN_ROLES.map((role) => (
                        <Field key={role} label={RAMADHAN_ROLE_LABEL[role] ?? role}>
                          <select
                            className="input"
                            value={roles[date]?.[role] ?? ""}
                            onChange={(event) => setRole(date, role, event.target.value)}
                          >
                            <option value="">— Belum ditentukan —</option>
                            {activeOfficers.map((officer) => (
                              <option key={officer.id} value={officer.id}>
                                {officer.name}
                              </option>
                            ))}
                          </select>
                        </Field>
                      ))}
                    </div>
                    {Object.values(roles[date] ?? {}).some((value) => value) ? (
                      <div className="role-chips">
                        {RAMADHAN_ROLES.map((role) => {
                          const officerId = roles[date]?.[role];
                          return officerId ? (
                            <span className="role-chip" key={role}>
                              <span>{RAMADHAN_ROLE_LABEL[role]}</span>
                              <strong>{officerNames[officerId] ?? officerId}</strong>
                            </span>
                          ) : null;
                        })}
                      </div>
                    ) : null}
                  </article>
                ))}
              </div>
              <div className="form-actions">
                <Button onClick={saveOfficers} disabled={busy !== null}>
                  {busy === "officers" ? "Menyimpan..." : "Simpan petugas sebulan"}
                </Button>
              </div>
            </Card>
          ) : null}
        </>
      ) : null}

      {tab === "imsak" ? (
        <>
          <Card
            title="Pengaturan Countdown Imsak"
            description="Unggah audio untuk titik 20, 10, 5 menit sebelum Imsak, dan audio saat Imsak tiba. Waktu Imsak diambil dari jadwal; offset Subuh dipakai bila data Imsak belum tersedia."
          >
            <div className="stack">
              <div className="form-grid two">
                <Field
                  label="Cadangan: Imsak = Subuh −"
                  hint="1–30 menit. Dipakai hanya bila waktu Imsak EQuran/manual belum ada."
                >
                  <input
                    className="input"
                    type="number"
                    min={1}
                    max={30}
                    value={config.imsakOffsetMinutes}
                    onChange={(event) =>
                      updateConfig({ imsakOffsetMinutes: Number(event.target.value) })
                    }
                  />
                </Field>
              </div>
              <div className="imsak-slots">
                {AUDIO_SLOTS.map((slot) => {
                  const asset = audioAssets.find((item) => item.id === config[slot.key]);
                  return (
                    <article className="imsak-slot" key={slot.key}>
                      <div className="inline-group">
                        <h3>{slot.label}</h3>
                        <Badge tone={asset ? "teal" : "neutral"}>
                          {asset ? "Terisi" : "Kosong"}
                        </Badge>
                      </div>
                      {asset ? (
                        <>
                          <p className="muted small">{asset.title}</p>
                          <audio
                            className="audio-preview"
                            controls
                            preload="none"
                            src={`/api/v1/media/assets/${asset.id}/stream`}
                          />
                          <Button
                            variant="danger"
                            size="small"
                            onClick={() => void removeSlot(slot.key)}
                            disabled={busy !== null}
                          >
                            Hapus
                          </Button>
                        </>
                      ) : (
                        <p className="muted small">Belum ada audio untuk titik ini.</p>
                      )}
                      <label className="field">
                        <span className="field-label">Unggah / ganti audio</span>
                        <input
                          className="input file-input"
                          type="file"
                          accept="audio/*"
                          disabled={busy !== null}
                          onChange={(event) => {
                            const file = event.target.files?.[0];
                            if (file) void uploadSlot(slot.key, slot.title, file);
                            event.target.value = "";
                          }}
                        />
                        <span className="field-hint">
                          Format yang didukung ExoPlayer; file disimpan sebagai kategori Imsak.
                        </span>
                      </label>
                    </article>
                  );
                })}
              </div>
              <div className="form-actions">
                <Button onClick={saveImsakSettings} disabled={busy !== null}>
                  {busy === "imsak" ? "Menyimpan..." : "Simpan pengaturan Imsak"}
                </Button>
              </div>
            </div>
          </Card>

          <Card
            title="Running text Ramadhan"
            description="Centang teks yang ikut tampil selama Ramadhan. Teks biasa tetap tampil setiap hari."
            actions={<Link className="text-link" to="/inspirations">Kelola konten →</Link>}
          >
            <div className="stack">
              <div className="inline-group">
                <Badge tone="teal">
                  {Object.values(ramadhanFlags).filter(Boolean).length} teks Ramadhan
                </Badge>
                <Badge tone="neutral">{inspirations.length} total konten</Badge>
              </div>
              {inspirations.length === 0 ? (
                <InlineNotice kind="info">
                  Belum ada konten. Tambahkan kata mutiara, hadis, atau ayat di halaman Kata Mutiara.
                </InlineNotice>
              ) : (
                <div className="ramadhan-text-list">
                  {inspirations.map((item) => (
                    <label className="checkbox-row" key={item.id}>
                      <input
                        type="checkbox"
                        checked={ramadhanFlags[item.id] ?? false}
                        onChange={(event) => void toggleRamadhan(item, event.target.checked)}
                      />
                      <span>
                        <strong>{item.text}</strong>
                        {item.source ? <span className="muted small"> · {item.source}</span> : null}
                        {!item.isActive ? <span className="muted small"> (nonaktif)</span> : null}
                      </span>
                    </label>
                  ))}
                </div>
              )}
            </div>
          </Card>
        </>
      ) : null}
    </div>
  );
}
