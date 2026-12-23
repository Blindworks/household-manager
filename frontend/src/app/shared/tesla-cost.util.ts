import {
  TeslaCostBucket, TeslaCostForecast, TeslaCostKind, TeslaFuelPriceSource
} from '../models/tesla-cost.model';

/** The only formatting and options of the cost forecast card. */

export interface CostRange {
  label: string;
  days: number;
}

export const COST_RANGES: readonly CostRange[] = [
  { label: '30 Tage', days: 30 },
  { label: '90 Tage', days: 90 }
];

const KIND_LABELS: Record<TeslaCostKind, string> = {
  HOME: 'Zuhause',
  SUPERCHARGER: 'Supercharger',
  OTHER: 'Unterwegs'
};

export function kindLabel(kind: TeslaCostKind): string {
  return KIND_LABELS[kind];
}

/** "58,81 €", "–" when unknown; whole euros for large sums. */
export function formatEuro(value: number | undefined, digits = 2): string {
  if (value === undefined || !Number.isFinite(value)) {
    return '–';
  }
  return value.toLocaleString('de-DE', { style: 'currency', currency: 'EUR',
    minimumFractionDigits: digits, maximumFractionDigits: digits });
}

export function formatKwh(value: number): string {
  return `${value.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} kWh`;
}

export function formatKm(value: number): string {
  return `${value.toLocaleString('de-DE', { maximumFractionDigits: 0 })} km`;
}

/** "0,31 €/kWh" */
export function formatPrice(value: number | undefined): string {
  return value === undefined ? 'kein Preis' : `${value.toLocaleString('de-DE', {
    minimumFractionDigits: 2, maximumFractionDigits: 3 })} €/kWh`;
}

/**
 * Price shown next to a bucket, with where the home price comes from. Away from home the charging favorites
 * carry their own prices, so the average actually paid is shown there once every session has a price.
 */
export function bucketPrice(bucket: TeslaCostBucket, forecast: TeslaCostForecast): string {
  if (bucket.kind !== 'HOME' && bucket.cost !== undefined && !bucket.priceMissing && bucket.gridKwh > 0) {
    return `Ø ${(bucket.cost / bucket.gridKwh).toLocaleString('de-DE', {
      minimumFractionDigits: 2, maximumFractionDigits: 2 })} €/kWh`;
  }
  switch (bucket.kind) {
    case 'HOME':
      return forecast.homePriceSource === 'UTILITY'
        ? `${formatPrice(forecast.homePricePerKwh)} (Strompreis)`
        : formatPrice(forecast.homePricePerKwh);
    case 'SUPERCHARGER':
      return formatPrice(forecast.superchargerPricePerKwh);
    case 'OTHER':
      return formatPrice(forecast.otherPricePerKwh);
  }
}

/** Hint instead of the values; null when there is a forecast. */
export function costHint(forecast: TeslaCostForecast): string | null {
  if (forecast.sessions === 0) {
    return forecast.dataSince
      ? 'In diesem Zeitraum wurde noch keine Ladung aufgezeichnet.'
      : 'Noch keine Ladungen aufgezeichnet. Die Prognose beginnt mit der ersten erkannten Ladung.';
  }
  return null;
}

/** Note when the history does not cover the whole window yet; the forecast is rough then. */
export function basisNote(forecast: TeslaCostForecast): string | null {
  if (forecast.sessions === 0 || forecast.basisDays >= forecast.days - 0.5) {
    return null;
  }
  const days = forecast.basisDays.toLocaleString('de-DE', { maximumFractionDigits: 1 });
  return `Hochgerechnet aus erst ${days} Tagen Aufzeichnung – die Prognose wird mit der Zeit genauer.`;
}

export function missingPriceNote(forecast: TeslaCostForecast): string | null {
  if (!forecast.priceMissing) {
    return null;
  }
  const kinds = forecast.buckets.filter(b => b.priceMissing).map(b => kindLabel(b.kind)).join(', ');
  return `Ohne Preis nicht mitgerechnet: ${kinds}. Preise unter Admin → Tesla eintragen.`;
}

