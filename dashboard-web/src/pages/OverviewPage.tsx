import { useEffect, useState } from "react";
import { apiGet } from "../lib/api";
import { useAsyncData } from "../lib/hooks";
import {
  PRAYER_LABEL,
  formatClock,
  formatDate,
  formatDateTime,
  formatDuration,
  currentTimeInZone,
  todayIso,
  PRAYERS,
} from "../lib/format";
import type {
  Announcement,
  Mosque,
  NetworkInfo,
  PrayerList,
  SyncStatus,
  SystemStatus,
} from "../lib/types";
import { Badge, Button, Card, EmptyState, ErrorState, Loading, PageHeader } from "../components/ui";
import { Link } from "../lib/router";

interface OverviewData {
  status: SystemStatus;
  network: NetworkInfo;
  mosque: Mosque | null;
  prayers: PrayerList;
  announcements: Announcement[];
  sync: SyncStatus | null;
  date: string;
}

export function OverviewPage() {
  const [now, setNow] = useState(new Date());
  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  const { data, error, loading, reload } = useAsyncData<OverviewData>(async () => {
    const mosque = await apiGet<Mosque>("/mosque/profile").catch(() => null);
    const date = todayIso(mosque?.timezone);
    const [status, network, prayers, announcements, sync] = await Promise.all([
      apiGet<SystemStatus>("/system/status"),
      apiGet<NetworkInfo>("/system/network"),
      apiGet<PrayerList>(`/prayers?date=${date}`),
      apiGet<Announcement[]>("/announcements?active=true").catch(() => []),
      apiGet<SyncStatus>("/sync/status").catch(() => null),
    ]);
    return { status, network, mosque, prayers, announcements, sync, date };
  }, []);

  if (loading && !data) return <Loading label="Memuat ringkasan masjid..." />;
  if (error || !data) return <ErrorState message={error ?? "Data tidak tersedia."} onRetry={reload} />;

  const zone = data.mosque?.timezone;
  const sortedPrayers = [...data.prayers.items].sort(
    (left, right) => PRAYERS.indexOf(left.prayer as (typeof PRAYERS)[number]) -
      PRAYERS.indexOf(right.prayer as (typeof PRAYERS)[number]),
  );
  const currentTime = currentTimeInZone(zone);
  const upcoming = sortedPrayers.find((prayer) => prayer.time > currentTime);
  const nextLabel = upcoming
    ? `${PRAYER_LABEL[upcoming.prayer] ?? upcoming.prayer} · ${upcoming.time}`
    : "Subuh besok";

  return (
    <div className="page-stack">
      <PageHeader
        title={`Assalamu'alaikum${data.mosque?.name ? `, ${data.mosque.name}` : ""}`}
        description="Ringkasan operasional masjid dan status perangkat."
        actions={
          <>
            <Link className="button secondary" to="/prayers">Kelola jadwal</Link>
            <Link className="button primary" to="/sync">Sinkronisasi</Link>
          </>
        }
      />

      <section className="hero-card">
        <div>
          <p className="eyebrow">Hari ini</p>
          <h2>{formatDate(data.date)}</h2>
          <p className="muted">
            {formatClock(now, zone)} · {data.mosque?.timezone ?? "Asia/Makassar"}
          </p>
        </div>
        <div className="hero-next">
          <span>Shalat berikutnya</span>
          <strong>{nextLabel}</strong>
          <Badge tone={data.sync?.enabled ? "teal" : "neutral"}>
            {data.sync?.enabled ? "Sync aktif" : "Jadwal lokal"}
          </Badge>
        </div>
      </section>

      <div className="stat-grid">
        <Stat label="Server" value={data.status.databaseHealthy ? "Sehat" : "Perlu cek"} tone={data.status.databaseHealthy ? "teal" : "amber"} />
        <Stat label="Uptime" value={formatDuration(data.status.uptimeSeconds)} />
        <Stat label="Port" value={String(data.status.serverPort)} />
        <Stat label="Pengumuman aktif" value={String(data.announcements.length)} />
        <Stat label="Antrean sync" value={String(data.sync?.pendingCount ?? 0)} tone={(data.sync?.pendingCount ?? 0) > 0 ? "amber" : "teal"} />
      </div>

      <div className="dashboard-grid">
        <Card
          title="Jadwal hari ini"
          description="Lima waktu shalat dari database lokal."
          actions={<Link className="text-link" to="/prayers">Lihat bulanan →</Link>}
        >
          {sortedPrayers.length === 0 ? (
            <EmptyState title="Belum ada jadwal" description="Tambahkan jadwal manual atau sinkronkan EQuran.id." />
          ) : (
            <ul className="prayer-list">
              {sortedPrayers.map((prayer) => {
                const isNext = upcoming?.id === prayer.id;
                return (
                  <li key={prayer.id} className={isNext ? "next" : ""}>
                    <span>{PRAYER_LABEL[prayer.prayer] ?? prayer.prayer}</span>
                    <strong>{prayer.time}</strong>
                    <Badge tone={prayer.source === "SYNC" ? "teal" : "neutral"}>
                      {prayer.source}
                    </Badge>
                  </li>
                );
              })}
            </ul>
          )}
          {data.mosque?.name ? (
            <p className="muted small">
              Zona waktu: {data.mosque.timezone} · offset Hijriah {data.mosque.hijriOffsetDays} hari
            </p>
          ) : (
            <p className="muted small">Profil masjid belum diisi. <Link to="/mosque">Lengkapi profil →</Link></p>
          )}
        </Card>

        <Card title="Akses dashboard" description="Pindai QR dari HP di jaringan yang sama.">
          <div className="qr-wrap">
            <img
              className="qr"
              src="/api/v1/system/qr.png"
              alt="QR alamat dashboard SMMS"
            />
            <div>
              <p className="mono small">{data.network.url ?? "Alamat LAN belum tersedia"}</p>
              <p className="muted small">
                {data.network.connected ? "Jaringan aktif" : "Jaringan tidak terhubung"}
              </p>
              <Link className="text-link" to="/system">Status perangkat →</Link>
            </div>
          </div>
        </Card>

        <Card
          title="Sinkronisasi"
          description={data.sync?.attribution ?? "Provider belum diatur"}
          actions={<Link className="text-link" to="/sync">Buka sync →</Link>}
        >
          {data.sync ? (
            <dl className="kv">
              <div><dt>Status</dt><dd><Badge tone={data.sync.status === "ERROR" ? "amber" : "teal"}>{data.sync.status}</Badge></dd></div>
              <div><dt>Provider</dt><dd>{data.sync.provider}</dd></div>
              <div><dt>Lokasi</dt><dd>{data.sync.location ? `${data.sync.location.kabkota}, ${data.sync.location.province}` : "Belum diatur"}</dd></div>
              <div><dt>Terakhir sukses</dt><dd>{formatDateTime(data.sync.lastSuccessAt)}</dd></div>
              <div><dt>Menunggu review</dt><dd>{data.sync.pendingCount}</dd></div>
            </dl>
          ) : (
            <EmptyState title="Sync belum tersedia" description="Periksa koneksi server lalu buka halaman sinkronisasi." />
          )}
        </Card>

        <Card
          title="Pengumuman aktif"
          actions={<Link className="text-link" to="/announcements">Kelola →</Link>}
        >
          {data.announcements.length === 0 ? (
            <EmptyState title="Tidak ada pengumuman aktif" description="Pengumuman akan tampil di TV sesuai periode tayang." />
          ) : (
            <ul className="announcement-list">
              {data.announcements.slice(0, 3).map((item) => (
                <li key={item.id}>
                  <strong>{item.title}</strong>
                  <p>{item.content}</p>
                  <span className="muted small">Prioritas {item.priority}</span>
                </li>
              ))}
            </ul>
          )}
        </Card>
      </div>

      <Card title="Pintasan" description="Halaman yang sering dipakai takmir.">
        <div className="quick-grid">
          <QuickLink to="/assignments" label="Penugasan hari ini" detail="Atur imam dan muazin" />
          <QuickLink to="/friday" label="Jadwal Jumat" detail="Khatib, imam, muazin, bilal" />
          <QuickLink to="/iqamah" label="Iqamah" detail="Interval dan override" />
          <QuickLink to="/display" label="Tampilan TV" detail="Durasi dan urutan slide" />
        </div>
      </Card>

      <div className="page-actions end">
        <Button variant="secondary" onClick={reload}>Segarkan data</Button>
      </div>
    </div>
  );
}

function Stat({ label, value, tone = "neutral" }: { label: string; value: string; tone?: string }) {
  return (
    <div className={`stat ${tone}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function QuickLink({ to, label, detail }: { to: string; label: string; detail: string }) {
  return (
    <Link className="quick-link" to={to}>
      <strong>{label}</strong>
      <span>{detail}</span>
    </Link>
  );
}
