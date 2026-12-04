import { useState, type FormEvent } from "react";
import { apiDelete, apiGet, apiPost, apiPut, errorMessage } from "../lib/api";
import { useAsyncData, useNotice } from "../lib/hooks";
import type { FridayService, Officer } from "../lib/types";
import { FRIDAY_ROLES, ROLE_LABEL, formatDate, nextFridayIso, todayIso } from "../lib/format";
import { Badge, Button, Card, EmptyState, ErrorState, Field, Loading, Modal, Notice, PageHeader, Toolbar } from "../components/ui";

interface FridayData {
  services: { items: FridayService[] };
  officers: Officer[];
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
    const [services, officers] = await Promise.all([
      apiGet<{ items: FridayService[] }>(`/friday-services?from=${todayIso()}&limit=20`),
      apiGet<Officer[]>("/officers"),
    ]);
    return { services, officers };
  }, []);
  const [editor, setEditor] = useState<Editor | null>(null);
  const [busy, setBusy] = useState(false);

  const activeOfficers = (data?.officers ?? []).filter((officer) => officer.isActive);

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
