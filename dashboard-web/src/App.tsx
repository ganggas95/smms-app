import { useEffect, useState } from "react";

interface Health {
  status: string;
  version: string;
  serverTime: string;
}

interface FeatureCard {
  title: string;
  description: string;
}

const FEATURES: FeatureCard[] = [
  { title: "Jadwal Shalat", description: "Input harian, impor CSV, dan tampilan bulanan." },
  { title: "Petugas", description: "Imam dan muazin untuk setiap waktu shalat." },
  { title: "Jumat", description: "Khatib, imam, muazin, bilal, dan tema khutbah." },
  { title: "Pengumuman", description: "Prioritas, periode tayang, dan status aktif." },
  { title: "Backup", description: "Ekspor dan pulihkan data masjid dengan aman." },
  { title: "Sistem", description: "Status jaringan, server, dan audit log." },
];

export function App() {
  const [health, setHealth] = useState<Health | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [qrVisible, setQrVisible] = useState(true);

  useEffect(() => {
    const controller = new AbortController();
    let cancelled = false;

    async function loadHealth() {
      try {
        const response = await fetch("/api/v1/health", {
          signal: controller.signal,
          headers: { Accept: "application/json" },
        });
        if (!response.ok) {
          throw new Error(`HTTP ${response.status}`);
        }
        const data = (await response.json()) as Health;
        if (!cancelled) {
          setHealth(data);
          setError(null);
        }
      } catch (cause) {
        if (!cancelled) {
          setHealth(null);
          setError(cause instanceof Error ? cause.message : "Tidak dapat menghubungi server");
        }
      }
    }

    void loadHealth();
    return () => {
      cancelled = true;
      controller.abort();
    };
  }, []);

  const serverTime = health
    ? new Date(health.serverTime).toLocaleString("id-ID")
    : null;

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">SMMS</span>
          <span className="brand-subtitle">Smart Mosque Management System</span>
        </div>
        <span className={`status-pill ${health ? "online" : "offline"}`}>
          {health ? "Server terhubung" : error ? "Server tidak terhubung" : "Menghubungkan..."}
        </span>
      </header>

      <main className="content">
        <section className="hero">
          <p className="eyebrow">Dashboard LAN</p>
          <h1>Kelola masjid dari jaringan lokal.</h1>
          <p className="lede">
            Dashboard ini berjalan langsung dari Android TV. Tidak memerlukan internet dan tidak
            mengirim data masjid ke layanan luar.
          </p>
        </section>

        <section className="grid">
          <article className="card">
            <h2>Server lokal</h2>
            <dl>
              <div>
                <dt>Status</dt>
                <dd>{health ? health.status : "tidak diketahui"}</dd>
              </div>
              <div>
                <dt>Versi aplikasi</dt>
                <dd>{health?.version ?? "—"}</dd>
              </div>
              <div>
                <dt>Waktu server</dt>
                <dd>{serverTime ?? "—"}</dd>
              </div>
              <div>
                <dt>Alamat</dt>
                <dd className="mono">{window.location.origin}</dd>
              </div>
            </dl>
            {error ? <p className="error">Pesan: {error}</p> : null}
          </article>

          <article className="card qr-card">
            <h2>QR akses</h2>
            {qrVisible ? (
              <img
                className="qr"
                src="/api/v1/system/qr.png"
                alt="QR code alamat dashboard"
                onError={() => setQrVisible(false)}
              />
            ) : (
              <p className="muted">QR belum tersedia. Pastikan TV terhubung ke LAN.</p>
            )}
            <p className="muted">
              Pindai untuk membuka dashboard dari HP. Alamat mengikuti IP TV saat ini.
            </p>
          </article>
        </section>

        <section>
          <h2 className="section-title">Modul pengelolaan</h2>
          <div className="feature-grid">
            {FEATURES.map((feature) => (
              <article className="feature" key={feature.title}>
                <h3>{feature.title}</h3>
                <p>{feature.description}</p>
                <span className="badge">Tahap berikutnya</span>
              </article>
            ))}
          </div>
        </section>
      </main>

      <footer className="footer">
        <span>SMMS V1.1 · Local-first</span>
        <span>Fondasi Phase 0 · build dashboard</span>
      </footer>
    </div>
  );
}
