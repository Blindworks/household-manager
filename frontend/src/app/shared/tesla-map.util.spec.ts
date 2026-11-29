import { TeslaVehicle } from '../models/tesla.model';
import { teslaMapPosition, teslaMarkerHtml, teslaParkingLabel, teslaPositionAgeLabel } from './tesla-map.util';

describe('tesla-map.util', () => {
  const now = new Date(2026, 10, 29, 18, 0);
  const vehicle = (extra: Partial<TeslaVehicle>): TeslaVehicle => ({ vin: 'VIN', ...extra });

  it('has no position without coordinates', () => {
    expect(teslaMapPosition(vehicle({ latitude: 50.1 }))).toBeNull();
    expect(teslaMapPosition(undefined)).toBeNull();
  });

  it('normalises the heading and keeps it null when unknown', () => {
    expect(teslaMapPosition(vehicle({ latitude: 50.1, longitude: 8.7, heading: 360 }))?.heading).toBe(0);
    expect(teslaMapPosition(vehicle({ latitude: 50.1, longitude: 8.7 }))?.heading).toBeNull();
  });

  it('shows driving instead of a parking time', () => {
    expect(teslaParkingLabel(vehicle({ shiftState: 'D', parkedSince: '2026-11-29T14:05:00' }), now)).toBe('Fährt');
  });

  it('formats parked since today, yesterday and as a minimum', () => {
    expect(teslaParkingLabel(vehicle({ parkedSince: '2026-11-29T14:05:00' }), now)).toBe('Geparkt seit 14:05');
    expect(teslaParkingLabel(vehicle({ parkedSince: '2026-11-28T22:10:00', parkedSinceMinimum: true }), now))
      .toBe('Geparkt seit mind. gestern 22:10');
    expect(teslaParkingLabel(vehicle({}), now)).toBeNull();
  });

  it('names the GPS time only when it is older than 15 minutes', () => {
    expect(teslaPositionAgeLabel(vehicle({ positionAt: '2026-11-29T17:50:00' }), now)).toBeNull();
    expect(teslaPositionAgeLabel(vehicle({ positionAt: '2026-11-29T17:00:00' }), now)).toBe('Position von 17:00');
  });

  it('draws an arrow only with a heading', () => {
    expect(teslaMarkerHtml(null)).toContain('tesla-marker__dot');
    expect(teslaMarkerHtml(90)).toContain('rotate(90deg)');
  });
});
