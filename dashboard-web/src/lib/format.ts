export const PRAYERS = ["SUBUH", "ZUHUR", "ASAR", "MAGRIB", "ISYA"] as const;
export const FRIDAY_ROLES = ["KHATIB", "IMAM", "MUAZIN", "BILAL"] as const;
export const OFFICER_CATEGORIES = ["IMAM", "MUAZIN", "KHATIB", "BILAL"] as const;
export const DISPLAY_SLIDES = ["PRAYER", "OFFICERS", "FRIDAY", "TARAWIH", "ANNOUNCEMENTS", "MEDIA", "PENGAJIAN"] as const;
export const AUXILIARY_TIMES = ["IMSAK", "TERBIT", "DHUHA"] as const;
export const MEDIA_CATEGORIES = ["QURAN", "TILAWAH", "TARHIM", "SHOLAWAT", "ADZAN", "IQAMAH", "IMSAK"] as const;
export const RAMADHAN_ROLES = ["IMAM", "BILAL", "DOA", "KULTUM"] as const;

export const PRAYER_LABEL: Record<string, string> = {
  SUBUH: "Subuh",
  ZUHUR: "Zuhur",
  ASAR: "Asar",
  MAGRIB: "Magrib",
  ISYA: "Isya",
};

export const AUXILIARY_LABEL: Record<string, string> = {
  IMSAK: "Imsak",
  TERBIT: "Terbit",
  DHUHA: "Dhuha",
};

export const MEDIA_CATEGORY_LABEL: Record<string, string> = {
  QURAN: "Qur'an",
  TILAWAH: "Tilawah",
  TARHIM: "Tarhim",
  SHOLAWAT: "Sholawat",
  ADZAN: "Azan",
  IQAMAH: "Iqamah",
  IMSAK: "Imsak",
};

export const RAMADHAN_ROLE_LABEL: Record<string, string> = {
  IMAM: "Imam",
  BILAL: "Bilal",
  DOA: "Do'a",
  KULTUM: "Kultum/Pidato",
};

export const ROLE_LABEL: Record<string, string> = {
  KHATIB: "Khatib",
  IMAM: "Imam",
  MUAZIN: "Muazin",
  BILAL: "Bilal",
};

export const CATEGORY_LABEL: Record<string, string> = {
  IMAM: "Imam",
  MUAZIN: "Muazin",
  KHATIB: "Khatib",
  BILAL: "Bilal",
};

export const SLIDE_LABEL: Record<string, string> = {
  PRAYER: "Jadwal Shalat",
  OFFICERS: "Petugas",
  FRIDAY: "Informasi Jumat",
  TARAWIH: "Petugas Tarawih",
  ANNOUNCEMENTS: "Pengumuman",
  MEDIA: "Video / Live",
  PENGAJIAN: "Banner Pengajian",
};

export const SOURCE_LABEL: Record<string, string> = {
  MANUAL: "Manual",
  CSV: "CSV",
  SYNC: "Sync",
};

export function dateInZone(date: Date = new Date(), timeZone?: string): string {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(date);
  const values = Object.fromEntries(parts.map((part) => [part.type, part.value]));
  return `${values.year}-${values.month}-${values.day}`;
}

export function todayIso(timeZone?: string): string {
  return dateInZone(new Date(), timeZone);
}

export function currentMonth(): string {
  return todayIso().slice(0, 7);
}

export function daysOfMonth(month: string): string[] {
  const [year, monthNumber] = month.split("-").map(Number);
  const count = new Date(year, monthNumber, 0).getDate();
  return Array.from({ length: count }, (_, index) => {
    const day = String(index + 1).padStart(2, "0");
    return `${month}-${day}`;
  });
}

export function formatDate(value: string, options: Intl.DateTimeFormatOptions = {}): string {
  if (!value) return "—";
  const date = new Date(`${value}T12:00:00`);
  return new Intl.DateTimeFormat("id-ID", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
    ...options,
  }).format(date);
}

export function formatShortDate(value: string): string {
  return formatDate(value, { weekday: "short", year: undefined });
}

export function formatDateTime(value: number | null | undefined): string {
  if (!value) return "—";
  return new Intl.DateTimeFormat("id-ID", {
    dateStyle: "medium",
    timeStyle: "short",
  }).format(new Date(value));
}

export function formatDuration(totalSeconds: number): string {
  const seconds = Math.max(0, Math.floor(totalSeconds));
  const days = Math.floor(seconds / 86400);
  const hours = Math.floor((seconds % 86400) / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  if (days > 0) return `${days} hari ${hours} jam`;
  if (hours > 0) return `${hours} jam ${minutes} menit`;
  return `${minutes} menit`;
}

export function monthLabel(month: string): string {
  const date = new Date(`${month}-01T12:00:00`);
  return new Intl.DateTimeFormat("id-ID", { month: "long", year: "numeric" }).format(date);
}

export function toDateTimeLocal(value: number | null | undefined): string {
  if (value == null) return "";
  const date = new Date(value);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

export function fromDateTimeLocal(value: string): number | null {
  if (!value) return null;
  const parsed = new Date(value).getTime();
  return Number.isNaN(parsed) ? null : parsed;
}

export function nextFridayIso(): string {
  const date = new Date();
  const day = date.getDay();
  const offset = (5 - day + 7) % 7 || 7;
  date.setDate(date.getDate() + offset);
  return dateInZone(date);
}

export function currentTimeInZone(timeZone?: string): string {
  return new Intl.DateTimeFormat("en-GB", {
    timeZone,
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(new Date());
}

export function formatClock(value: Date, timeZone?: string): string {
  return new Intl.DateTimeFormat("id-ID", {
    timeZone,
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  }).format(value);
}

export interface PengajianStatus {
  label: string;
  tone: string;
}

export function formatTimeRange(startTime: string, endTime: string): string {
  return `${startTime} – ${endTime}`;
}

export function pengajianStatus(
  event: { date: string; startTime: string; endTime: string; isEnabled: boolean },
  now: { date: string; time: string } = { date: todayIso(), time: currentTimeInZone() },
): PengajianStatus {
  if (!event.isEnabled) return { label: "Nonaktif", tone: "neutral" };
  if (event.date > now.date) return { label: "Akan datang", tone: "blue" };
  if (event.date < now.date) return { label: "Selesai", tone: "neutral" };
  if (now.time < event.startTime) return { label: "Hari ini", tone: "amber" };
  if (now.time < event.endTime) return { label: "Sedang berlangsung", tone: "teal" };
  return { label: "Selesai", tone: "neutral" };
}
