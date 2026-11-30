import {
  ConsumptionGroup, TeslaConsumption, TeslaConsumptionBand, TeslaConsumptionPeriod
} from '../models/tesla-consumption.model';

/** The only formatting, options and chart of the consumption card. */

export interface ConsumptionRange {
  label: string;
  days: number;
  group: ConsumptionGroup;
}

export const CONSUMPTION_RANGES: readonly ConsumptionRange[] = [
  { label: '30 Tage', days: 30, group: 'DAY' },
  { label: '90 Tage', days: 90, group: 'WEEK' },
  { label: '12 Monate', days: 365, group: 'MONTH' }
];

const MONTHS = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];

/** Number with German separators and unit, "–" when unknown. */
export function formatValue(value: number | undefined, digits: number, unit: string): string {
  if (value === undefined || !Number.isFinite(value)) {
    return '–';
  }
  return `${value.toLocaleString('de-DE', { minimumFractionDigits: digits, maximumFractionDigits: digits })} ${unit}`;
}

/** Axis label of a period: "24.11." for days, "KW 48" for weeks, "Nov 26" for months. */
export function periodLabel(period: TeslaConsumptionPeriod, group: ConsumptionGroup): string {
  const [y, m, d] = period.start.split('-').map(Number);
  if (group === 'MONTH') {
    return `${MONTHS[m - 1]} ${String(y).slice(2)}`;
  }
  if (group === 'WEEK') {
    return `KW ${isoWeek(new Date(Date.UTC(y, m - 1, d)))}`;
  }
  return `${String(d).padStart(2, '0')}.${String(m).padStart(2, '0')}.`;
}

function isoWeek(date: Date): number {
  const day = date.getUTCDay() || 7;
  date.setUTCDate(date.getUTCDate() + 4 - day);
  const yearStart = Date.UTC(date.getUTCFullYear(), 0, 1);
  return Math.ceil(((date.getTime() - yearStart) / 86_400_000 + 1) / 7);
}

/** "−5 bis 0 °C" */
export function bandLabel(band: TeslaConsumptionBand): string {
  const n = (v: number) => (v < 0 ? `−${-v}` : `${v}`);
  return `${n(band.fromC)} bis ${n(band.toC)} °C`;
}

/** Bar width in percent of the highest Wh/km of all bands (0 without value). */
export function bandWidth(band: TeslaConsumptionBand, bands: readonly TeslaConsumptionBand[]): number {
  const max = Math.max(0, ...bands.map(b => b.whPerKm ?? 0));
  return band.whPerKm === undefined || max === 0 ? 0 : Math.round(band.whPerKm / max * 100);
}

/** Hint instead of the values; null when there is something to show. */
export function consumptionHint(c: TeslaConsumption): string | null {
  if (c.drives === 0) {
    return 'In diesem Zeitraum wurde keine Fahrt aufgezeichnet.';
  }
  if (c.capacityKwh === undefined) {
    return 'Für den Verbrauch fehlt die Kapazität: Neukapazität unter Admin → Tesla eintragen oder größere Ladungen abwarten.';
  }
  if (c.whPerKm === undefined) {
    return c.energyBasis === 'BATTERY'
      ? 'Noch zu wenig auswertbare Strecke (mindestens 50 km, solange die maximale Reichweite unbekannt ist).'
      : 'Noch zu wenig auswertbare Strecke (mindestens 10 km mit bekannter Reichweite am Anfang und Ende).';
  }
  return null;
}

export function basisNote(c: TeslaConsumption): string {
  const capacity = c.capacitySource === 'ORIGINAL'
    ? 'der Neukapazität aus Admin → Tesla'
    : 'der geschätzten Kapazität aus dem Batteriezustand';
  const energy = c.energyBasis === 'BATTERY'
    ? 'aus dem verbrauchten Akkustand (ganze Prozent, grob)'
    : 'aus der verbrauchten Reichweite';
  return `Energie ${energy} und ${capacity} gerechnet, ab dem Deploy der Fahrtaufzeichnung. `
    + 'Fahrten mit unbemerktem Laden oder unplausiblen Werten zählen nur zur Strecke.';
}

/** Bars: Wh/km per period, line: km driven (second axis). */
export function consumptionChart(c: TeslaConsumption, textColor: string): Record<string, unknown> {
  const labels = c.periods.map(p => periodLabel(p, c.group));
  return {
    animation: false,
    grid: { left: 48, right: 48, top: 32, bottom: 28 },
    legend: { top: 0, textStyle: { color: textColor } },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: labels, axisLabel: { color: textColor } },
    yAxis: [
      { type: 'value', name: 'Wh/km', nameTextStyle: { color: textColor },
        axisLabel: { color: textColor }, splitLine: { lineStyle: { opacity: 0.15 } } },
      { type: 'value', name: 'km', nameTextStyle: { color: textColor },
        axisLabel: { color: textColor }, splitLine: { show: false } }
    ],
    series: [
      {
        name: 'Verbrauch',
        type: 'bar',
        yAxisIndex: 0,
        color: '#7cb8ff',
        data: c.periods.map(p => p.whPerKm ?? null),
        tooltip: { valueFormatter: (v: number | null) => formatValue(v ?? undefined, 0, 'Wh/km') }
      },
      {
        name: 'Strecke',
        type: 'line',
        yAxisIndex: 1,
        color: '#53e16f',
        symbolSize: 5,
        data: c.periods.map(p => p.distanceKm),
        tooltip: { valueFormatter: (v: number) => formatValue(v, 0, 'km') }
      }
    ]
  };
}
