import { TeslaIdle } from '../models/tesla-idles.model';
import { formatDuration } from './tesla-charges.util';

/** Only formatting of recorded parking periods (list and running period). */

const ONE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const WHOLE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

/** "−3 %", "0 %", "–" */
export function formatBatteryLost(points: number | null | undefined): string {
  if (points == null) {
    return '–';
  }
  return points === 0 ? '0 %' : `−${points} %`;
}

/** "Mo., 30.11." */
export function idleDayLabel(idle: TeslaIdle): string {
  return new Date(idle.startedAt).toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** "18:00–07:45"; a period over midnight shows the end day too; a running one "seit 18:00". */
export function idleTimeLabel(idle: TeslaIdle): string {
  const start = new Date(idle.startedAt);
  const time = (d: Date) => d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  if (idle.ongoing) {
    return `seit ${time(start)}`;
  }
  const end = new Date(idle.endedAt);
  const endLabel = start.toDateString() === end.toDateString() ? time(end)
    : `${end.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time(end)}`;
  return `${time(start)}–${endLabel}`;
}

/** "Zuhause · am Kabel", "Unterwegs" */
export function idlePlaceLabel(idle: TeslaIdle): string {
  const place = idle.place ? idle.place : idle.atHome === true ? 'Zuhause' : idle.atHome === false ? 'Unterwegs' : '–';
  return idle.pluggedIn ? `${place} · am Kabel` : place;
}

/** "80 % → 77 %" */
export function idleSocLabel(idle: TeslaIdle): string | null {
  if (idle.startBattery == null || idle.endBattery == null) {
    return null;
  }
  return `${idle.startBattery} % → ${idle.endBattery} %`;
}

/** Short facts: duration, range lost, rate per day, sleep share, what was running. */
export function idleFacts(idle: TeslaIdle): string[] {
  const facts = [formatDuration(idle.durationMinutes)];
  if (idle.rangeLostKm != null && idle.rangeLostKm > 0) {
    facts.push(`−${WHOLE.format(idle.rangeLostKm)} km`);
  }
  if (idle.lossPerDay != null) {
    facts.push(`${ONE.format(idle.lossPerDay)} %/Tag`);
  }
  facts.push(`${idle.asleepPercent} % geschlafen`);
  if (idle.sentryUsed) {
    facts.push('Wächter an');
  }
  if (idle.climateUsed) {
    facts.push('Klima an');
  }
  return facts;
}

/** "Verlust gemessen bis 21:30", only when the last awake poll lies before the end (the car slept). */
export function idleMeasuredNote(idle: TeslaIdle): string | null {
  if (idle.measuredUntil === idle.endedAt) {
    return null;
  }
  const until = new Date(idle.measuredUntil);
  const sameDay = until.toDateString() === new Date(idle.startedAt).toDateString();
  const time = until.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  return `Verlust gemessen bis ${sameDay ? '' : until.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' }) + ' '}${time}`;
}
