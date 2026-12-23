import { COMPARISON_PERIODS, bucketPrice, bucketShares, comparisonBars, drivenLine } from './tesla-cost.util';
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
    const bars = comparisonBars({ ...base, comparison }, COMPARISON_PERIODS[2])!;
    expect(bars.tesla).toBe(1200);
    expect(bars.combustion).toBe(1800);
    expect(bars.combustionWidth).toBe(100);
    expect(bars.teslaWidth).toBeCloseTo(66.7, 1);
    expect(bars.savings).toBe(600);
    expect(bars.savingsPercent).toBe(33);
  });

  it('reports extra cost when the Tesla is dearer', () => {
    const bars = comparisonBars({ ...base, comparison: { ...comparison, perMonth: 80 } }, COMPARISON_PERIODS[1])!;
    expect(bars.savings).toBe(-20);
    expect(bars.teslaWidth).toBe(100);
  });

  it('has no bars without comparison or cost of the period', () => {
    expect(comparisonBars(base, COMPARISON_PERIODS[1])).toBeNull();
    expect(comparisonBars({ ...base, comparison: { ...comparison, perYear: undefined } }, COMPARISON_PERIODS[2]))
      .toBeNull();
  });

  it('compares the cost of the kilometres actually driven', () => {
    const bars = comparisonBars({ ...base, comparison: { ...comparison, combustionCost: 90 } }, COMPARISON_PERIODS[0])!;
    expect(bars.tesla).toBe(30);
    expect(bars.combustion).toBe(90);
    expect(bars.savings).toBe(60);
  });

  it('describes the driven kilometres and the fuel the car would have needed', () => {
    expect(drivenLine({ ...base, comparison: { ...comparison, litersPer100Km: 6.5 } }))
      .toBe('800 km in 30 Tagen gefahren · A-Klasse hätte ca. 52 l E10 gebraucht');
    expect(drivenLine(base)).toBe('800 km in 30 Tagen gefahren');
    expect(drivenLine({ ...base, distanceKm: 0 })).toBeNull();
  });

  it('shares the buckets by grid energy, also without price', () => {
    const shares = bucketShares(base);
    expect(shares.map(s => s.percent)).toEqual([75, 25]);
    expect(shares[1].label).toBe('Unterwegs');
  });

  it('shows the average paid away from home, the set price only when a session has none', () => {
    const other = { kind: 'OTHER' as const, sessions: 9, energyAddedKwh: 220.4, gridKwh: 243.8, cost: 88.76, priceMissing: false };
    expect(bucketPrice(other, base)).toBe('Ø 0,36 €/kWh');
    expect(bucketPrice({ ...other, priceMissing: true }, base)).toBe('kein Preis');
  });
});
