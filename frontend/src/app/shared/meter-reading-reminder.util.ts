/** "Später" of the meter reading reminder: per device, per due time, one hour. */
const STORAGE_KEY = 'meterReadingReminder.snooze';
export const SNOOZE_MS = 60 * 60_000;

interface Snooze {
  dueAt: string;
  until: number;
}

export function isReminderSnoozed(dueAt: string, now: number): boolean {
  const snooze = read();
  return !!snooze && snooze.dueAt === dueAt && snooze.until > now;
}

export function snoozeReminder(dueAt: string, now: number): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ dueAt, until: now + SNOOZE_MS } satisfies Snooze));
  } catch {
    // storage unavailable: the dialog simply comes back with the next refresh
  }
}

function read(): Snooze | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    return raw ? (JSON.parse(raw) as Snooze) : null;
  } catch {
    return null;
  }
}
