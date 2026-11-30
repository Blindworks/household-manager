import { TeslaActivity, TeslaActivitySegment } from '../models/tesla-activity.model';
import { activitySummary, isEmptyActivity, segmentFacts, segmentWidth } from './tesla-activity.util';

function segment(kind: TeslaActivitySegment['kind'], startedAt: string, endedAt: string): TeslaActivitySegment {
  return { kind, startedAt, endedAt, minutes: 0, ongoing: false };
}

const base: TeslaActivity = {
  hours: 24, from: '2026-11-29T12:00:00', to: '2026-11-30T12:00:00', totals: [], distanceKm: 0,
  energyAddedKwh: 0, segments: [], battery: []
};

describe('tesla-activity.util', () => {
  it('computes the share of the window', () => {
    expect(segmentWidth(segment('DRIVING', '2026-11-30T00:00:00', '2026-11-30T06:00:00'), base)).toBe(25);
  });

  it('lists the facts of a segment', () => {
    expect(segmentFacts({ ...segment('CHARGING', base.from, base.to), startBattery: 20, endBattery: 80,
      energyAddedKwh: 40.25, atHome: true })).toEqual(['20 % → 80 %', '+40,3 kWh', 'Zuhause']);
  });

  it('summarises distance and energy only when present', () => {
    expect(activitySummary(base)).toBe('');
    expect(activitySummary({ ...base, distanceKm: 12, energyAddedKwh: 5.5 })).toBe('12 km gefahren · 5,5 kWh geladen');
  });

  it('detects a window without recordings', () => {
    expect(isEmptyActivity({ ...base, segments: [segment('UNKNOWN', base.from, base.to)] })).toBeTrue();
    expect(isEmptyActivity({ ...base, segments: [segment('PARKED', base.from, base.to)] })).toBeFalse();
  });
});
