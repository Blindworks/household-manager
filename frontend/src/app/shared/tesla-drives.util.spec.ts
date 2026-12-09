import { TeslaDrive } from '../models/tesla-drives.model';
import {
  driveDetailFacts, driveFacts, driveRouteLabel, driveTimeLabel, formatDriveDuration, formatKm, hasDriveChart
} from './tesla-drives.util';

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

  it('lists the known details of a drive', () => {
    const facts = driveDetailFacts({
      drive: { ...drive, startBattery: 80, endBattery: 76 }, durationMinutes: 30, averageSpeedKmh: 25,
      energyKwh: 2.6, whPerKm: 208, startRangeKm: 300, endRangeKm: 281.6, insideTempStart: 15, insideTempEnd: 21.5,
      climateOn: true, samples: []
    });
    const byLabel = Object.fromEntries(facts.map(f => [f.label, f.value]));
    expect(byLabel['Dauer']).toBe('ca. 30 min');
    expect(byLabel['Energie']).toBe('ca. 2,6 kWh');
    expect(byLabel['Verbrauch']).toBe('208 Wh/km');
    expect(byLabel['Akku']).toBe('80 → 76 %');
    expect(byLabel['Innen']).toBe('15,0 → 21,5 °C');
    expect(byLabel['Klima']).toBe('an');
    expect(byLabel['Effizienz']).toBeUndefined();
    expect(formatDriveDuration(78)).toBe('1 h 18 min');
  });

  it('needs two reads for a chart', () => {
    const base = { drive, durationMinutes: 30, samples: [] };
    expect(hasDriveChart(base)).toBeFalse();
    expect(hasDriveChart({ ...base, samples: [
      { at: '2026-11-30T08:00:00', state: 'DRIVING', speedKmh: 50 },
      { at: '2026-11-30T08:10:00', state: 'DRIVING', batteryLevel: 78 }
    ] })).toBeTrue();
  });
});