/** "1,739 €/l" */
export function formatFuelPrice(value: number | undefined): string {
  return value === undefined ? 'kein Spritpreis' : `${value.toLocaleString('de-DE', {
    minimumFractionDigits: 2, maximumFractionDigits: 3 })} €/l`;
}

/**
 * Line describing the fuel price of the comparison: "E10 aktuell 1,739 €/l (Tankerkönig, 08:30, 12 Tankstellen)"
 * or the manual price. Without any price it says where to set one up.
 */
export function fuelPriceLine(source: TeslaFuelPriceSource, price: number | undefined, at: string | undefined,
                              stations: number | undefined): string {
  if (price === undefined) {
    return 'Kein Spritpreis: Tankerkönig-Schlüssel oder Spritpreis unter Admin → Tesla eintragen.';
  }
  if (source === 'MANUAL') {
    return `Spritpreis ${formatFuelPrice(price)} (von Hand eingetragen, kein aktueller E10-Preis).`;
  }
  const details = ['Tankerkönig'];
  if (at) {
    details.push(formatQuoteTime(at));
  }
  if (stations !== undefined) {
    details.push(`${stations} ${stations === 1 ? 'Tankstelle' : 'Tankstellen'}`);
  }
  return `E10 aktuell ${formatFuelPrice(price)} (${details.join(', ')}); vergangene Fahrten mit dem E10-Preis ihres Tages.`;
}

/** "6,5 l/100 km" plus a hint when it is only the default. */
export function consumptionLine(car: string, litersPer100Km: number | undefined, isDefault: boolean): string {
  if (litersPer100Km === undefined) {
    return `${car}: kein Verbrauch hinterlegt.`;
  }
  const value = `${litersPer100Km.toLocaleString('de-DE', { maximumFractionDigits: 1 })} l/100 km`;
  return isDefault
    ? `${car}: ${value} (Annahme – echten Verbrauch unter Admin → Tesla eintragen).`
    : `${car}: ${value}.`;
}

/** "08:30" today, else "18.12. 08:30". */
function formatQuoteTime(iso: string): string {
  const [date, time] = iso.split('T');
  const hm = (time ?? '').slice(0, 5);
  const today = new Date();
  const todayIso = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  if (date === todayIso) {
    return hm;
  }
  const [, m, d] = date.split('-');
  return `${d}.${m}. ${hm}`;
}

/** Period of the comparison bars on the forecast card. */
export interface ComparisonPeriod {
  key: 'DRIVEN' | 'MONTH' | 'YEAR' | 'FIVE_YEARS';
  label: string;
  /** Caption below the cost; the driven period names its kilometres instead. */
  caption: string;
}

export const COMPARISON_PERIODS: readonly ComparisonPeriod[] = [
  { key: 'DRIVEN', label: 'Gefahren', caption: '' },
  { key: 'MONTH', label: 'Monat', caption: 'Laden pro Monat' },
  { key: 'YEAR', label: 'Jahr', caption: 'Laden pro Jahr' },
  { key: 'FIVE_YEARS', label: '5 Jahre', caption: 'Laden in 5 Jahren' }
];

/** Charging cost of the period; undefined when it cannot be forecast yet. */
export function periodCost(forecast: TeslaCostForecast, period: ComparisonPeriod): number | undefined {
  switch (period.key) {
    case 'DRIVEN':
      return forecast.cost;
    case 'MONTH':
      return forecast.perMonth;
    case 'YEAR':
      return forecast.perYear;
    case 'FIVE_YEARS':
      return forecast.perFiveYears;
  }
}

/** Caption below the big cost figure: "Laden für 1.017 km", "Laden pro Monat". */
export function costCaption(forecast: TeslaCostForecast, period: ComparisonPeriod): string {
  if (period.key !== 'DRIVEN') {
    return period.caption;
  }
  return forecast.distanceKm > 0 ? `Laden für ${formatKm(forecast.distanceKm)}` : 'Laden bisher';
}

