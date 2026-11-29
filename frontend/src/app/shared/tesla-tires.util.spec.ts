import { TeslaTires } from '../models/tesla-tires.model';
import { formatBar, hasAnyPressure, recommendedLabel, tireHistoryChart, tireStaleLabel, tireViews } from './tesla-tires.util';

describe('tesla-tires.util', () => {
  const tires: TeslaTires = {
    configured: true, frontLeft: 2.9, frontRight: 2.85, rearLeft: 2.4, recommendedFront: 2.9,
    recommendedRear: 2.9, lowPressureBar: 2.6, lowTires: ['RL']
  };

  it('formats bar values and dashes missing ones', () => {
    expect(formatBar(2.9)).toBe('2,9 bar');
    expect(formatBar(2.85)).toBe('2,85 bar');
    expect(formatBar(undefined)).toBe('–');
  });

  it('builds four views and marks low tires', () => {
    const views = tireViews(tires);
    expect(views.map(v => v.position)).toEqual(['FL', 'FR', 'RL', 'RR']);
    expect(views.find(v => v.position === 'RL')?.low).toBeTrue();
    expect(views.find(v => v.position === 'FL')?.low).toBeFalse();
    expect(views.find(v => v.position === 'RR')?.value).toBe('–');
  });

  it('knows whether any pressure exists', () => {
    expect(hasAnyPressure(tires)).toBeTrue();
    expect(hasAnyPressure({ configured: true, lowPressureBar: 2.6, lowTires: [] })).toBeFalse();
    expect(hasAnyPressure(null)).toBeFalse();
  });

  it('labels the recommended pressure', () => {
    expect(recommendedLabel(2.9, 2.9)).toBe('Empfohlen 2,9 bar');
    expect(recommendedLabel(2.9, 3)).toBe('Empfohlen vorne 2,9 · hinten 3,0 bar');
    expect(recommendedLabel(undefined, undefined)).toBeNull();
  });

  it('shows the measuring time only for old readings', () => {
    const now = new Date('2026-11-29T12:00:00');
    expect(tireStaleLabel('2026-11-29T08:00:00', now)).toBeNull();
    expect(tireStaleLabel('2026-11-28T18:05:00', now)).toBe('Gemessen 28.11. 18:05');
    expect(tireStaleLabel(undefined, now)).toBeNull();
  });

  it('draws threshold, recommended line and tolerance band', () => {
    const options = tireHistoryChart({
      days: 30, recommendedFront: 2.9, recommendedRear: 2.9, lowPressureBar: 2.6,
      points: [{ at: '2026-11-28T10:00:00', frontLeft: 2.9 }]
    }, '#fff') as { series: { data: unknown[]; markLine?: { data: { yAxis: number }[] }; markArea?: unknown }[] };
    expect(options.series.length).toBe(4);
    expect(options.series[0].markLine?.data.map(d => d.yAxis)).toEqual([2.6, 2.9]);
    expect(options.series[0].markArea).toBeDefined();
    expect(options.series[1].data).toEqual([['2026-11-28T10:00:00', null]]);
  });
});
