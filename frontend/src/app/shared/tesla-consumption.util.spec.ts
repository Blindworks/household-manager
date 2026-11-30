import { bandLabel, periodLabel } from './tesla-consumption.util';

describe('tesla-consumption.util', () => {
  it('labels periods per grouping', () => {
    const p = { start: '2026-11-23', drives: 1, distanceKm: 10 };
    expect(periodLabel(p, 'DAY')).toBe('23.11.');
    expect(periodLabel(p, 'WEEK')).toBe('KW 48');
    expect(periodLabel({ ...p, start: '2026-11-01' }, 'MONTH')).toBe('Nov 26');
  });

  it('labels negative temperature bands with a minus sign', () => {
    expect(bandLabel({ fromC: -10, toC: -5, drives: 1, distanceKm: 1 })).toBe('−10 bis −5 °C');
  });
});
