import { useEffect, useState, type ReactNode } from "react";
import type { Admin } from "../lib/types";
import { Link } from "../lib/router";

interface NavItem {
  path: string;
  label: string;
  group: string;
}

const NAV: NavItem[] = [
  { path: "/", label: "Ringkasan", group: "Utama" },
  { path: "/mosque", label: "Masjid", group: "Data" },
  { path: "/prayers", label: "Jadwal Shalat", group: "Data" },
  { path: "/iqamah", label: "Iqamah", group: "Data" },
  { path: "/officers", label: "Petugas", group: "Data" },
  { path: "/assignments", label: "Penugasan", group: "Data" },
  { path: "/friday", label: "Jumat", group: "Konten" },
  { path: "/announcements", label: "Pengumuman", group: "Konten" },
  { path: "/display", label: "Tampilan TV", group: "Konten" },
  { path: "/inspirations", label: "Kata Mutiara", group: "Konten" },
  { path: "/audio", label: "Audio Pra-Shalat", group: "Konten" },
  { path: "/media", label: "Video & Live", group: "Konten" },
  { path: "/sync", label: "Sinkronisasi", group: "Sistem" },
  { path: "/system", label: "Sistem & Audit", group: "Sistem" },
  { path: "/backup", label: "Backup", group: "Sistem" },
  { path: "/account", label: "Akun", group: "Sistem" },
];

const TITLES: Record<string, string> = {
  "/": "Ringkasan",
  "/mosque": "Data Masjid",
  "/prayers": "Jadwal Shalat",
  "/iqamah": "Iqamah",
  "/officers": "Petugas",
  "/assignments": "Penugasan Petugas",
  "/friday": "Jadwal Jumat",
  "/announcements": "Pengumuman",
  "/display": "Tampilan TV",
  "/inspirations": "Kata Mutiara & Ayat",
  "/audio": "Audio Sebelum Shalat",
  "/media": "Video & Live",
  "/sync": "Sinkronisasi EQuran.id",
  "/system": "Sistem & Audit",
  "/backup": "Backup & Restore",
  "/account": "Akun",
};

export function Layout({
  admin,
  path,
  onLogout,
  children,
}: {
  admin: Admin;
  path: string;
  onLogout: () => void;
  children: ReactNode;
}) {
  const [menuOpen, setMenuOpen] = useState(false);
  const groups = NAV.reduce<Record<string, NavItem[]>>((result, item) => {
    result[item.group] = [...(result[item.group] ?? []), item];
    return result;
  }, {});

  useEffect(() => {
    setMenuOpen(false);
  }, [path]);

  return (
    <div className="app-shell">
      {menuOpen ? (
        <div
          className="sidebar-backdrop"
          onClick={() => setMenuOpen(false)}
          aria-hidden="true"
        />
      ) : null}
      <aside className={`sidebar ${menuOpen ? "open" : ""}`.trim()}>
        <Link className="sidebar-brand" to="/">
          <span className="brand-mark">SMMS</span>
          <span className="brand-subtitle">Panel Takmir</span>
        </Link>
        <nav className="sidebar-nav" aria-label="Navigasi utama">
          {Object.entries(groups).map(([group, items]) => (
            <div className="nav-group" key={group}>
              <span className="nav-group-label">{group}</span>
              {items.map((item) => (
                <Link
                  key={item.path}
                  to={item.path}
                  className={`nav-link ${isActive(path, item.path) ? "active" : ""}`.trim()}
                >
                  {item.label}
                </Link>
              ))}
            </div>
          ))}
        </nav>
        <div className="sidebar-footer">
          <div className="admin-chip">
            <span className="avatar">{admin.username.slice(0, 1).toUpperCase()}</span>
            <div>
              <strong>{admin.username}</strong>
              <span className="muted">Administrator</span>
            </div>
          </div>
          <button type="button" className="button ghost small" onClick={onLogout}>
            Keluar
          </button>
        </div>
      </aside>

      <div className="main-column">
        <header className="topbar">
          <button
            type="button"
            className="menu-button"
            onClick={() => setMenuOpen((value) => !value)}
            aria-label="Buka menu"
            aria-expanded={menuOpen}
          >
            ☰
          </button>
          <div>
            <span className="topbar-kicker">SMMS V1.1</span>
            <strong>{TITLES[path] ?? "Panel"}</strong>
          </div>
          <div className="topbar-right">
            <span className="status-dot online" />
            <span className="muted">Server lokal</span>
          </div>
        </header>
        <main className="content">{children}</main>
        <footer className="footer">
          <span>SMMS · Smart Mosque Management System</span>
          <span>&copy; Takmir Masjid Al-Hikmah Kerurak · {new Date().getFullYear()}</span>
        </footer>
      </div>
    </div>
  );
}

function isActive(path: string, target: string): boolean {
  if (target === "/") return path === "/";
  return path === target || path.startsWith(`${target}/`);
}
