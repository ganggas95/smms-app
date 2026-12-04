import { useState, type FormEvent } from "react";
import { apiPost, errorMessage } from "../lib/api";
import { useNotice } from "../lib/hooks";
import type { Admin } from "../lib/types";
import { Button, Card, Field, FormActions, Notice, PageHeader } from "../components/ui";

export function AccountPage({ admin, onLogout }: { admin: Admin; onLogout: () => void }) {
  const { notice, show, clear } = useNotice();
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (newPassword.length < 8) {
      show("error", "Password baru minimal 8 karakter.");
      return;
    }
    if (newPassword !== confirmation) {
      show("error", "Konfirmasi password tidak sama.");
      return;
    }
    setBusy(true);
    try {
      await apiPost<void>("/auth/password", { currentPassword, newPassword });
      show("success", "Password diubah. Silakan login kembali.");
      setCurrentPassword("");
      setNewPassword("");
      setConfirmation("");
      window.setTimeout(onLogout, 1200);
    } catch (cause) {
      show("error", errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="page-stack">
      <PageHeader title="Akun" description="Kelola kredensial takmir dan sesi dashboard." />
      <Notice notice={notice} onClose={clear} />
      <div className="split-grid">
        <Card title="Informasi akun">
          <dl className="kv">
            <div><dt>Username</dt><dd>{admin.username}</dd></div>
            <div><dt>Status</dt><dd>{admin.isActive ? "Aktif" : "Nonaktif"}</dd></div>
            <div><dt>Login terakhir</dt><dd>{admin.lastLoginAt ? new Date(admin.lastLoginAt).toLocaleString("id-ID") : "—"}</dd></div>
            <div><dt>Peran</dt><dd>Administrator / Takmir</dd></div>
          </dl>
          <p className="muted small">
            Satu peran admin untuk V1. Sesi disimpan sebagai cookie HttpOnly dan berlaku pada
            perangkat ini.
          </p>
          <FormActions>
            <Button variant="secondary" onClick={onLogout}>Keluar dari dashboard</Button>
          </FormActions>
        </Card>

        <Card title="Ubah password" description="Gunakan password yang kuat dan unik.">
          <form className="stack" onSubmit={submit}>
            <Field label="Password saat ini">
              <input className="input" type="password" autoComplete="current-password" value={currentPassword} onChange={(event) => setCurrentPassword(event.target.value)} />
            </Field>
            <Field label="Password baru" hint="Minimal 8 karakter.">
              <input className="input" type="password" autoComplete="new-password" value={newPassword} onChange={(event) => setNewPassword(event.target.value)} />
            </Field>
            <Field label="Ulangi password baru">
              <input className="input" type="password" autoComplete="new-password" value={confirmation} onChange={(event) => setConfirmation(event.target.value)} />
            </Field>
            <FormActions>
              <Button type="submit" disabled={busy}>{busy ? "Menyimpan..." : "Ubah password"}</Button>
            </FormActions>
          </form>
        </Card>
      </div>
    </div>
  );
}
