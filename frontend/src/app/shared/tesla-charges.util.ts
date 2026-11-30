import { TeslaCharge } from '../models/tesla-charges.model';

/** Only formatting of recorded charging sessions (list and detail). */

const ONE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1, minimumFractionDigits: 1 });
const WHOLE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 0 });

export function formatKwh(kwh: number | null | undefined): string {
  return kwh == null ? '–' : `${ONE.format(kwh)} kWh`;
}

/** "2 h 05 min", "45 min" */
export function formatDuration(minutes: number): string {
  if (minutes < 60) {
    return `${minutes} min`;
  }
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return `${h} h ${String(m).padStart(2, '0')} min`;
}

/** "Mo., 30.11." */
export function chargeDayLabel(charge: TeslaCharge): string {
  return new Date(charge.startedAt).toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** "18:00–20:15"; a session over midnight shows the end day too. */
export function chargeTimeLabel(charge: TeslaCharge): string {
  const start = new Date(charge.startedAt);
  const end = new Date(charge.endedAt);
  const time = (d: Date) => d.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  const endLabel = start.toDateString() === end.toDateString() ? time(end)
    : `${end.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time(end)}`;
  return `${time(start)}–${endLabel}`;
}

/** "Zuhause · AC", "Unterwegs · DC" */
export function chargePlaceLabel(charge: TeslaCharge): string {
  const place = charge.place ? charge.place : charge.atHome === true ? 'Zuhause' : charge.atHome === false ? 'Unterwegs' : '–';
  if (charge.fastCharger == null) {
    return place;
  }
  return `${place} · ${charge.fastCharger ? 'DC' : 'AC'}`;
}

/** "42 % → 80 %" */
export function chargeSocLabel(charge: TeslaCharge): string | null {
  if (charge.startBattery == null || charge.endBattery == null) {
    return null;
  }
  return `${charge.startBattery} % → ${charge.endBattery} %`;
}

/** Short facts: duration, range added, peak power, km since the last charge. */
export function chargeFacts(charge: TeslaCharge): string[] {
  const facts = [formatDuration(charge.durationMinutes)];
  if (charge.rangeAddedKm != null && charge.rangeAddedKm > 0) {
    facts.push(`+${WHOLE.format(charge.rangeAddedKm)} km`);
  }
  if (charge.maxPowerKw != null && charge.maxPowerKw > 0) {
    facts.push(`bis ${ONE.format(charge.maxPowerKw)} kW`);
  }
  if (charge.kmSinceLastCharge != null) {
    facts.push(`${WHOLE.format(charge.kmSinceLastCharge)} km seit letzter Ladung`);
  }
  return facts;
}
