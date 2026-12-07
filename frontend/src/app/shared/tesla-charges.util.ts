import { TeslaCharge, TeslaChargeStation } from '../models/tesla-charges.model';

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

/** "Electra Butzbach · DC", "Zuhause · AC", "Unterwegs · DC": charging favorite, saved place or home/away. */
export function chargePlaceLabel(charge: TeslaCharge): string {
  const station = charge.station && charge.stationOperator
    ? `${charge.stationOperator} · ${charge.station}` : charge.station;
  const place = station ? station : charge.place ? charge.place : charge.atHome === true ? 'Zuhause' : charge.atHome === false ? 'Unterwegs' : '–';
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

const PRICE_SOURCES: Record<string, string> = {
  STATION: 'Preis der Ladesäule',
  HOME: 'Preis Zuhause',
  SUPERCHARGER: 'Supercharger-Preis',
  OTHER: 'Preis unterwegs'
};

/** "16,69 € · 0,59 €/kWh" or "kein Preis" for the row of a session. */
export function chargeCostLabel(charge: TeslaCharge): string {
  if (charge.cost == null || charge.pricePerKwh == null) {
    return 'kein Preis';
  }
  const euro = charge.cost.toLocaleString('de-DE', { style: 'currency', currency: 'EUR' });
  const price = charge.pricePerKwh.toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 3 });
  return `${euro} · ${price} €/kWh`;
}

/** Where the price of a session comes from, e.g. "Supercharger-Preis (Admin → Tesla)". */
export function chargePriceSourceLabel(charge: TeslaCharge): string | null {
  if (charge.pricePerKwh == null || !charge.priceSource) {
    return null;
  }
  const label = PRICE_SOURCES[charge.priceSource] ?? charge.priceSource;
  return charge.priceSource === 'STATION' ? label : `${label} (Admin → Tesla)`;
}

/** "In der Alböhn 9 · ELECTRA SAS · 8 m" for the station of a session. */
export function chargeStationLabel(station: TeslaChargeStation): string {
  const parts = [station.name ?? station.stationId ?? '–'];
  if (station.operator) {
    parts.push(station.operator);
  }
  if (station.distanceMeters != null) {
    parts.push(`${WHOLE.format(station.distanceMeters)} m`);
  }
  return parts.join(' · ');
}
