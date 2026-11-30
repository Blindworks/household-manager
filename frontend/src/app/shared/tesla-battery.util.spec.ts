import { TeslaBattery } from '../models/tesla-battery.model';
import { batteryChart, batteryHint, formatNumber, healthBarWidth, healthTone } from './tesla-battery.util';

describe('tesla-battery.util', () => {
  const base: TeslaBattery = { sessions: 3, samples: 2, energyChargedKwh: 86.4, points: [] };

  it('formats numbers German style and dashes missing values', () => {
    expect(formatNumber(72.04, 1, 'kWh')).toBe('72,0 kWh');
    expect(formatNumber(undefined)).toBe('–');
  });

  it('rates health', () => {
    expect(healthTone(95)).toBe('good');
    expect(healthTone(85)).toBe('watch');
    expect(healthTone(70)).toBe('poor');
    expect(healthTone(undefined)).toBe('unknown');
    expect(healthBarWidth(103)).toBe(100);
  });

  it('asks for charges first, then for original values', () => {
    expect(batteryHint({ ...base, samples: 0 })).toContain('Noch keine Ladung');
    expect(batteryHint(base)).toContain('Admin → Tesla');
    expect(batteryHint({ ...base, healthPercent: 95 })).toBeNull();
  });

  it('plots only present values', () => {
    const chart = batteryChart({
      ...base,
      originalMaxRangeKm: 500,
      points: [{ at: '2026-11-01T02:00:00', maxRangeKm: 475 }, { at: '2026-11-02T02:00:00', capacityKwh: 72 }]
    }, '#fff') as { series: { data: unknown[]; markLine?: unknown }[] };
    expect(chart.series[0].data).toEqual([['2026-11-01T02:00:00', 475]]);
    expect(chart.series[1].data).toEqual([['2026-11-02T02:00:00', 72]]);
    expect(chart.series[0].markLine).toBeDefined();
    expect(chart.series[1].markLine).toBeUndefined();
  });
});
