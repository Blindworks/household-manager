import { periodLabel } from './tesla-charging-costs.util';

describe('tesla-charging-costs.util', () => {
  it('labels periods', () => {
    expect(periodLabel('2026-11-30', 'WEEK')).toBe('KW 49');
    expect(periodLabel('2026-01-01', 'WEEK')).toBe('KW 1');
    expect(periodLabel('2026-11-01', 'MONTH')).toBe('Nov 26');
    expect(periodLabel('2026-01-01', 'YEAR')).toBe('2026');
  });
});
