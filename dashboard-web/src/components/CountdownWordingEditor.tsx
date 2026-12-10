import { useState, type FormEvent } from "react";
import type { CountdownCopy, CountdownWording } from "../lib/types";
import {
  COUNTDOWN_LIMITS,
  DEFAULT_PRE_AZAN_TITLE,
  DEFAULT_PRE_IQAMAH_TITLE,
  resolveCountdownPreview,
} from "../lib/countdown";
import { Badge, Button, Card, Field } from "./ui";

export type CountdownKind = "preAzan" | "preIqamah";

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
}

const SAMPLE_CONTEXT = {
  prayerLabel: "Maghrib",
  targetTime: "18:59",
  mosqueName: "Masjid Al-Hikmah",
  hijriDate: "1 Rajab 1448 H",
};

export function CountdownWordingEditor({
  value,
  previewTheme,
  busy,
  onChange,
  onReset,
  onSave,
}: Props) {
  const [previewKind, setPreviewKind] = useState<CountdownKind>("preAzan");
  const previewCopy = value[previewKind];
  const fallbackTitle = previewKind === "preAzan" ? DEFAULT_PRE_AZAN_TITLE : DEFAULT_PRE_IQAMAH_TITLE;
  const preview = resolveCountdownPreview(previewCopy, fallbackTitle, SAMPLE_CONTEXT);

  function update(kind: CountdownKind, patch: Partial<CountdownCopy>) {
    onChange({ ...value, [kind]: { ...value[kind], ...patch } });
  }

  return (
    <form onSubmit={onSave} className="page-stack">
      <Card
        title="Wording countdown"
        description="Teks ini tampil pada layar menjelang azan dan menjelang iqamah. Warna mengikuti tema aktif dengan latar solid."
        actions={<Badge tone="teal">{previewTheme.name}</Badge>}
      >
        <div className="countdown-editor">
          <div className="countdown-editor-forms">
            <CountdownCopyFields
              kind="preAzan"
              label="Countdown azan"
              value={value.preAzan}
              onChange={(patch) => update("preAzan", patch)}
              onReset={() => onReset("preAzan")}
              disabled={busy}
            />
            <CountdownCopyFields
              kind="preIqamah"
              label="Countdown iqamah"
              value={value.preIqamah}
              onChange={(patch) => update("preIqamah", patch)}
              onReset={() => onReset("preIqamah")}
              disabled={busy}
            />
          </div>

          <div className="countdown-preview-pane">
            <div className="inline-group">
              <Button
                type="button"
                variant={previewKind === "preAzan" ? "primary" : "secondary"}
                size="small"
                onClick={() => setPreviewKind("preAzan")}
              >
                Pratinjau azan
              </Button>
              <Button
                type="button"
                variant={previewKind === "preIqamah" ? "primary" : "secondary"}
                size="small"
                onClick={() => setPreviewKind("preIqamah")}
              >
                Pratinjau iqamah
              </Button>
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
          <Button type="submit" disabled={busy}>
            {busy ? "Menyimpan..." : "Simpan wording"}
          </Button>
        </div>
      </Card>
    </form>
  );
}

function CountdownCopyFields({
  kind,
  label,
  value,
  onChange,
  onReset,
  disabled,
}: {
  kind: CountdownKind;
  label: string;
  value: CountdownCopy;
  onChange: (patch: Partial<CountdownCopy>) => void;
  onReset: () => void;
  disabled: boolean;
}) {
  return (
    <div className="countdown-copy-card">
      <div className="countdown-copy-head">
        <strong>{label}</strong>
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
          placeholder={kind === "preAzan" ? DEFAULT_PRE_AZAN_TITLE : DEFAULT_PRE_IQAMAH_TITLE}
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
