import { useMemo, useState } from "react";
import type { MediaAsset } from "../lib/types";
import { Badge, Button, Modal } from "./ui";

const MAX_TRACKS = 20;

interface AudioMultiSelectProps {
  assets: MediaAsset[];
  value: string[];
  onChange: (next: string[]) => void;
  title?: string;
  emptyLabel?: string;
  disabled?: boolean;
}

export function AudioMultiSelect({
  assets,
  value,
  onChange,
  title = "Pilih audio",
  emptyLabel = "Pilih audio",
  disabled = false,
}: AudioMultiSelectProps) {
  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState("");

  const selected = useMemo(
    () => value.map((id) => assets.find((asset) => asset.id === id)).filter((asset): asset is MediaAsset => Boolean(asset)),
    [assets, value],
  );
  const needle = query.trim().toLowerCase();
  const filtered = useMemo(
    () => assets.filter((asset) => {
      if (!needle) return true;
      return asset.title.toLowerCase().includes(needle) ||
        (asset.category ?? "").toLowerCase().includes(needle);
    }),
    [assets, needle],
  );

  function toggle(id: string) {
    if (value.includes(id)) {
      onChange(value.filter((item) => item !== id));
      return;
    }
    if (value.length >= MAX_TRACKS) return;
    onChange([...value, id]);
  }

  return (
    <>
      <div className="audio-multi">
        <Button
          type="button"
          variant="secondary"
          onClick={() => setOpen(true)}
          disabled={disabled}
        >
          {selected.length > 0 ? `${selected.length} audio dipilih` : emptyLabel}
        </Button>
        {selected.length > 0 ? (
          <div className="audio-multi-selected">
            {selected.map((asset) => (
              <Badge key={asset.id} tone="teal">{asset.title}</Badge>
            ))}
          </div>
        ) : null}
        {selected.length >= MAX_TRACKS ? (
          <span className="muted small">Maksimal {MAX_TRACKS} audio per slot.</span>
        ) : null}
      </div>

      {open ? (
        <Modal title={title} onClose={() => setOpen(false)} wide>
          <input
            className="input"
            placeholder="Cari judul atau kategori..."
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <div className="audio-multi-list">
            {filtered.length === 0 ? (
              <p className="muted small">Tidak ada audio yang cocok.</p>
            ) : (
              filtered.map((asset) => {
                const checked = value.includes(asset.id);
                return (
                  <label className="checkbox-row audio-multi-row" key={asset.id}>
                    <input
                      type="checkbox"
                      checked={checked}
                      disabled={!checked && value.length >= MAX_TRACKS}
                      onChange={() => toggle(asset.id)}
                    />
                    <span>
                      {asset.title}
                      <span className="muted small"> · {asset.category ?? "AUDIO"}</span>
                    </span>
                  </label>
                );
              })
            )}
          </div>
          <p className="muted small">
            Urutan pemutaran diacak. Jika satu audio selesai sebelum azan, audio berikutnya
            diputar otomatis. Maksimal {MAX_TRACKS} audio.
          </p>
          <div className="form-actions">
            <Button type="button" onClick={() => setOpen(false)}>Selesai</Button>
          </div>
        </Modal>
      ) : null}
    </>
  );
}
