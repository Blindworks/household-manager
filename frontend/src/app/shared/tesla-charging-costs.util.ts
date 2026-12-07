import {
  TeslaChargingCostGroup, TeslaChargingCostPeriod, TeslaChargingCostPlace, TeslaChargingCosts
} from '../models/tesla-cost.model';
import { formatEuro, formatKwh, formatPrice, kindLabel } from './tesla-cost.util';

/** The only formatting and options of the charging cost card. */

export interface ChargingCostGroupOption {
  label: string;
  group: TeslaChargingCostGroup;
}

export const CHARGING_COST_GROUPS: readonly ChargingCostGroupOption[] = [
  { label: 'Woche', group: 'WEEK' },
  { label: 'Monat', group: 'MONTH' },
  { label: 'Jahr', group: 'YEAR' }
];

const MONTHS = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];

/** "KW 48", "Nov 26", "2026" from the ISO date of the period start. */
export function periodLabel(start: string, group: TeslaChargingCostGroup): string {
  const [year, month, day] = start.split('-').map(Number);
  switch (group) {
    case 'YEAR':
      return String(year);
    case 'MONTH':
      return `${MONTHS[month - 1]} ${String(year).slice(2)}`;
    case 'WEEK':
      return `KW ${isoWeek(new Date(Date.UTC(year, month - 1, day)))}`;
  }
}

function isoWeek(date: Date): number {
  const d = new Date(date.getTime());
  d.setUTCDate(d.getUTCDate() + 4 - (d.getUTCDay() || 7));
  const yearStart = new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
  return Math.ceil(((d.getTime() - yearStart.getTime()) / 86_400_000 + 1) / 7);
}

/** Label of the current (last) period, e.g. "Diesen Monat". */
export function currentLabel(group: TeslaChargingCostGroup): string {
  return { WEEK: 'Diese Woche', MONTH: 'Dieser Monat', YEAR: 'Dieses Jahr' }[group];
}

export function currentPeriod(costs: TeslaChargingCosts): TeslaChargingCostPeriod | null {
  return costs.periods.length ? costs.periods[costs.periods.length - 1] : null;
}

/** "11 kW · Wallbox-Ort" meta line of a place: kind, power, sessions, energy, price. */
export function placeMeta(place: TeslaChargingCostPlace): string {
  const parts: string[] = [];
  if (place.stationId !== undefined || place.placeId !== undefined) {
    parts.push(kindLabel(place.kind));
  }
  if (place.chargerPowerKw !== undefined) {
    parts.push(`${place.chargerPowerKw.toLocaleString('de-DE', { maximumFractionDigits: 1 })} kW`);
  }
  parts.push(`${place.sessions} ${place.sessions === 1 ? 'Ladung' : 'Ladungen'}`);
  parts.push(formatKwh(place.gridKwh));
  parts.push(formatPrice(place.pricePerKwh));
  return parts.join(' · ');
}

export function formatShare(percent: number): string {
  return `${percent.toLocaleString('de-DE', { maximumFractionDigits: 0 })} %`;
}

/** Hint instead of the values; null when there is something to show. */
export function chargingCostHint(costs: TeslaChargingCosts): string | null {
  if (costs.total.sessions > 0 || costs.total.distanceKm > 0) {
    return null;
  }
  return costs.dataSince
    ? 'In diesem Zeitraum wurden noch keine Ladungen aufgezeichnet.'
    : 'Noch keine Ladungen aufgezeichnet. Die Auswertung beginnt mit der ersten erkannten Ladung.';
}

/** Notes below the values: missing fuel comparison, missing prices, recording start. */
export function chargingCostNotes(costs: TeslaChargingCosts): string[] {
  const notes: string[] = [];
  if (costs.fuelPricePerLiter === undefined || costs.fuelConsumptionLPer100Km === undefined) {
    notes.push('Für den Vergleich mit einem Verbrenner Spritpreis und Verbrauch unter Admin → Tesla eintragen.');
  } else {
    notes.push(`Verbrenner: ${costs.fuelConsumptionLPer100Km.toLocaleString('de-DE')} l/100 km zu `
      + `${costs.fuelPricePerLiter.toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} €/l.`);
  }
  if (costs.total.priceMissing) {
    const places = costs.places.filter(p => p.priceMissing).map(p => p.name).join(', ');
    notes.push(`Ohne Preis nicht mitgerechnet: ${places}. Preis im Reiter „Ladevorgänge“ `
      + 'an der Ladung oder unter Admin → Tesla eintragen – die Ersparnis ist dann zu hoch.');
  }
  if (costs.dataSince && costs.dataSince.slice(0, 10) > costs.from) {
    const [y, m, d] = costs.dataSince.slice(0, 10).split('-');
    notes.push(`Aufgezeichnet erst seit ${d}.${m}.${y}.`);
  }
  return notes;
}

/** Bars: charging cost vs. what a combustion car would have cost per period. */
export function chargingCostChart(costs: TeslaChargingCosts, textColor: string): Record<string, unknown> {
  const labels = costs.periods.map(p => periodLabel(p.start, costs.group));
  const series: Record<string, unknown>[] = [{
    name: 'Laden',
    type: 'bar',
    color: '#7cb8ff',
    data: costs.periods.map(p => p.sum.cost),
    tooltip: { valueFormatter: (v: number) => formatEuro(v) }
  }];
  if (costs.total.combustionCost !== undefined) {
    series.push({
      name: 'Verbrenner',
      type: 'bar',
      color: '#ffb366',
      data: costs.periods.map(p => p.sum.combustionCost ?? null),
      tooltip: { valueFormatter: (v: number | null) => formatEuro(v ?? undefined) }
    });
  }
  return {
    animation: false,
    grid: { left: 52, right: 16, top: 32, bottom: 28 },
    legend: { top: 0, textStyle: { color: textColor } },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: labels, axisLabel: { color: textColor } },
    yAxis: { type: 'value', name: '€', nameTextStyle: { color: textColor },
      axisLabel: { color: textColor }, splitLine: { lineStyle: { opacity: 0.15 } } },
    series
  };
}
