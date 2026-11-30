import { TeslaBattery } from '../models/tesla-battery.model';

/** The only formatting of the battery health card. */

export function formatNumber(value: number | undefined | null, digits = 1, unit = ''): string {
  if (value === undefined || value === null || !Number.isFinite(value)) {
    return '–';
  }
  const text = value.toLocaleString('de-DE', { minimumFractionDigits: digits, maximumFractionDigits: digits });
  return unit ? `${text} ${unit}` : text;
}

/** Tone of the health value: ≥ 90 % good, ≥ 80 % watch, below that poor. */
export function healthTone(percent: number | undefined): 'good' | 'watch' | 'poor' | 'unknown' {
  if (percent === undefined) {
    return 'unknown';
  }
  return percent >= 90 ? 'good' : percent >= 80 ? 'watch' : 'poor';
}

/** Width of the health bar in percent (0–100). */
export function healthBarWidth(percent: number | undefined): number {
  return percent === undefined ? 0 : Math.max(0, Math.min(100, percent));
}

export function basisLabel(battery: TeslaBattery): string | null {
  if (battery.basis === 'RANGE') {
    return 'aus der maximalen Reichweite';
  }
  if (battery.basis === 'CAPACITY') {
    return 'aus der Kapazität';
  }
  return null;
}

/** Hint shown instead of a health value; null when there is one. */
export function batteryHint(battery: TeslaBattery): string | null {
  if (battery.samples === 0) {
    return 'Noch keine Ladung über 5 kWh aufgezeichnet. Der Batteriezustand füllt sich mit jeder größeren Ladung.';
  }
  if (battery.healthPercent === undefined) {
    return 'Für Zustand und Degradation die Neuwerte (Kapazität oder Reichweite bei 100 %) unter Admin → Tesla eintragen.';
  }
  return null;
}

export function batteryChart(battery: TeslaBattery, textColor: string): Record<string, unknown> {
  const markLine = (value: number | undefined, name: string) => value === undefined ? {} : {
    markLine: {
      symbol: 'none',
      silent: true,
      label: { formatter: name, color: textColor },
      lineStyle: { color: textColor, type: 'dashed', opacity: 0.6 },
      data: [{ yAxis: value }]
    }
  };
  return {
    animation: false,
    grid: { left: 48, right: 52, top: 32, bottom: 28 },
    legend: { top: 0, textStyle: { color: textColor } },
    tooltip: { trigger: 'item' },
    xAxis: { type: 'time', axisLabel: { color: textColor } },
    yAxis: [
      { type: 'value', scale: true, name: 'km', nameTextStyle: { color: textColor },
        axisLabel: { color: textColor }, splitLine: { lineStyle: { opacity: 0.15 } } },
      { type: 'value', scale: true, name: 'kWh', nameTextStyle: { color: textColor },
        axisLabel: { color: textColor }, splitLine: { show: false } }
    ],
    series: [
      {
        name: 'Max. Reichweite',
        type: 'scatter',
        yAxisIndex: 0,
        color: '#53e16f',
        data: battery.points.filter(p => p.maxRangeKm !== undefined).map(p => [p.at, p.maxRangeKm]),
        tooltip: { valueFormatter: (v: number) => formatNumber(v, 0, 'km') },
        ...markLine(battery.originalMaxRangeKm, 'Neu')
      },
      {
        name: 'Kapazität',
        type: 'scatter',
        yAxisIndex: 1,
        color: '#7cb8ff',
        data: battery.points.filter(p => p.capacityKwh !== undefined).map(p => [p.at, p.capacityKwh]),
        tooltip: { valueFormatter: (v: number) => formatNumber(v, 1, 'kWh') },
        ...markLine(battery.originalCapacityKwh, 'Neu')
      }
    ]
  };
}
