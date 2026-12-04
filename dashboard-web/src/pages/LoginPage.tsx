import { useState, type FormEvent } from "react";
import { apiPost, errorMessage } from "../lib/api";
import type { AuthResponse } from "../lib/types";

export function LoginPage({ onAuthenticated }: { onAuthenticated: (result: AuthResponse) => void }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setBusy(true);
    try {
      const result = await apiPost<AuthResponse>("/auth/login", { username, password });
      onAuthenticated(result);
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-shell">
      <div className="auth-panel">
        <div className="auth-brand">
          <span className="brand-mark">SMMS</span>
          <span className="brand-subtitle">Smart Mosque Management System</span>
        </div>
        <p className="eyebrow">Masuk takmir</p>
        <h1>Kelola masjid dari sini.</h1>
        <p className="lede">Gunakan akun yang dibuat saat penyiapan pertama di TV.</p>
        <form className="stack" onSubmit={submit}>
          <label className="field">
            <span className="field-label">Username</span>
            <input
              autoFocus
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              autoComplete="username"
              className="input"
            />
          </label>
          <label className="field">
            <span className="field-label">Password</span>
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              className="input"
            />
          </label>
          {error ? <div className="notice error">{error}</div> : null}
          <button className="button primary" type="submit" disabled={busy}>
            {busy ? "Memeriksa..." : "Masuk"}
          </button>
        </form>
        <p className="auth-footnote">
          Hubungkan perangkat ke jaringan yang sama dengan TV. Akses internet tidak diperlukan.
        </p>
      </div>
      <aside className="auth-side">
        <div className="auth-side-content">
          <p className="eyebrow">Dashboard lokal</p>
          <h2>Satu tempat untuk operasional masjid.</h2>
          <p>
            Perubahan jadwal, petugas, dan pengumuman langsung terlihat di layar TV tanpa
            memerlukan internet.
          </p>
          <div className="auth-quote">
            “Yang penting bukan hanya tampilannya, tetapi jadwal yang benar dan petugas yang siap.”
          </div>
        </div>
      </aside>
    </div>
  );
}
