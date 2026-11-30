import { TeslaStatePoint, TeslaStates, TeslaStateSegment, TeslaVehicleStateKind } from '../models/tesla-states.model';
import { formatDuration } from './tesla-charges.util';
import { activityTimeLabel } from './tesla-activity.util';

export const STATE_LABELS: Record<TeslaVehicleStateKind, string> = {
  DRIVING: 'Fährt',
  CHARGING: 'Lädt',
  ONLINE: 'Wach',
  ASLEEP: 'Schläft',
  OFFLINE: 'Offline',
  UNKNOWN: 'Keine Daten'
};

export const STATE_ICONS: Record<TeslaVehicleStateKind, string> = {
  DRIVING: 'directions_car',
  CHARGING: 'bolt',
  ONLINE: 'wb_sunny',
  ASLEEP: 'bedtime',
  OFFLINE: 'signal_disconnected',
  UNKNOWN: 'cloud_off'
};

/** Value series the chart can show, with label and unit. */
export type StateMetric = 'battery' | 'range' | 'temperature' | 'power' | 'speed' | 'odometer';

export const STATE_METRICS: { key: StateMetric; label: string }[] = [
  { key: 'battery', label: 'Akku' },
  { key: 'range', label: 'Reichweite' },
  { key: 'temperature', label: 'Temperatur' },
  { key: 'power', label: 'Ladeleistung' },
  { key: 'speed', label: 'Tempo' },
  { key: 'odometer', label: 'Kilometerstand' }
];

interface MetricSeries {
  name: string;
  color: string;
  value: (point: TeslaStatePoint) => number | undefined;
}

const METRIC_SERIES: Record<StateMetric, { unit: string; series: MetricSeries[]; zeroBased: boolean }> = {
  battery: { unit: '%', zeroBased: true, series: [{ name: 'Akku', color: '#53e16f', value: p => p.batteryLevel }] },
  range: { unit: 'km', zeroBased: true, series: [{ name: 'Reichweite', color: '#9ecaff', value: p => p.rangeKm }] },
  temperature: {
    unit: '°C', zeroBased: false, series: [
      { name: 'Innen', color: '#ffb59a', value: p => p.insideTemp },
      { name: 'Außen', color: '#9ecaff', value: p => p.outsideTemp }
    ]
  },
  power: { unit: 'kW', zeroBased: true, series: [{ name: 'Ladeleistung', color: '#53e16f', value: p => p.chargerPowerKw }] },
  speed: { unit: 'km/h', zeroBased: true, series: [{ name: 'Tempo', color: '#9ecaff', value: p => p.speedKmh }] },
  odometer: { unit: 'km', zeroBased: false, series: [{ name: 'Kilometerstand', color: '#c0c6d6', value: p => p.odometerKm }] }
};

/** Width of a segment in the bar, in percent of the window. */
export function stateSegmentWidth(segment: TeslaStateSegment, states: TeslaStates): number {
  const window = Date.parse(states.to) - Date.parse(states.from);
  if (window <= 0) {
    return 0;
  }
  return Math.max(0, (Date.parse(segment.endedAt) - Date.parse(segment.startedAt)) * 100 / window);
}

/** "Schläft · Mo., 30.11., 01:05 – Mo., 30.11., 06:40 · 5 h 35 min" */
export function stateSegmentTitle(segment: TeslaStateSegment, states: TeslaStates): string {
  const end = segment.endedAt === states.to && segment.kind !== 'UNKNOWN' ? 'jetzt' : activityTimeLabel(segment.endedAt);
  return `${STATE_LABELS[segment.kind]} · ${activityTimeLabel(segment.startedAt)} – ${end}`
    + ` · ${formatDuration(segment.minutes)}`;
}

/** Detail line of a segment. */
export function stateSegmentFacts(segment: TeslaStateSegment, states: TeslaStates): string[] {
  if (segment.kind === 'UNKNOWN') {
    return [`Keine Abfrage länger als ${states.maxGapMinutes} min (Abruf gescheitert, Backend aus oder vor Beginn der Aufzeichnung)`];
  }
  const facts = [segment.reads === 1 ? '1 Abfrage' : `${segment.reads} Abfragen`];
  if (segment.kind === 'ASLEEP') {
    facts.push('Ohne Werte, das Auto wird zum Lesen nie geweckt');
  }
  return facts;
}

/** Current state: the last piece of the bar, if it is not a gap. */
export function currentState(states: TeslaStates): TeslaStateSegment | null {
  const last = states.segments[states.segments.length - 1];
  return last && last.kind !== 'UNKNOWN' ? last : null;
}

/** True when the metric has at least two values in the window. */
export function hasMetric(states: TeslaStates, metric: StateMetric): boolean {
  return METRIC_SERIES[metric].series.some(s => states.points.filter(p => s.value(p) != null).length > 1);
}

/** Line chart of one metric over the window; points without a value (asleep) are skipped. */
export function stateMetricChart(states: TeslaStates, metric: StateMetric, textColor: string): Record<string, unknown> {
  const config = METRIC_SERIES[metric];
  const format = (v: number) => `${new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1 }).format(v)} ${config.unit}`;
  return {
    animation: false,
    grid: { left: 52, right: 16, top: config.series.length > 1 ? 28 : 12, bottom: 28 },
    legend: config.series.length > 1 ? { top: 0, textStyle: { color: textColor } } : undefined,
    tooltip: { trigger: 'axis', valueFormatter: format },
    xAxis: { type: 'time', min: states.from, max: states.to, axisLabel: { color: textColor } },
    yAxis: {
      type: 'value',
      min: metric === 'battery' ? 0 : undefined,
      max: metric === 'battery' ? 100 : undefined,
      scale: !config.zeroBased,
      axisLabel: { color: textColor, formatter: (v: number) => `${v} ${config.unit}` },
      splitLine: { lineStyle: { opacity: 0.15 } }
    },
    series: config.series.map(s => ({
      name: s.name,
      type: 'line',
      showSymbol: false,
      connectNulls: true,
      color: s.color,
      data: states.points.filter(p => s.value(p) != null).map(p => [p.at, s.value(p)])
    }))
  };
}
