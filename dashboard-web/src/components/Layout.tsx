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
  { path: "/ramadhan", label: "Ramadhan", group: "Konten" },
  { path: "/pengajian", label: "Pengajian", group: "Konten" },
  { path: "/announcements", label: "Pengumuman", group: "Konten" },
  { path: "/display", label: "Tampilan TV", group: "Konten" },
  { path: "/inspirations", label: "Kata Mutiara", group: "Konten" },
  { path: "/audio", label: "Audio Pra-Shalat", group: "Konten" },
  { path: "/media", label: "Video & Live", group: "Konten" },
  { path: "/sync", label: "Sinkronisasi", group: "Sistem" },
  { path: "/power", label: "Daya & Sound System", group: "Sistem" },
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
  "/ramadhan": "Ramadhan",
  "/pengajian": "Pengajian & Banner Digital",
  "/announcements": "Pengumuman",
  "/display": "Tampilan TV",
  "/inspirations": "Kata Mutiara & Ayat",
  "/audio": "Audio Sebelum Shalat",
  "/media": "Video & Live",
  "/sync": "Sinkronisasi EQuran.id",
  "/power": "Daya & Sound System",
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

  useEffect(() => {
    if (!menuOpen) return;
    const previousOverflow = document.body.style.overflow;
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMenuOpen(false);
    };
    document.body.style.overflow = "hidden";
    window.addEventListener("keydown", closeOnEscape);
    return () => {
      document.body.style.overflow = previousOverflow;
      window.removeEventListener("keydown", closeOnEscape);
    };
  }, [menuOpen]);

  useEffect(() => {
    const desktop = window.matchMedia("(min-width: 1041px)");
    const closeOnDesktop = () => {
      if (desktop.matches) setMenuOpen(false);
    };
    desktop.addEventListener("change", closeOnDesktop);
    return () => desktop.removeEventListener("change", closeOnDesktop);
  }, []);

  return (
    <div className="app-shell">
      <button
        type="button"
        className="menu-button"
        onClick={() => setMenuOpen((value) => !value)}
        aria-label={menuOpen ? "Tutup menu" : "Buka menu"}
        aria-expanded={menuOpen}
        aria-controls="app-sidebar"
        title={menuOpen ? "Tutup menu" : "Buka menu"}
      >
        {menuOpen ? <CloseIcon /> : <MenuIcon />}
      </button>
      {menuOpen ? (
        <div
          className="sidebar-backdrop"
          onClick={() => setMenuOpen(false)}
          aria-hidden="true"
        />
      ) : null}
      <aside id="app-sidebar" className={`sidebar ${menuOpen ? "open" : ""}`.trim()}>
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
          <div className="topbar-title">
            <span className="topbar-kicker">SMMS V1.3</span>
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

function MenuIcon() {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false">
      <path d="M4 7h16M4 12h16M4 17h16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

function CloseIcon() {
  return (
    <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" focusable="false">
      <path d="M6 6l12 12M18 6L6 18" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
    </svg>
  );
}

function isActive(path: string, target: string): boolean {
  if (target === "/") return path === "/";
  return path === target || path.startsWith(`${target}/`);
}
