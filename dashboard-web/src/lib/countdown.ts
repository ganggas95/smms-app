import type { CountdownCopy, CountdownWording } from "./types";

// Keep these values in sync with CountdownWording.kt in the Android app.
export const COUNTDOWN_LIMITS = {
  title: 80,
  body: 400,
  source: 120,
} as const;

export const DEFAULT_PRE_AZAN_TITLE = "Menjelang {shalat} - {jam}";
export const DEFAULT_PRE_IQAMAH_TITLE = "Menjelang Iqamah";

export const DEFAULT_COUNTDOWN_WORDING: CountdownWording = {
  preAzan: {
    title: DEFAULT_PRE_AZAN_TITLE,
    body: '"Salat berjamaah itu lebih utama daripada salat sendiri sebanyak 27 derajat."',
    source: "HR. Bukhari",
    silentIcons: false,
  },
  preIqamah: {
    title: DEFAULT_PRE_IQAMAH_TITLE,
    body: "Para jamaah mohon untuk bersiap, dan alat komunikasi mohon dalam mode senyap, terima kasih",
    source: "",
    silentIcons: true,
  },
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
