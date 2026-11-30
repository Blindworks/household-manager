import { TeslaSentrySession } from '../models/tesla-sentry.model';
import { formatBatteryUsed, sentryFacts, sentryPlaceLabel, sentryPlaceSplit, sentryTimeLabel } from './tesla-sentry.util';

const base: TeslaSentrySession = {
  ongoing: false, startedAt: '2026-11-29T22:00:00', endedAt: '2026-11-30T06:30:00',
  lastOnAt: '2026-11-30T06:15:00', durationMinutes: 510, polls: 10
};

describe('tesla-sentry.util', () => {
  it('formats the battery use', () => {
    expect(formatBatteryUsed(undefined)).toBe('–');
    expect(formatBatteryUsed(0)).toBe('0 %');
    expect(formatBatteryUsed(5)).toBe('−5 %');
  });

  it('shows the end day for a period over midnight and "seit" for a running one', () => {
    expect(sentryTimeLabel(base)).toBe('22:00–30.11. 06:30');
    expect(sentryTimeLabel({ ...base, ongoing: true })).toBe('seit 22:00');
  });

  it('lists only known facts', () => {
    expect(sentryFacts(base)).toEqual(['8 h 30 min']);
    expect(sentryFacts({ ...base, rangeUsedKm: 12.4, usePerHour: 0.8, outsideTemp: 3.4 }))
      .toEqual(['8 h 30 min', '−12 km', '0,8 %/h', '3 °C außen']);
  });

  it('prefers the saved place over home/away', () => {
    expect(sentryPlaceLabel({ ...base, atHome: true })).toBe('Zuhause');
    expect(sentryPlaceLabel({ ...base, atHome: false, place: 'Arbeit' })).toBe('Arbeit');
  });

  it('splits home and away without empty parts', () => {
    expect(sentryPlaceSplit(0, 0)).toBeNull();
    expect(sentryPlaceSplit(90, 0)).toBe('Zuhause 1 h 30 min');
    expect(sentryPlaceSplit(30, 45)).toBe('Zuhause 30 min · Unterwegs 45 min');
  });
});
