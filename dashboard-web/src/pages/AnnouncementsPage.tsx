import { useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { Announcement } from "../lib/types";
import { formatDateTime, fromDateTimeLocal, toDateTimeLocal } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Modal, Notice, PageHeader, Toolbar } from "../components/ui";

interface Editor {
  item: Announcement | null;
  title: string;
  content: string;
  priority: number;
  startAt: string;
  endAt: string;
  isActive: boolean;
}

export function AnnouncementsPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<Announcement[]>(() => apiGet("/announcements"), []);
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);

  function openCreate() {
    setEditor({
      item: null,
      title: "",
      content: "",
      priority: 0,
      startAt: toDateTimeLocal(Date.now()),
      endAt: "",
      isActive: true,
    });
  }

  function openEdit(item: Announcement) {
    setEditor({
      item,
      title: item.title,
      content: item.content,
      priority: item.priority,
      startAt: toDateTimeLocal(item.startAt),
      endAt: toDateTimeLocal(item.endAt),
      isActive: item.isActive,
    });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.title.trim() || !editor.content.trim()) {
      show("error", "Judul dan isi pengumuman wajib diisi.");
      return;
    }
    const startAt = fromDateTimeLocal(editor.startAt);
    const endAt = editor.endAt ? fromDateTimeLocal(editor.endAt) : null;
    if (startAt === null) {
      show("error", "Waktu mulai tidak valid.");
      return;
    }
    if (endAt !== null && endAt <= startAt) {
      show("error", "Waktu selesai harus setelah waktu mulai.");
      return;
    }
    setBusy(true);
    try {
      const body = {
        title: editor.title.trim(),
        content: editor.content.trim(),
        priority: Number(editor.priority) || 0,
        startAt,
        endAt,
        isActive: editor.isActive,
      };
      if (editor.item) {
        await apiPut<Announcement>(`/announcements/${editor.item.id}`, body);
        show("success", "Pengumuman diperbarui.");
      } else {
        await apiPost<Announcement>("/announcements", body);
        show("success", "Pengumuman ditambahkan.");
      }
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function archive(item: Announcement) {
    if (!window.confirm(`Arsipkan pengumuman "${item.title}"?`)) return;
    setBusy(true);
    try {
      await apiDelete(`/announcements/${item.id}`);
      show("success", "Pengumuman diarsipkan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat pengumuman..." />;
  if (error || !data) return <ErrorState message={error ?? "Pengumuman tidak tersedia."} onRetry={reload} />;

  const sorted = [...data].sort((left, right) => right.priority - left.priority || right.startAt - left.startAt);

  return (
    <div className="page-stack">
      <PageHeader
        title="Pengumuman"
        description="Tampil di TV sesuai prioritas dan periode tayang."
        actions={<Button onClick={openCreate}>Tambah pengumuman</Button>}
      />
      <Notice notice={notice} onClose={clear} />
      <Card>
        <Toolbar>
          <Badge tone="neutral">{sorted.filter((item) => item.isActive && !item.archivedAt).length} aktif</Badge>
          <Button variant="secondary" onClick={reload}>Segarkan</Button>
        </Toolbar>
        {sorted.length === 0 ? (
          <EmptyState title="Belum ada pengumuman" description="Tambahkan pengumuman untuk ditampilkan di sela jadwal shalat." />
        ) : (
          <div className="announcement-grid">
            {sorted.map((item) => {
              const visible = isVisible(item);
              return (
                <article className={`announcement-card ${item.archivedAt ? "archived" : ""}`.trim()} key={item.id}>
                  <div className="announcement-head">
                    <Badge tone={visible ? "teal" : item.archivedAt ? "neutral" : "amber"}>
                      {item.archivedAt ? "Arsip" : visible ? "Tayang" : item.isActive ? "Terjadwal" : "Nonaktif"}
                    </Badge>
                    <span className="muted small">Prioritas {item.priority}</span>
                  </div>
                  <h3>{item.title}</h3>
                  <p>{item.content}</p>
                  <dl className="kv compact">
                    <div><dt>Mulai</dt><dd>{formatDateTime(item.startAt)}</dd></div>
                    <div><dt>Selesai</dt><dd>{formatDateTime(item.endAt)}</dd></div>
                  </dl>
                  <div className="actions-cell">
                    <Button variant="ghost" onClick={() => openEdit(item)}>Ubah</Button>
                    {!item.archivedAt ? <Button variant="danger" onClick={() => archive(item)} disabled={busy}>Arsipkan</Button> : null}
                  </div>
                </article>
              );
            })}
          </div>
        )}
      </Card>

      {editor ? (
        <Modal title={editor.item ? "Ubah pengumuman" : "Tambah pengumuman"} onClose={() => setEditor(null)} wide>
          <form className="stack" onSubmit={save}>
            <Field label="Judul">
              <input className="input" autoFocus value={editor.title} onChange={(event) => setEditor({ ...editor, title: event.target.value })} />
            </Field>
            <Field label="Isi pengumuman">
              <textarea className="input textarea" rows={5} value={editor.content} onChange={(event) => setEditor({ ...editor, content: event.target.value })} />
            </Field>
            <div className="form-grid three">
              <Field label="Prioritas" hint="Angka lebih besar tampil lebih dulu.">
                <input className="input" type="number" value={editor.priority} onChange={(event) => setEditor({ ...editor, priority: Number(event.target.value) })} />
              </Field>
              <Field label="Mulai tayang">
                <input className="input" type="datetime-local" value={editor.startAt} onChange={(event) => setEditor({ ...editor, startAt: event.target.value })} />
              </Field>
              <Field label="Selesai tayang" hint="Kosongkan untuk tanpa batas.">
                <input className="input" type="datetime-local" value={editor.endAt} onChange={(event) => setEditor({ ...editor, endAt: event.target.value })} />
              </Field>
            </div>
            <label className="checkbox-row">
              <input type="checkbox" checked={editor.isActive} onChange={(event) => setEditor({ ...editor, isActive: event.target.checked })} />
              <span>Aktif</span>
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

function isVisible(item: Announcement): boolean {
  const now = Date.now();
  return item.isActive && !item.archivedAt && item.startAt <= now && (item.endAt == null || item.endAt > now);
}