/** Values of the two comparison bars; widths in percent of the larger cost. */
export interface ComparisonBars {
  tesla: number;
  combustion: number;
  teslaWidth: number;
  combustionWidth: number;
  /** Positive = the Tesla is cheaper. */
  savings: number;
  /** Savings in percent of the combustion cost, whole numbers. */
  savingsPercent: number;
}

/** The only rule for the comparison bars; null without both costs of the period. */
export function comparisonBars(forecast: TeslaCostForecast, period: ComparisonPeriod): ComparisonBars | null {
  const c = forecast.comparison;
  if (!c) {
    return null;
  }
  const tesla = periodCost(forecast, period);
  const combustion = period.key === 'DRIVEN' ? c.combustionCost
    : period.key === 'MONTH' ? c.perMonth
    : period.key === 'YEAR' ? c.perYear
      : c.perFiveYears;
  if (tesla === undefined || combustion === undefined) {
    return null;
  }
  const max = Math.max(tesla, combustion);
  const width = (value: number) => (max > 0 ? Math.max(2, (value / max) * 100) : 0);
  return {
    tesla,
    combustion,
    teslaWidth: width(tesla),
    combustionWidth: width(combustion),
    savings: combustion - tesla,
    savingsPercent: combustion > 0 ? Math.round(((combustion - tesla) / combustion) * 100) : 0
  };
}

/** One segment of the "where charged" bar; share of the grid energy, which is known even without a price. */
export interface BucketShare {
  bucket: TeslaCostBucket;
  label: string;
  percent: number;
}

export function bucketShares(forecast: TeslaCostForecast): BucketShare[] {
  const total = forecast.buckets.reduce((sum, b) => sum + b.gridKwh, 0);
  return forecast.buckets.map(bucket => ({
    bucket,
    label: kindLabel(bucket.kind),
    percent: total > 0 ? (bucket.gridKwh / total) * 100 : 0
  }));
}

/** "62 %" */
export function formatPercent(value: number): string {
  return `${Math.round(value).toLocaleString('de-DE')} %`;
}

/**
 * What was actually driven in the window: "1.234 km in 30 Tagen gefahren · <car> hätte ca. 80 l E10 gebraucht".
 * Null without kilometres.
 */
export function drivenLine(forecast: TeslaCostForecast): string | null {
  if (!(forecast.distanceKm > 0)) {
    return null;
  }
  const days = Math.max(1, Math.round(forecast.basisDays));
  const base = `${formatKm(forecast.distanceKm)} in ${days} ${days === 1 ? 'Tag' : 'Tagen'} gefahren`;
  const c = forecast.comparison;
  if (!c || c.litersPer100Km === undefined || c.litersPer100Km === null) {
    return base;
  }
  const liters = Math.round(forecast.distanceKm * c.litersPer100Km / 100);
  return `${base} · ${c.car} hätte ca. ${liters.toLocaleString('de-DE')} l E10 gebraucht`;
}

/** Everything behind the figures, one sentence each, shown under "Details". */
export function costFacts(forecast: TeslaCostForecast): string[] {
  const c = forecast.comparison;
  return [
    drivenLine(forecast),
    forecast.costPer100Km === undefined ? null : `${formatEuro(forecast.costPer100Km)} pro 100 km.`,
    `${formatKwh(forecast.gridKwh)} aus dem Netz, ${formatKwh(forecast.energyAddedKwh)} in die Batterie `
      + `(Ladeverluste ${forecast.acLossPercent} % bei AC, ${forecast.dcLossPercent} % bei DC).`,
    c ? consumptionLine(c.car, c.litersPer100Km, c.consumptionDefault) : null,
    c ? fuelPriceLine(c.fuelPriceSource, c.fuelPricePerLiter, c.fuelPriceAt, c.fuelStations) : null,
    c && forecast.priceMissing ? 'Ladungen ohne Preis fehlen in den Ladekosten – die Ersparnis ist dann zu hoch.' : null,
    basisNote(forecast)
  ].filter((fact): fact is string => !!fact);
}
