import { TeslaActivity, TeslaActivityKind, TeslaActivitySegment } from '../models/tesla-activity.model';
import { formatDuration } from './tesla-charges.util';

/** Range options of the activity card in hours, with their button label. */
export const ACTIVITY_RANGES: { hours: number; label: string }[] = [
  { hours: 24, label: '24 h' },
  { hours: 72, label: '3 Tage' },
  { hours: 168, label: '7 Tage' },
  { hours: 720, label: '30 Tage' }
];

export const ACTIVITY_LABELS: Record<TeslaActivityKind, string> = {
  DRIVING: 'Fahren',
  CHARGING: 'Laden',
  PARKED: 'Geparkt',
  UNKNOWN: 'Keine Daten'
};

export const ACTIVITY_ICONS: Record<TeslaActivityKind, string> = {
  DRIVING: 'directions_car',
  CHARGING: 'bolt',
  PARKED: 'local_parking',
  UNKNOWN: 'cloud_off'
};

const ONE = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 1 });

/** Width of a segment in the bar, in percent of the window. */
export function segmentWidth(segment: TeslaActivitySegment, activity: TeslaActivity): number {
  const window = Date.parse(activity.to) - Date.parse(activity.from);
  if (window <= 0) {
    return 0;
  }
  return Math.max(0, (Date.parse(segment.endedAt) - Date.parse(segment.startedAt)) * 100 / window);
}

/** "Mo., 30.11., 14:05" */
export function activityTimeLabel(iso: string): string {
  return new Date(iso).toLocaleString('de-DE', {
    weekday: 'short', day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit'
  });
}

/** "Fahren · 14:05–15:10 · 1 h 05 min" */
export function segmentTitle(segment: TeslaActivitySegment): string {
  const end = segment.ongoing ? 'jetzt' : activityTimeLabel(segment.endedAt);
  return `${ACTIVITY_LABELS[segment.kind]} · ${activityTimeLabel(segment.startedAt)} – ${end}`
    + ` · ${formatDuration(segment.minutes)}`;
}

/** Facts of a segment for the detail line; empty for gaps. */
export function segmentFacts(segment: TeslaActivitySegment): string[] {
  const facts: string[] = [];
  if (segment.startBattery != null && segment.endBattery != null) {
    facts.push(`${segment.startBattery} % → ${segment.endBattery} %`);
  }
  if (segment.distanceKm != null && segment.distanceKm > 0) {
    facts.push(`${ONE.format(segment.distanceKm)} km`);
  }
  if (segment.energyAddedKwh != null && segment.energyAddedKwh > 0) {
    facts.push(`+${ONE.format(segment.energyAddedKwh)} kWh`);
  }
  if (segment.atHome != null && segment.kind !== 'DRIVING') {
    facts.push(segment.atHome ? 'Zuhause' : 'Unterwegs');
  }
  if (segment.kind === 'UNKNOWN') {
    facts.push('Nichts aufgezeichnet (Auto offline, Backend aus oder vor Beginn der Aufzeichnung)');
  }
  return facts;
}

/** "120 km gefahren · 34 kWh geladen", empty when neither happened. */
export function activitySummary(activity: TeslaActivity): string {
  const parts: string[] = [];
  if (activity.distanceKm > 0) {
    parts.push(`${ONE.format(activity.distanceKm)} km gefahren`);
  }
  if (activity.energyAddedKwh > 0) {
    parts.push(`${ONE.format(activity.energyAddedKwh)} kWh geladen`);
  }
  return parts.join(' · ');
}

/** True when nothing at all was recorded in the window. */
export function isEmptyActivity(activity: TeslaActivity): boolean {
  return activity.segments.every(segment => segment.kind === 'UNKNOWN');
}

/** Step line of the battery level at the recorded start and end points. */
export function activityBatteryChart(activity: TeslaActivity, textColor: string): Record<string, unknown> {
  return {
    animation: false,
    grid: { left: 40, right: 16, top: 12, bottom: 28 },
    tooltip: { trigger: 'axis', valueFormatter: (v: number) => `${v} %` },
    xAxis: {
      type: 'time',
      min: activity.from,
      max: activity.to,
      axisLabel: { color: textColor }
    },
    yAxis: {
      type: 'value',
      min: 0,
      max: 100,
      axisLabel: { color: textColor, formatter: (v: number) => `${v} %` },
      splitLine: { lineStyle: { opacity: 0.15 } }
    },
    series: [{
      name: 'Akku',
      type: 'line',
      showSymbol: true,
      symbolSize: 5,
      color: '#53e16f',
      data: activity.battery.map(point => [point.at, point.battery])
    }]
  };
}
