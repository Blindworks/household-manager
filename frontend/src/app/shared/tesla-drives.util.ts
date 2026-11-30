import { TeslaDrive } from '../models/tesla-drives.model';

/** Only formatting of recorded drives (list and detail). */

const KM = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const WHOLE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

export function formatKm(km: number | null | undefined): string {
  return km == null ? '–' : `${KM.format(km)} km`;
}

/** "Mo., 30.11." */
export function driveDayLabel(drive: TeslaDrive): string {
  const date = new Date(drive.startedAt);
  return date.toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** "08:00–08:30"; a drive over midnight shows the end day too. */
export function driveTimeLabel(drive: TeslaDrive): string {
  const start = new Date(drive.startedAt);
  const end = new Date(drive.endedAt);
  const time = (d: Date) => d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  const sameDay = start.toDateString() === end.toDateString();
  const endLabel = sameDay ? time(end)
    : `${end.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time(end)}`;
  return `${time(start)}–${endLabel}`;
}

function place(atHome: boolean | undefined, savedPlace: string | undefined): string {
  if (savedPlace) {
    return savedPlace;
  }
  if (atHome === true) {
    return 'Zuhause';
  }
  return atHome === false ? 'Unterwegs' : '–';
}

/** "Zuhause → Unterwegs", "Arbeit → Zuhause" (a saved place wins over home/away). */
export function driveRouteLabel(drive: TeslaDrive): string {
  return `${place(drive.startAtHome, drive.startPlace)} → ${place(drive.endAtHome, drive.endPlace)}`;
}

/** Short facts after the distance: battery used, top speed, outside temperature. */
export function driveFacts(drive: TeslaDrive): string[] {
  const facts: string[] = [];
  if (drive.batteryUsed != null) {
    facts.push(`Akku ${drive.batteryUsed > 0 ? '−' : '+'}${Math.abs(drive.batteryUsed)} %`);
  }
  if (drive.rangeUsedKm != null && drive.rangeUsedKm > 0) {
    facts.push(`Reichweite −${WHOLE.format(drive.rangeUsedKm)} km`);
  }
  if (drive.maxSpeedKmh != null) {
    facts.push(`bis ${WHOLE.format(drive.maxSpeedKmh)} km/h`);
  }
  if (drive.outsideTemp != null) {
    facts.push(`${KM.format(drive.outsideTemp)} °C`);
  }
  return facts;
}
