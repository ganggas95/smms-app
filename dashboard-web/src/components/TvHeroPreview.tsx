const HERO_PRAYERS = [
  { label: "Imsak", time: "04:16" },
  { label: "Subuh", time: "04:26" },
  { label: "Terbit", time: "05:50" },
  { label: "Zuhur", time: "12:03", active: true, countdown: "4:44:53" },
  { label: "Asar", time: "15:03" },
  { label: "Magrib", time: "17:58" },
  { label: "Isya", time: "18:59" },
];

/**
 * Static 16:9 mock of the "Sinematik" TV template. It intentionally uses placeholder content so
 * takmir can judge the component placement before uploading their own photo and schedule.
 */
export function TvHeroPreview() {
  return (
    <div className="tv-hero-preview" aria-label="Pratinjau tata letak tema Sinematik">
      <div className="tv-hero-top">
        <div className="tv-hero-clock">
          <div className="tv-hero-clock-time">
            <strong>
              07<span className="tv-hero-clock-colon">:</span>48
            </strong>
            <small>:12</small>
          </div>
          <span>🔊 Mode Muadzin</span>
        </div>
        <div className="tv-hero-identity">
          <strong>🕌 Nama Masjid</strong>
          <small>Alamat masjid tampil di sini</small>
        </div>
        <div className="tv-hero-dates">
          <strong>14 Shafar 1445 H</strong>
          <small>Kamis, 31 Agustus 2023</small>
        </div>
      </div>
      <div className="tv-hero-banner">Pengumuman aktif atau Jumat terdekat</div>
      <div className="tv-hero-gear" aria-hidden="true">⚙</div>
      <div className="tv-hero-strip">
        {HERO_PRAYERS.map((item) => (
          <div key={item.label} className={`tv-hero-item ${item.active ? "active" : ""}`.trim()}>
            <span>{item.label}</span>
            <strong>{item.time}</strong>
            {item.countdown ? <small>{item.countdown}</small> : null}
          </div>
        ))}
      </div>
    </div>
  );
}
