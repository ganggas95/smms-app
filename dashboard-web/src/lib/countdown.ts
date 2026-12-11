import type { CountdownCopy, CountdownWording } from "./types";

// Keep these values in sync with CountdownWording.kt in the Android app.
export const COUNTDOWN_LIMITS = {
  title: 80,
  body: 400,
  source: 120,
} as const;

export type CountdownKind =
  | "preAzan"
  | "azan"
  | "preIqamah"
  | "iqamah"
  | "recovery"
  | "fridayKhutbah"
  | "fridayShalat";

export interface CountdownStateDefinition {
  kind: CountdownKind;
  label: string;
  defaultCopy: CountdownCopy;
  fallbackTitle: string;
  samplePrayerLabel: string;
  sampleTargetTime: string;
}

export const COUNTDOWN_STATES: CountdownStateDefinition[] = [
  {
    kind: "preAzan",
    label: "Menjelang Azan",
    fallbackTitle: "Menjelang {shalat} - {jam}",
    samplePrayerLabel: "Maghrib",
    sampleTargetTime: "18:59",
    defaultCopy: {
      title: "Menjelang {shalat} - {jam}",
      body: '"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat."',
      source: "HR. Bukhari",
      silentIcons: false,
    },
  },
  {
    kind: "azan",
    label: "Waktu Azan",
    fallbackTitle: "Azan {shalat}",
    samplePrayerLabel: "Maghrib",
    sampleTargetTime: "18:59",
    defaultCopy: {
      title: "Azan {shalat}",
      body: "Seruan azan dikumandangkan",
      source: "",
      silentIcons: false,
    },
  },
  {
    kind: "preIqamah",
    label: "Menjelang Iqamah",
    fallbackTitle: "Menjelang Iqamah",
    samplePrayerLabel: "Maghrib",
    sampleTargetTime: "19:09",
    defaultCopy: {
      title: "Menjelang Iqamah",
      body: "Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih",
      source: "",
      silentIcons: true,
    },
  },
  {
    kind: "iqamah",
    label: "Waktu Iqamah",
    fallbackTitle: "Waktu Iqamah {shalat}",
    samplePrayerLabel: "Maghrib",
    sampleTargetTime: "19:09",
    defaultCopy: {
      title: "Waktu Iqamah {shalat}",
      body: "Iqamah dikumandangkan",
      source: "",
      silentIcons: true,
    },
  },
  {
    kind: "recovery",
    label: "Shalat Berjamaah",
    fallbackTitle: "Shalat {shalat} Berjamaah",
    samplePrayerLabel: "Maghrib",
    sampleTargetTime: "19:09",
    defaultCopy: {
      title: "Shalat {shalat} Berjamaah",
      body: "Mohon tenang, shalat {shalat} sedang berlangsung",
      source: "",
      silentIcons: true,
    },
  },
  {
    kind: "fridayKhutbah",
    label: "Khutbah Jumat",
    fallbackTitle: "Khutbah Jumat",
    samplePrayerLabel: "Jumat",
    sampleTargetTime: "11:59",
    defaultCopy: {
      title: "Khutbah Jumat",
      body: "Mohon tenang, khutbah sedang berlangsung",
      source: "",
      silentIcons: true,
    },
  },
  {
    kind: "fridayShalat",
    label: "Shalat Jumat",
    fallbackTitle: "Shalat Jumat",
    samplePrayerLabel: "Jumat",
    sampleTargetTime: "11:59",
    defaultCopy: {
      title: "Shalat Jumat",
      body: "Marilah menunaikan shalat Jumat",
      source: "",
      silentIcons: true,
    },
  },
];

export const DEFAULT_COUNTDOWN_WORDING: CountdownWording = {
  preAzan: COUNTDOWN_STATES[0].defaultCopy,
  azan: COUNTDOWN_STATES[1].defaultCopy,
  preIqamah: COUNTDOWN_STATES[2].defaultCopy,
  iqamah: COUNTDOWN_STATES[3].defaultCopy,
  recovery: COUNTDOWN_STATES[4].defaultCopy,
  fridayKhutbah: COUNTDOWN_STATES[5].defaultCopy,
  fridayShalat: COUNTDOWN_STATES[6].defaultCopy,
};

export interface CountdownPreviewContext {
  prayerLabel: string;
  targetTime: string;
  mosqueName: string;
  hijriDate: string;
}

const TOKEN = /\{(shalat|jam|masjid|hijriah)\}/gi;

export function resolveCountdownText(text: string, context: CountdownPreviewContext): string {
  return text.replace(TOKEN, (match, token: string) => {
    switch (token.toLowerCase()) {
      case "shalat":
        return context.prayerLabel;
      case "jam":
        return context.targetTime;
      case "masjid":
        return context.mosqueName;
      case "hijriah":
        return context.hijriDate;
      default:
        return match;
    }
  });
}

export function resolveCountdownPreview(
  copy: CountdownCopy,
  fallbackTitle: string,
  context: CountdownPreviewContext,
) {
  const title = resolveCountdownText(copy.title, context).trim()
    || resolveCountdownText(fallbackTitle, context);
  const body = resolveCountdownText(copy.body, context).trim();
  const source = body ? resolveCountdownText(copy.source, context).trim() : "";
  return {
    title,
    body,
    source,
    silentIcons: copy.silentIcons && body.length > 0,
  };
}
