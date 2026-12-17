import { BlaulichtBriefing, BlaulichtCategory, BlaulichtEvent } from '../models/blaulicht.model';
import { HubInsight } from './hub-insight.model';

/** Einzige Frontend-Definition von Beschriftung und Symbol je Kategorie (Reihenfolge = Filterleiste). */
export const BLAULICHT_CATEGORIES: ReadonlyArray<{ key: BlaulichtCategory; label: string; icon: string }> = [
  { key: 'EINBRUCH', label: 'Einbruch', icon: 'lock_open' },
  { key: 'BRAND', label: 'Brand', icon: 'local_fire_department' },
  { key: 'UNFALL', label: 'Unfall', icon: 'car_crash' },
  { key: 'DIEBSTAHL', label: 'Diebstahl', icon: 'back_hand' },
  { key: 'WARNUNG', label: 'Warnung', icon: 'warning' },
  { key: 'SONSTIGES', label: 'Sonstiges', icon: 'info' }
];

export function categoryIcon(category: BlaulichtCategory): string {
  return BLAULICHT_CATEGORIES.find(c => c.key === category)?.icon ?? 'info';
}

export function categoryLabel(category: BlaulichtCategory): string {
  return BLAULICHT_CATEGORIES.find(c => c.key === category)?.label ?? category;
}

/** Event id => time hidden; ids listed here are left out of the summary. */
export type HiddenEventIds = Readonly<Record<string, number>>;

/** Wording order of the categories (same as the backend's briefing text). */
const SUMMARY_ORDER: readonly BlaulichtCategory[] = ['BRAND', 'EINBRUCH', 'UNFALL', 'DIEBSTAHL', 'WARNUNG', 'SONSTIGES'];

const NOUNS: Record<BlaulichtCategory, [string, string]> = {
  BRAND: ['Brand', 'Brände'],
  EINBRUCH: ['Einbruch', 'Einbrüche'],
  UNFALL: ['Unfall', 'Unfälle'],
  DIEBSTAHL: ['Diebstahl', 'Diebstähle'],
  WARNUNG: ['Warnung', 'Warnungen'],
  SONSTIGES: ['sonstige Meldung', 'sonstige Meldungen']
};

/**
 * Night events that count right now: not hidden on this device, and reports published after the
 * night end (addendum) only once the addendum is due.
 */
export function shownNightEvents(briefing: BlaulichtBriefing, hidden: HiddenEventIds = {}): BlaulichtEvent[] {
  const nightEnd = parse(briefing.nightEnd).getTime();
  return briefing.events.filter(e => !(String(e.id) in hidden)
    && (briefing.addendumVisible || parse(e.publishedAt).getTime() < nightEnd));
}

/**
 * Single wording of the night summary for card and dialog. Counts morning and addendum together,
 * so a night with a late-published case is never called quiet; hidden events are left out.
 */
export function blaulichtSummary(briefing: BlaulichtBriefing, hidden: HiddenEventIds = {}): string {
  const shown = shownNightEvents(briefing, hidden);
  const main = shown.filter(e => !e.nearby);
  const nearby = shown.length - main.length;
  const counts = countsText(main);
  const parts = [counts
    ? `Heute Nacht: ${counts}.`
    : `Heute Nacht war es in ${briefing.mainLocality || 'Bad Vilbel'} ruhig.`];
  if (nearby > 0) {
    parts.push(`Dazu ${nearby} ${nearby === 1 ? 'Meldung' : 'Meldungen'} aus Nachbarorten.`);
  }
  if (briefing.olderNewCount > 0) {
    parts.push(`Außerdem ${briefing.olderNewCount} ${briefing.olderNewCount === 1
      ? 'neue Meldung' : 'neue Meldungen'} zu früheren Tagen.`);
  }
  const nightEnd = parse(briefing.nightEnd).getTime();
  const late = shown.filter(e => parse(e.publishedAt).getTime() >= nightEnd).length;
  if (late > 0) {
    parts.push(`Davon nachgetragen: ${late}.`);
  }
  return parts.join(' ');
}

function countsText(events: BlaulichtEvent[]): string {
  const parts: string[] = [];
  for (const category of SUMMARY_ORDER) {
    const places = new Map<string, number>();
    events.filter(e => e.category === category)
      .forEach(e => places.set(e.locality, (places.get(e.locality) ?? 0) + 1));
    places.forEach((count, place) => parts.push(`${count} ${NOUNS[category][count === 1 ? 0 : 1]} in ${place}`));
  }
  return parts.join(', ');
}

/**
 * Hub card "Blaulicht": the night summary (from night end until the evening), including the
 * addendum once it is due. A briefing with nothing to report (all night events hidden or none,
 * no older reports) shows no card at all.
 */
export function buildBlaulichtInsight(briefing: BlaulichtBriefing | null, hidden: HiddenEventIds = {}): HubInsight | null {
  if (!briefing || !briefing.cardVisible) {
    return null;
  }
  const shown = shownNightEvents(briefing, hidden);
  if (shown.length === 0 && briefing.olderNewCount === 0) {
    return null;
  }
  const warning = shown.some(e => e.category === 'WARNUNG' && !e.nearby);
  const quiet = !shown.some(e => !e.nearby);
  return {
    icon: warning ? 'warning' : 'local_police',
    tone: warning ? 'error' : quiet ? 'muted' : 'tertiary',
    title: 'Blaulicht Bad Vilbel',
    text: blaulichtSummary(briefing, hidden),
    tapAction: 'blaulicht'
  };
}

const TIME = new Intl.DateTimeFormat('de-DE', { hour: '2-digit', minute: '2-digit' });
const DAY = new Intl.DateTimeFormat('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });

function parse(value: string): Date {
  return new Date(value.length === 16 ? `${value}:00` : value);
}

function sameDay(a: Date, b: Date): boolean {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}

function dayLabel(date: Date, now: Date): string {
  if (sameDay(date, now)) {
    return 'heute';
  }
  const yesterday = new Date(now);
  yesterday.setDate(now.getDate() - 1);
  return sameDay(date, yesterday) ? 'gestern' : DAY.format(date);
}

/**
 * Zeitangabe einer Meldung: Tatzeit („gestern 21:50“, „Mo., 16.11. 18:00 – So., 23.11. 14:00“),
 * ohne Tatzeit die Veröffentlichung („gemeldet heute 14:12“).
 */
export function formatEventTime(event: BlaulichtEvent, now: Date = new Date()): string {
  if (!event.occurredAt) {
    const published = parse(event.publishedAt);
    return `gemeldet ${dayLabel(published, now)} ${TIME.format(published)}`;
  }
  const from = parse(event.occurredAt);
  const start = `${dayLabel(from, now)} ${TIME.format(from)}`;
  if (!event.occurredUntil) {
    return start;
  }
  const until = parse(event.occurredUntil);
  return sameDay(from, until)
    ? `${start}–${TIME.format(until)}`
    : `${start} – ${dayLabel(until, now)} ${TIME.format(until)}`;
}
