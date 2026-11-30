import { consumptionNote, efficiencyTone, formatKm, realRangeHint } from './tesla-real-range.util';

describe('tesla-real-range.util', () => {
  it('formats whole kilometres', () => {
    expect(formatKm(1234.6)).toBe('1.235 km');
    expect(formatKm(undefined)).toBe('–');
  });

  it('rates the efficiency', () => {
    expect(efficiencyTone(97)).toBe('good');
    expect(efficiencyTone(85)).toBe('watch');
    expect(efficiencyTone(70)).toBe('poor');
    expect(efficiencyTone(undefined)).toBe('unknown');
  });

  it('explains missing data', () => {
    expect(realRangeHint({ drives: 3, drivesUsed: 1, distanceKm: 8 })).toContain('zu wenige');
    expect(realRangeHint({ drives: 3, drivesUsed: 3, distanceKm: 80, efficiencyPercent: 90 })).toBeNull();
    expect(consumptionNote({ drives: 3, drivesUsed: 3, distanceKm: 80 })).toContain('Admin → Tesla');
  });
});
