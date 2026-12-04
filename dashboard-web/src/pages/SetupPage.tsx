import { useState, type FormEvent } from "react";
import { apiPost, errorMessage } from "../lib/api";
import type { AuthResponse } from "../lib/types";

export function SetupPage({ onAuthenticated }: { onAuthenticated: (result: AuthResponse) => void }) {
  const [pin, setPin] = useState("");
  const [username, setUsername] = useState("takmir");
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (pin.trim().length < 4) {
      setError("Masukkan PIN yang tampil di layar TV.");
      return;
    }
    if (username.trim().length < 3) {
      setError("Username minimal 3 karakter.");
      return;
    }
    if (password.length < 8) {
      setError("Password minimal 8 karakter.");
      return;
    }
    if (password !== confirmation) {
      setError("Konfirmasi password tidak sama.");
      return;
    }
    setBusy(true);
    try {
      const result = await apiPost<AuthResponse>("/setup", {
        pin: pin.trim(),
        username: username.trim(),
        password,
      });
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
        <p className="eyebrow">Penyiapan pertama</p>
        <h1>Buat akun takmir</h1>
        <p className="lede">
          PIN ditampilkan di layar TV. Dashboard hanya dapat diakses dari jaringan lokal yang sama.
        </p>
        <form className="stack" onSubmit={submit}>
          <label className="field">
            <span className="field-label">PIN dari TV</span>
            <input
              autoFocus
              value={pin}
              onChange={(event) => setPin(event.target.value)}
              inputMode="numeric"
              placeholder="Contoh: 4821"
              className="input pin-input"
            />
          </label>
          <label className="field">
            <span className="field-label">Username</span>
            <input
              value={username}
              onChange={(event) => setUsername(event.target.value)}
              autoComplete="username"
              className="input"
            />
          </label>
          <div className="form-grid two">
            <label className="field">
              <span className="field-label">Password</span>
              <input
                type="password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                autoComplete="new-password"
                className="input"
              />
              <span className="field-hint">Minimal 8 karakter.</span>
            </label>
            <label className="field">
              <span className="field-label">Ulangi password</span>
              <input
                type="password"
                value={confirmation}
                onChange={(event) => setConfirmation(event.target.value)}
                autoComplete="new-password"
                className="input"
              />
            </label>
          </div>
          {error ? <div className="notice error">{error}</div> : null}
          <button className="button primary" type="submit" disabled={busy}>
            {busy ? "Menyiapkan..." : "Aktifkan dashboard"}
          </button>
        </form>
        <p className="auth-footnote">
          Belum melihat PIN? Tekan OK pada remote TV untuk membuka status perangkat.
        </p>
      </div>
      <aside className="auth-side">
        <div className="auth-side-content">
          <p className="eyebrow">Local-first</p>
          <h2>Data masjid tidak meninggalkan perangkat.</h2>
          <p>
            Server, database, dan dashboard berjalan di Android TV. Akses dari HP atau laptop
            melalui alamat LAN yang sama.
          </p>
          <ul className="check-list">
            <li>Jadwal shalat & iqamah</li>
            <li>Petugas dan penugasan harian</li>
            <li>Jumat dan pengumuman</li>
            <li>Sync EQuran.id opsional</li>
          </ul>
        </div>
      </aside>
    </div>
  );
}
