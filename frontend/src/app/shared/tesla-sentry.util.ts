import { TeslaSentrySession } from '../models/tesla-sentry.model';
import { formatDuration } from './tesla-charges.util';

/** Only formatting of recorded sentry mode periods (list and running period). */

const ONE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const WHOLE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

/** "−3 %", "0 %", "–" */
export function formatBatteryUsed(points: number | null | undefined): string {
  if (points == null) {
    return '–';
  }
  return points === 0 ? '0 %' : `−${points} %`;
}

/** "Mo., 30.11." */
export function sentryDayLabel(session: TeslaSentrySession): string {
  return new Date(session.startedAt).toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** "18:00–21:15"; a period over midnight shows the end day too; a running one "seit 18:00". */
export function sentryTimeLabel(session: TeslaSentrySession): string {
  const start = new Date(session.startedAt);
  const time = (d: Date) => d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  if (session.ongoing) {
    return `seit ${time(start)}`;
  }
  const end = new Date(session.endedAt);
  const endLabel = start.toDateString() === end.toDateString() ? time(end)
    : `${end.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time(end)}`;
  return `${time(start)}–${endLabel}`;
}

/** "Zuhause", "Unterwegs", "–" */
export function sentryPlaceLabel(session: TeslaSentrySession): string {
  if (session.place) {
    return session.place;
  }
  return session.atHome === true ? 'Zuhause' : session.atHome === false ? 'Unterwegs' : '–';
}

/** Short facts: duration, range used, rate per hour, outside temperature. */
export function sentryFacts(session: TeslaSentrySession): string[] {
  const facts = [formatDuration(session.durationMinutes)];
  if (session.rangeUsedKm != null && session.rangeUsedKm > 0) {
    facts.push(`−${WHOLE.format(session.rangeUsedKm)} km`);
  }
  if (session.usePerHour != null) {
    facts.push(`${ONE.format(session.usePerHour)} %/h`);
  }
  if (session.outsideTemp != null) {
    facts.push(`${WHOLE.format(session.outsideTemp)} °C außen`);
  }
  return facts;
}

/** "Zuhause 6 h 00 min · Unterwegs 45 min" without empty parts; null when both are 0. */
export function sentryPlaceSplit(homeMinutes: number, awayMinutes: number): string | null {
  const parts: string[] = [];
  if (homeMinutes > 0) {
    parts.push(`Zuhause ${formatDuration(homeMinutes)}`);
  }
  if (awayMinutes > 0) {
    parts.push(`Unterwegs ${formatDuration(awayMinutes)}`);
  }
  return parts.length ? parts.join(' · ') : null;
}
