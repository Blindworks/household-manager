const STORAGE_KEY = 'blaulicht.hiddenEvents';
/** How long a hidden event is remembered; the dialog only lists the last 7 days. */
const KEEP_MS = 30 * 24 * 60 * 60 * 1000;

/** Event id => time it was hidden (epoch ms). */
export type HiddenBlaulichtEvents = Record<string, number>;

/** Events hidden on this device, without expired entries; never throws. */
export function loadHiddenBlaulichtEvents(now: number = Date.now()): HiddenBlaulichtEvents {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '{}');
    if (typeof parsed !== 'object' || parsed === null) {
      return {};
    }
    return Object.fromEntries(Object.entries(parsed)
      .filter(([, hiddenAt]) => typeof hiddenAt === 'number' && now - hiddenAt < KEEP_MS));
  } catch {
    return {};
  }
}

/** Stores the hidden events on this device; never throws. */
export function saveHiddenBlaulichtEvents(hidden: HiddenBlaulichtEvents): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(hidden));
  } catch {
    /* without storage, hiding only lasts until the next reload */
  }
}
