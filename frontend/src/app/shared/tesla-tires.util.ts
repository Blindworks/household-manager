import { TeslaTireHistory, TeslaTires, TirePosition } from '../models/tesla-tires.model';

/** One tire for the car outline: value, label and whether it is low. */
export interface TireView {
  position: TirePosition;
  label: string;
  /** "2,9 bar" or "–" */
  value: string;
  low: boolean;
}

/** Readings older than this are marked with their time (the car only measures while driving). */
export const TIRE_STALE_AFTER_HOURS = 12;

const LABELS: Record<TirePosition, string> = {
  FL: 'Vorne links',
  FR: 'Vorne rechts',
  RL: 'Hinten links',
  RR: 'Hinten rechts'
};

export const TIRE_POSITIONS: TirePosition[] = ['FL', 'FR', 'RL', 'RR'];

export function tirePressure(tires: Pick<TeslaTires, 'frontLeft' | 'frontRight' | 'rearLeft' | 'rearRight'>,
                             position: TirePosition): number | undefined {
  switch (position) {
    case 'FL': return tires.frontLeft;
    case 'FR': return tires.frontRight;
    case 'RL': return tires.rearLeft;
    case 'RR': return tires.rearRight;
  }
}

export function formatBar(value: number | undefined | null): string {
  if (value === undefined || value === null || !Number.isFinite(value)) {
    return '–';
  }
  return `${value.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 2 })} bar`;
}

export function tireViews(tires: TeslaTires): TireView[] {
  return TIRE_POSITIONS.map(position => ({
    position,
    label: LABELS[position],
    value: formatBar(tirePressure(tires, position)),
    low: tires.lowTires.includes(position)
  }));
}

export function hasAnyPressure(tires: TeslaTires | null | undefined): boolean {
  return !!tires && TIRE_POSITIONS.some(p => tirePressure(tires, p) !== undefined);
}

/** "Empfohlen 2,9 bar" or "Empfohlen vorne 2,9 · hinten 3,0 bar"; null without a value. */
export function recommendedLabel(front: number | undefined, rear: number | undefined): string | null {
  if (front === undefined && rear === undefined) {
    return null;
  }
  if (front === undefined || rear === undefined || front === rear) {
    return `Empfohlen ${formatBar(front ?? rear)}`;
  }
  const short = (v: number) => v.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 2 });
  return `Empfohlen vorne ${short(front)} · hinten ${short(rear)} bar`;
}

/** "Gemessen 28.11. 18:05" when the reading is older than {@link TIRE_STALE_AFTER_HOURS}, else null. */
export function tireStaleLabel(measuredAt: string | undefined, now: Date): string | null {
  if (!measuredAt) {
    return null;
  }
  const time = new Date(measuredAt);
  if (Number.isNaN(time.getTime()) || now.getTime() - time.getTime() < TIRE_STALE_AFTER_HOURS * 3_600_000) {
    return null;
  }
  const date = time.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' });
  const clock = time.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  return `Gemessen ${date} ${clock}`;
}

const SERIES: { position: TirePosition; color: string }[] = [
  { position: 'FL', color: '#6fa8ff' },
  { position: 'FR', color: '#53e16f' },
  { position: 'RL', color: '#e9c400' },
  { position: 'RR', color: '#ff9a4d' }
];

/**
 * Line chart options: one line per tire, the recommended pressure as a line, the warning
 * threshold as a dashed red line and the band between them shaded as tolerance.
 */
export function tireHistoryChart(history: TeslaTireHistory, textColor: string): Record<string, unknown> {
  const recommended = [history.recommendedFront, history.recommendedRear]
    .filter((v): v is number => v !== undefined);
  const upper = recommended.length ? Math.max(...recommended) : undefined;
  const markLines: Record<string, unknown>[] = [
    { yAxis: history.lowPressureBar, name: 'Warnschwelle', lineStyle: { color: '#ff6b6b', type: 'dashed' } }
  ];
  for (const value of new Set(recommended)) {
    markLines.push({ yAxis: value, name: 'Empfohlen', lineStyle: { color: textColor, type: 'solid', opacity: 0.6 } });
  }
  return {
    animation: false,
    grid: { left: 44, right: 16, top: 28, bottom: 28 },
    legend: { top: 0, textStyle: { color: textColor } },
    tooltip: {
      trigger: 'axis',
      valueFormatter: (v: number) => formatBar(v)
    },
    xAxis: { type: 'time', axisLabel: { color: textColor } },
    yAxis: {
      type: 'value',
      scale: true,
      axisLabel: { color: textColor, formatter: (v: number) => v.toLocaleString('de-DE') },
      splitLine: { lineStyle: { opacity: 0.15 } }
    },
    series: SERIES.map((s, index) => ({
      name: LABELS[s.position],
      type: 'line',
      showSymbol: false,
      connectNulls: false,
      color: s.color,
      data: history.points.map(p => [p.at, tirePressure(p, s.position) ?? null]),
      ...(index === 0 ? {
        markLine: {
          symbol: 'none',
          silent: true,
          label: { formatter: '{b}', color: textColor },
          data: markLines
        },
        ...(upper !== undefined && upper > history.lowPressureBar ? {
          markArea: {
            silent: true,
            itemStyle: { color: 'rgba(83, 225, 111, 0.08)' },
            data: [[{ yAxis: history.lowPressureBar }, { yAxis: upper }]]
          }
        } : {})
      } : {})
    }))
  };
}
