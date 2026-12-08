import { useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { Inspiration, InspirationList } from "../lib/types";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Modal, Notice, PageHeader, Toolbar } from "../components/ui";

const CATEGORIES = [
  { value: "QUOTE", label: "Kata Mutiara" },
  { value: "HADITH", label: "Hadis" },
  { value: "QURAN", label: "Ayat Qur'an" },
];

interface Editor {
  item: Inspiration | null;
  category: string;
  arabicText: string;
  text: string;
  source: string;
  sortOrder: number;
  isActive: boolean;
  fridayOnly: boolean;
  ramadhanOnly: boolean;
}

export function InspirationsPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<Inspiration[]>(
    async () => (await apiGet<InspirationList>("/inspirations")).items,
    [],
  );
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);

  function openCreate() {
    setEditor({
      item: null,
      category: "QUOTE",
      arabicText: "",
      text: "",
      source: "",
      sortOrder: (data?.length ?? 0) + 1,
      isActive: true,
      fridayOnly: false,
      ramadhanOnly: false,
    });
  }

  function openEdit(item: Inspiration) {
    setEditor({
      item,
      category: item.category,
      arabicText: item.arabicText ?? "",
      text: item.text,
      source: item.source ?? "",
      sortOrder: item.sortOrder,
      isActive: item.isActive,
      fridayOnly: item.fridayOnly,
      ramadhanOnly: item.ramadhanOnly,
    });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.text.trim()) {
      show("error", "Teks wajib diisi.");
      return;
    }
    setBusy(true);
    try {
      const body = {
        category: editor.category,
        arabicText: editor.arabicText.trim() || null,
        text: editor.text.trim(),
        source: editor.source.trim() || null,
        sortOrder: Number(editor.sortOrder) || 0,
        isActive: editor.isActive,
        fridayOnly: editor.fridayOnly,
        ramadhanOnly: editor.ramadhanOnly,
      };
      if (editor.item) {
        await apiPut<Inspiration>(`/inspirations/${editor.item.id}`, body);
        show("success", "Inspirasi diperbarui.");
      } else {
        await apiPost<Inspiration>("/inspirations", body);
        show("success", "Inspirasi ditambahkan.");
      }
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function remove(item: Inspiration) {
    if (!window.confirm(`Hapus inspirasi "${item.text.slice(0, 60)}"?`)) return;
    setBusy(true);
    try {
      await apiDelete(`/inspirations/${item.id}`);
      show("success", "Inspirasi dihapus.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat kata mutiara..." />;
  if (error || !data) return <ErrorState message={error ?? "Inspirasi tidak tersedia."} onRetry={reload} />;

  const sorted = [...data].sort((a, b) => a.sortOrder - b.sortOrder);
  const active = sorted.filter((item) => item.isActive);
  const previewFriday = new Intl.DateTimeFormat("en-US", { weekday: "short" }).format(new Date()) === "Fri";
  const previewActive = active.filter(
    (item) => !item.ramadhanOnly && (!item.fridayOnly || previewFriday),
  );
  const ticker = previewActive.map((item) => {
    const label = CATEGORIES.find((category) => category.value === item.category)?.label ?? item.category;
    const arabic = item.arabicText ? `${item.arabicText} — ` : "";
    return `${label}${item.source ? ` · ${item.source}` : ""} — ${arabic}${item.text}`;
  }).join("   •   ");

  return (
    <div className="page-stack">
      <PageHeader
        title="Kata Mutiara & Ayat"
        description="Teks yang aktif akan berjalan sebagai running text di bagian bawah layar TV."
        actions={<Button onClick={openCreate}>Tambah konten</Button>}
      />
      <Notice notice={notice} onClose={clear} />
      <Card title="Preview running text" description="Tampilan perkiraan semua konten aktif. TV memilih 3 konten acak per hari.">
        {ticker ? (
          <div className="ticker-preview">
            <span>INFO</span>
            <div>{ticker}</div>
          </div>
        ) : (
          <p className="muted">Belum ada konten aktif. Ticker disembunyikan di TV.</p>
        )}
        <div className="inline-group">
          <Badge tone="teal">{previewActive.length} aktif hari ini</Badge>
          <Badge tone="amber">TV: 3 acak/hari</Badge>
          <Badge tone="teal">Ramadhan: {active.filter((item) => item.ramadhanOnly).length}</Badge>
          <Badge tone="neutral">{sorted.length} total</Badge>
        </div>
        <p className="muted small">
          Teks bercentang Ramadhan baru ikut tampil saat fitur Ramadhan aktif di halaman Ramadhan.
        </p>
      </Card>

      <Card>
        <Toolbar>
          <Badge tone="neutral">{sorted.length} konten</Badge>
          <Button variant="secondary" onClick={reload}>Segarkan</Button>
        </Toolbar>
        {sorted.length === 0 ? (
          <EmptyState title="Belum ada konten" description="Tambahkan kata mutiara, hadis, atau ayat pilihan." />
        ) : (
          <div className="inspiration-list">
            {sorted.map((item) => (
              <article className={`inspiration-item ${item.isActive ? "" : "inactive"}`.trim()} key={item.id}>
                <div className="inspiration-head">
                  <Badge tone={item.category === "QURAN" ? "teal" : item.category === "HADITH" ? "blue" : "neutral"}>
                    {CATEGORIES.find((category) => category.value === item.category)?.label ?? item.category}
                  </Badge>
                  <Badge tone={item.isActive ? "teal" : "neutral"}>{item.isActive ? "Aktif" : "Nonaktif"}</Badge>
                  {item.fridayOnly ? <Badge tone="amber">Jumat saja</Badge> : null}
                  {item.ramadhanOnly ? <Badge tone="teal">Ramadhan</Badge> : null}
                  <span className="muted small">Urutan {item.sortOrder}</span>
                </div>
                {item.arabicText ? <p className="arabic-text" dir="rtl">{item.arabicText}</p> : null}
                <p>{item.text}</p>
                {item.source ? <span className="muted small">Sumber: {item.source}</span> : null}
                <div className="actions-cell">
                  <Button variant="ghost" onClick={() => openEdit(item)}>Ubah</Button>
                  <Button variant="danger" onClick={() => remove(item)} disabled={busy}>Hapus</Button>
                </div>
              </article>
            ))}
          </div>
        )}
      </Card>

      {editor ? (
        <Modal title={editor.item ? "Ubah konten" : "Tambah konten"} onClose={() => setEditor(null)} wide>
          <form className="stack" onSubmit={save}>
            <div className="form-grid two">
              <Field label="Kategori">
                <select className="input" value={editor.category} onChange={(event) => setEditor({ ...editor, category: event.target.value })}>
                  {CATEGORIES.map((category) => <option key={category.value} value={category.value}>{category.label}</option>)}
                </select>
              </Field>
              <Field label="Urutan">
                <input className="input" type="number" min={0} value={editor.sortOrder} onChange={(event) => setEditor({ ...editor, sortOrder: Number(event.target.value) })} />
              </Field>
            </div>
            <Field label="Teks Arab" hint="Opsional; tampil dengan arah kanan-ke-kiri.">
              <textarea className="input textarea arabic-input" dir="rtl" rows={3} value={editor.arabicText} onChange={(event) => setEditor({ ...editor, arabicText: event.target.value })} />
            </Field>
            <Field label="Terjemahan / isi">
              <textarea className="input textarea" rows={4} value={editor.text} onChange={(event) => setEditor({ ...editor, text: event.target.value })} />
            </Field>
            <Field label="Sumber" hint="Contoh: QS. Al-Baqarah: 153, HR. Bukhari, atau nama penulis.">
              <input className="input" value={editor.source} onChange={(event) => setEditor({ ...editor, source: event.target.value })} />
            </Field>
            <label className="checkbox-row">
              <input type="checkbox" checked={editor.isActive} onChange={(event) => setEditor({ ...editor, isActive: event.target.checked })} />
              <span>Aktif dan tampil di running text</span>
            </label>
            <label className="checkbox-row">
              <input type="checkbox" checked={editor.fridayOnly} onChange={(event) => setEditor({ ...editor, fridayOnly: event.target.checked })} />
              <span>Hanya tampilkan di hari Jumat</span>
            </label>
            <label className="checkbox-row">
              <input type="checkbox" checked={editor.ramadhanOnly} onChange={(event) => setEditor({ ...editor, ramadhanOnly: event.target.checked })} />
              <span>Hanya tampilkan selama Ramadhan</span>
            </label>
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
