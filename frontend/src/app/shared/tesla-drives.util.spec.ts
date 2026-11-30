import { TeslaDrive } from '../models/tesla-drives.model';
import { driveFacts, driveRouteLabel, driveTimeLabel, formatKm } from './tesla-drives.util';

const drive: TeslaDrive = {
  id: 1, startedAt: '2026-11-30T08:00:00', endedAt: '2026-11-30T08:30:00', distanceKm: 12.5,
  odometerKm: 22700, startAtHome: true, endAtHome: false, batteryUsed: 4, rangeUsedKm: 18.4,
  maxSpeedKmh: 98, observed: true, route: []
};

describe('tesla-drives.util', () => {
  it('formats distance, times and places', () => {
    expect(formatKm(12.5)).toBe('12,5 km');
    expect(formatKm(undefined)).toBe('–');
    expect(driveTimeLabel(drive)).toBe('08:00–08:30');
    expect(driveRouteLabel(drive)).toBe('Zuhause → Unterwegs');
    expect(driveRouteLabel({ ...drive, startPlace: 'Arbeit' })).toBe('Arbeit → Unterwegs');
    expect(driveRouteLabel({ ...drive, startAtHome: undefined })).toBe('– → Unterwegs');
  });

  it('shows the end day of a drive over midnight', () => {
    expect(driveTimeLabel({ ...drive, startedAt: '2026-11-30T23:50:00', endedAt: '2026-12-01T00:20:00' }))
      .toBe('23:50–01.12. 00:20');
  });

  it('lists the known facts only', () => {
    expect(driveFacts(drive)).toEqual(['Akku −4 %', 'Reichweite −18 km', 'bis 98 km/h']);
    expect(driveFacts({ ...drive, batteryUsed: -1, rangeUsedKm: undefined, maxSpeedKmh: undefined }))
      .toEqual(['Akku +1 %']);
  });
});
