import { useState, type FormEvent } from "react";
import type { CountdownCopy, CountdownWording } from "../lib/types";
import {
  COUNTDOWN_LIMITS,
  COUNTDOWN_STATES,
  resolveCountdownPreview,
  type CountdownKind,
  type CountdownStateDefinition,
} from "../lib/countdown";
import { Badge, Button, Card, Field } from "./ui";

export interface CountdownPreviewTheme {
  name: string;
  solid: string;
  panel: string;
  border: string;
  text: string;
}

interface Props {
  value: CountdownWording;
  previewTheme: CountdownPreviewTheme;
  busy: boolean;
  onChange: (next: CountdownWording) => void;
  onReset: (kind: CountdownKind) => void;
  onSave: (event: FormEvent<HTMLFormElement>) => void;
  onTest: (kind: CountdownKind, copy: CountdownCopy) => void;
  testing: boolean;
}

const SAMPLE_MOSQUE = "Masjid Al-Hikmah";
const SAMPLE_HIJRI = "1 Rajab 1448 H";

export function CountdownWordingEditor({
  value,
  previewTheme,
  busy,
  onChange,
  onReset,
  onSave,
  onTest,
  testing,
}: Props) {
  const [selectedKind, setSelectedKind] = useState<CountdownKind>("preAzan");
  const selected = COUNTDOWN_STATES.find((state) => state.kind === selectedKind)
    ?? COUNTDOWN_STATES[0];
  const preview = resolveCountdownPreview(
    value[selected.kind],
    selected.fallbackTitle,
    {
      prayerLabel: selected.samplePrayerLabel,
      targetTime: selected.sampleTargetTime,
      mosqueName: SAMPLE_MOSQUE,
      hijriDate: SAMPLE_HIJRI,
    },
  );

  function update(patch: Partial<CountdownCopy>) {
    onChange({
      ...value,
      [selected.kind]: { ...value[selected.kind], ...patch },
    });
  }

  return (
    <form onSubmit={onSave} className="page-stack">
      <Card
        title="Wording mode fokus priority"
        description="Teks ini tampil pada semua layar fokus: menjelang azan, waktu azan, menjelang iqamah, waktu iqamah, shalat berjamaah, khutbah Jumat, dan shalat Jumat. Warna mengikuti tema aktif dengan latar solid."
        actions={<Badge tone="teal">{previewTheme.name}</Badge>}
      >
        <div className="countdown-editor">
          <div className="countdown-editor-forms">
            <Field
              label="Layar fokus"
              hint="Pilih state priority yang ingin diubah. Setiap state punya teks sendiri."
            >
              <select
                className="input"
                value={selectedKind}
                onChange={(event) => setSelectedKind(event.target.value as CountdownKind)}
                disabled={busy}
              >
                {COUNTDOWN_STATES.map((state) => (
                  <option key={state.kind} value={state.kind}>
                    {state.label}
                  </option>
                ))}
              </select>
            </Field>
            <CountdownCopyFields
              state={selected}
              value={value[selected.kind]}
              onChange={update}
              onReset={() => onReset(selected.kind)}
              disabled={busy}
            />
          </div>

          <div className="countdown-preview-pane">
            <div className="inline-group">
              <Badge tone="neutral">{selected.label}</Badge>
            </div>
            <div className="countdown-preview" style={{ background: previewTheme.solid }}>
              <div
                className="countdown-preview-card"
                style={{
                  background: previewTheme.panel,
                  borderColor: previewTheme.border,
                  color: previewTheme.text,
                }}
              >
                <strong className="countdown-preview-number">-09:51</strong>
                <div className="countdown-preview-divider" style={{ color: previewTheme.border }}>
                  ◆
                </div>
                <h3>{preview.title}</h3>
                {preview.body ? (
                  <div className="countdown-preview-body">
                    {preview.silentIcons ? <span aria-hidden="true">📵</span> : null}
                    <p>{preview.body}</p>
                    {preview.silentIcons ? <span aria-hidden="true">📵</span> : null}
                  </div>
                ) : null}
                {preview.source ? <small>— {preview.source}</small> : null}
              </div>
            </div>
            <p className="muted small">
              Pratinjau warna dan teks. Bentuk ornamen akhir mengikuti layar TV.
            </p>
          </div>
        </div>

        <p className="muted small">
          Placeholder: <code>{"{shalat}"}</code>, <code>{"{jam}"}</code>, <code>{"{masjid}"}</code>,{" "}
          <code>{"{hijriah}"}</code>. Judul kosong memakai default; isi kosong menyembunyikan pesan,
          sumber, dan ikon.
        </p>

        <div className="form-actions">
          <Button
            type="button"
            variant="secondary"
            onClick={() => onTest(selected.kind, value[selected.kind])}
            disabled={busy || testing}
          >
            {testing ? "Mengirim..." : "Tes di TV"}
          </Button>
          <Button type="submit" disabled={busy || testing}>
            {busy ? "Menyimpan..." : "Simpan wording"}
          </Button>
        </div>
      </Card>
    </form>
  );
}

function CountdownCopyFields({
  state,
  value,
  onChange,
  onReset,
  disabled,
}: {
  state: CountdownStateDefinition;
  value: CountdownCopy;
  onChange: (patch: Partial<CountdownCopy>) => void;
  onReset: () => void;
  disabled: boolean;
}) {
  return (
    <div className="countdown-copy-card">
      <div className="countdown-copy-head">
        <strong>{state.label}</strong>
        <Button type="button" variant="ghost" size="small" onClick={onReset} disabled={disabled}>
          Kembalikan default
        </Button>
      </div>
      <Field label="Judul" hint={`Maksimal ${COUNTDOWN_LIMITS.title} karakter.`}>
        <input
          className="input"
          value={value.title}
          maxLength={COUNTDOWN_LIMITS.title}
          onChange={(event) => onChange({ title: event.target.value })}
          placeholder={state.defaultCopy.title}
        />
      </Field>
      <Field label="Isi / pesan" hint={`Maksimal ${COUNTDOWN_LIMITS.body} karakter.`}>
        <textarea
          className="input textarea"
          rows={4}
          value={value.body}
          maxLength={COUNTDOWN_LIMITS.body}
          onChange={(event) => onChange({ body: event.target.value })}
        />
      </Field>
      <Field label="Sumber kutipan" hint={`Opsional, maksimal ${COUNTDOWN_LIMITS.source} karakter.`}>
        <input
          className="input"
          value={value.source}
          maxLength={COUNTDOWN_LIMITS.source}
          onChange={(event) => onChange({ source: event.target.value })}
          placeholder="HR. Bukhari"
        />
      </Field>
      <label className="checkbox-row">
        <input
          type="checkbox"
          checked={value.silentIcons}
          onChange={(event) => onChange({ silentIcons: event.target.checked })}
        />
        <span>Tampilkan ikon mode senyap</span>
      </label>
    </div>
  );
}
