import { TeslaRealRange } from '../models/tesla-real-range.model';

/** The only formatting and options of the real-world range card. */

export interface RealRangeBasis {
  label: string;
  km: number | null;
}

export const REAL_RANGE_BASES: readonly RealRangeBasis[] = [
  { label: 'Gesamt', km: null },
  { label: 'Letzte 2000 km', km: 2000 },
  { label: 'Letzte 500 km', km: 500 }
];

/** Whole kilometres, "–" when unknown. */
export function formatKm(value: number | undefined): string {
  return value === undefined || !Number.isFinite(value) ? '–' : `${Math.round(value).toLocaleString('de-DE')} km`;
}

/** Efficiency with one decimal, "–" when unknown. */
export function formatPercent(value: number | undefined): string {
  return value === undefined || !Number.isFinite(value)
    ? '–'
    : `${value.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} %`;
}

/** Tone of the efficiency: at least 95 % good, at least 80 % watch, below that poor. */
export function efficiencyTone(percent: number | undefined): 'good' | 'watch' | 'poor' | 'unknown' {
  if (percent === undefined) {
    return 'unknown';
  }
  return percent >= 95 ? 'good' : percent >= 80 ? 'watch' : 'poor';
}

/** Hint instead of the values; null when the efficiency is known. */
export function realRangeHint(range: TeslaRealRange): string | null {
  if (range.efficiencyPercent !== undefined) {
    return null;
  }
  if (range.drives === 0) {
    return 'Noch keine Fahrt aufgezeichnet. Die reale Reichweite füllt sich mit jeder Fahrt.';
  }
  return 'Noch zu wenige auswertbare Fahrten (mindestens 20 km mit bekannter Reichweite am Anfang und Ende).';
}

export function consumptionNote(range: TeslaRealRange): string | null {
  if (range.consumptionWhPerKm !== undefined) {
    return range.capacitySource === 'ORIGINAL'
      ? 'Verbrauch mit der Neukapazität aus Admin → Tesla gerechnet.'
      : 'Verbrauch mit der geschätzten Kapazität aus dem Batteriezustand gerechnet.';
  }
  if (range.capacityKwh === undefined) {
    return 'Für den Verbrauch fehlt die Kapazität: Neukapazität unter Admin → Tesla eintragen oder größere Ladungen abwarten.';
  }
  return null;
}
