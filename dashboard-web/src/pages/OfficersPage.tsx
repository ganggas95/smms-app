import { useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPatch, apiPost, errorMessage } from "../lib/api";
import { useAsyncData, useNotice, usePagination } from "../lib/hooks";
import type { Officer } from "../lib/types";
import { CATEGORY_LABEL, OFFICER_CATEGORIES } from "../lib/format";
import { Badge, Button, Card, ErrorState, Field, Loading, Modal, Notice, PageHeader, Pagination, Toolbar } from "../components/ui";

interface Editor {
  item: Officer | null;
  name: string;
  category: string;
  phone: string;
  notes: string;
}

export function OfficersPage() {
  const { notice, show, clear } = useNotice();
  const { data, error, loading, reload } = useAsyncData<Officer[]>(() => apiGet("/officers"), []);
  const [editor, setEditor] = useState<Editor | null>(null);
  const [search, setSearch] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("");
  const [statusFilter, setStatusFilter] = useState<"ALL" | "ACTIVE" | "ARCHIVED">("ALL");
  const [busy, setBusy] = useState(false);

  const officers = (data ?? []).filter((officer) => {
    if (categoryFilter && officer.category !== categoryFilter) return false;
    if (statusFilter === "ACTIVE" && !officer.isActive) return false;
    if (statusFilter === "ARCHIVED" && officer.isActive) return false;
    const needle = search.trim().toLowerCase();
    return !needle || officer.name.toLowerCase().includes(needle) || officer.category.toLowerCase().includes(needle);
  });
  const pagination = usePagination(officers, 10);

  function openCreate() {
    setEditor({ item: null, name: "", category: "IMAM", phone: "", notes: "" });
  }

  function openEdit(item: Officer) {
    setEditor({
      item,
      name: item.name,
      category: item.category,
      phone: item.phone ?? "",
      notes: item.notes ?? "",
    });
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    if (!editor.name.trim()) {
      show("error", "Nama petugas wajib diisi.");
      return;
    }
    setBusy(true);
    try {
      const body = {
        name: editor.name.trim(),
        category: editor.category,
        phone: editor.phone.trim() || null,
        notes: editor.notes.trim() || null,
      };
      if (editor.item) {
        await apiPatch<Officer>(`/officers/${editor.item.id}`, body);
        show("success", "Data petugas diperbarui.");
      } else {
        await apiPost<Officer>("/officers", body);
        show("success", "Petugas ditambahkan.");
      }
      setEditor(null);
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  async function archive(item: Officer) {
    if (!window.confirm(`Arsipkan ${item.name}? Riwayat penugasan tetap tersimpan.`)) return;
    setBusy(true);
    try {
      await apiDelete(`/officers/${item.id}`);
      show("success", "Petugas diarsipkan.");
      reload();
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  if (loading && !data) return <Loading label="Memuat daftar petugas..." />;
  if (error || !data) return <ErrorState message={error ?? "Daftar petugas tidak tersedia."} onRetry={reload} />;

  return (
    <div className="page-stack">
      <PageHeader
        title="Petugas"
        description="Imam, muazin, khatib, dan bilal yang dapat ditugaskan."
        actions={<Button onClick={openCreate}>Tambah petugas</Button>}
      />
      <Notice notice={notice} onClose={clear} />
      <Card>
        <Toolbar>
          <div className="filter-group">
            <input
              className="input search-input"
              placeholder="Cari nama atau kategori..."
              value={search}
              onChange={(event) => {
                setSearch(event.target.value);
                pagination.setPage(1);
              }}
            />
            <select
              className="input"
              style={{ width: "auto", minWidth: 150 }}
              value={categoryFilter}
              onChange={(event) => {
                setCategoryFilter(event.target.value);
                pagination.setPage(1);
              }}
              aria-label="Filter kategori petugas"
            >
              <option value="">Semua kategori</option>
              {OFFICER_CATEGORIES.map((category) => (
                <option key={category} value={category}>{CATEGORY_LABEL[category]}</option>
              ))}
            </select>
            <select
              className="input"
              style={{ width: "auto", minWidth: 140 }}
              value={statusFilter}
              onChange={(event) => {
                setStatusFilter(event.target.value as "ALL" | "ACTIVE" | "ARCHIVED");
                pagination.setPage(1);
              }}
              aria-label="Filter status petugas"
            >
              <option value="ALL">Semua status</option>
              <option value="ACTIVE">Aktif</option>
              <option value="ARCHIVED">Arsip</option>
            </select>
          </div>
          <Badge tone="neutral">{officers.length} petugas</Badge>
        </Toolbar>
        {officers.length === 0 ? (
          <p className="muted">Belum ada petugas yang cocok. Tambahkan petugas untuk mulai menyusun penugasan.</p>
        ) : (
          <>
            <div className="table-scroll">
              <table className="data-table">
                <thead><tr><th>Nama</th><th>Kategori</th><th>Kontak</th><th>Status</th><th /></tr></thead>
                <tbody>
                  {pagination.pageItems.map((officer) => (
                    <tr key={officer.id}>
                      <td><strong>{officer.name}</strong>{officer.notes ? <div className="muted small">{officer.notes}</div> : null}</td>
                      <td>{CATEGORY_LABEL[officer.category] ?? officer.category}</td>
                      <td>{officer.phone || <span className="muted">—</span>}</td>
                      <td><Badge tone={officer.isActive ? "teal" : "neutral"}>{officer.isActive ? "Aktif" : "Arsip"}</Badge></td>
                      <td className="actions-cell">
                        <Button variant="ghost" onClick={() => openEdit(officer)}>Ubah</Button>
                        {officer.isActive ? <Button variant="danger" onClick={() => archive(officer)} disabled={busy}>Arsipkan</Button> : null}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={pagination.page}
              totalPages={pagination.totalPages}
              totalItems={pagination.totalItems}
              pageSize={pagination.pageSize}
              onPageChange={pagination.setPage}
              onPageSizeChange={pagination.setPageSize}
            />
          </>
        )}
      </Card>

      {editor ? (
        <Modal title={editor.item ? "Ubah petugas" : "Tambah petugas"} onClose={() => setEditor(null)}>
          <form className="stack" onSubmit={save}>
            <Field label="Nama lengkap">
              <input className="input" autoFocus value={editor.name} onChange={(event) => setEditor({ ...editor, name: event.target.value })} />
            </Field>
            <div className="form-grid two">
              <Field label="Kategori">
                <select className="input" value={editor.category} onChange={(event) => setEditor({ ...editor, category: event.target.value })}>
                  {OFFICER_CATEGORIES.map((category) => <option key={category} value={category}>{CATEGORY_LABEL[category]}</option>)}
                </select>
              </Field>
              <Field label="Kontak">
                <input className="input" value={editor.phone} onChange={(event) => setEditor({ ...editor, phone: event.target.value })} placeholder="Opsional" />
              </Field>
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
