import { COMPARISON_PERIODS, bucketShares, comparisonBars } from './tesla-cost.util';
import { TeslaCostForecast } from '../models/tesla-cost.model';

describe('tesla-cost.util', () => {
  const base: TeslaCostForecast = {
    days: 30, basisDays: 30, sessions: 2, energyAddedKwh: 100, gridKwh: 100, cost: 30, priceMissing: false,
    perMonth: 100, perYear: 1200, perFiveYears: 6000, distanceKm: 800, acLossPercent: 10, dcLossPercent: 12,
    buckets: [
      { kind: 'HOME', sessions: 1, energyAddedKwh: 70, gridKwh: 75, cost: 20, priceMissing: false },
      { kind: 'OTHER', sessions: 1, energyAddedKwh: 30, gridKwh: 25, priceMissing: true }
    ]
  };
  const comparison = {
    car: 'A-Klasse', consumptionDefault: false, fuelPriceSource: 'E10_LIVE' as const,
    perMonth: 150, perYear: 1800, perFiveYears: 9000
  };

  it('scales the bars to the larger cost and computes the savings', () => {
    const bars = comparisonBars({ ...base, comparison }, COMPARISON_PERIODS[1])!;
    expect(bars.tesla).toBe(1200);
    expect(bars.combustion).toBe(1800);
    expect(bars.combustionWidth).toBe(100);
    expect(bars.teslaWidth).toBeCloseTo(66.7, 1);
    expect(bars.savings).toBe(600);
    expect(bars.savingsPercent).toBe(33);
  });

  it('reports extra cost when the Tesla is dearer', () => {
    const bars = comparisonBars({ ...base, comparison: { ...comparison, perMonth: 80 } }, COMPARISON_PERIODS[0])!;
    expect(bars.savings).toBe(-20);
    expect(bars.teslaWidth).toBe(100);
  });

  it('has no bars without comparison or cost of the period', () => {
    expect(comparisonBars(base, COMPARISON_PERIODS[0])).toBeNull();
    expect(comparisonBars({ ...base, comparison: { ...comparison, perYear: undefined } }, COMPARISON_PERIODS[1]))
      .toBeNull();
  });

  it('shares the buckets by grid energy, also without price', () => {
    const shares = bucketShares(base);
    expect(shares.map(s => s.percent)).toEqual([75, 25]);
    expect(shares[1].label).toBe('Unterwegs');
  });
});
