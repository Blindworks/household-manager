import { TeslaStatus, TeslaVehicle } from '../models/tesla.model';
import { buildChargingTile, formatDuration, powerCurvePath, ringArc, ringMarker } from './tesla-charging-tile.util';

function status(vehicle: Partial<TeslaVehicle>): TeslaStatus {
  return { configured: true, vehicle: { vin: 'V', ...vehicle } };
}

describe('tesla-charging-tile.util', () => {
  const now = new Date('2026-12-21T10:00:00');

  it('builds the tile while charging', () => {
    const tile = buildChargingTile(status({
      chargingState: 'Charging', charging: true, batteryLevel: 54, chargeLimit: 80, chargerPowerKw: 11,
      minutesToFullCharge: 80, measuredAt: '2026-12-21T09:58:00',
      charge: { energyAddedKwh: 12.4, rangeAddedKm: 70 }
    }), now, [
      { at: '2026-12-21T08:00:00', batteryLevel: 30, powerKw: 11 },
      { at: '2026-12-21T09:00:00', batteryLevel: 45, powerKw: 10.8 }
    ]);
    expect(tile).toEqual(jasmine.objectContaining({
      mode: 'charging', title: 'Lädt', batteryLevel: 54, chargeLimit: 80, startLevel: 30,
      powerKw: 11, powerFraction: 1, powerScaleKw: 11, fastCharger: false,
      energyAddedKwh: 12.4, rangeAddedKm: 70, remainingLabel: '1 h 20 min', finishLabel: '11:18'
    }));
    expect(tile?.staleLabel).toBeUndefined();
  });

  it('scales the power gauge to 250 kW at a DC charger', () => {
    const tile = buildChargingTile(status({ charging: true, chargerPowerKw: 125, charge: { fastChargerPresent: true } }), now);
    expect(tile?.powerScaleKw).toBe(250);
    expect(tile?.powerFraction).toBe(0.5);
    expect(tile?.fastCharger).toBeTrue();
  });

  it('shows the finished tile only while plugged in', () => {
    expect(buildChargingTile(status({ chargingState: 'Complete', pluggedIn: true, batteryLevel: 80 }), now)?.mode)
      .toBe('complete');
    expect(buildChargingTile(status({ chargingState: 'Complete', pluggedIn: false }), now)).toBeNull();
  });

  it('is hidden when the car does not charge or nothing is configured', () => {
    expect(buildChargingTile(status({ chargingState: 'Disconnected' }), now)).toBeNull();
    expect(buildChargingTile({ configured: false }, now)).toBeNull();
    expect(buildChargingTile(null, now)).toBeNull();
  });

  it('marks an old reading', () => {
    const tile = buildChargingTile(status({ charging: true, measuredAt: '2026-12-21T09:30:00' }), now);
    expect(tile?.staleLabel).toBe('Stand 09:30');
  });

  it('ignores a session start above the current level', () => {
    const tile = buildChargingTile(status({ charging: true, batteryLevel: 40 }), now,
      [{ at: '2026-12-21T08:00:00', batteryLevel: 60 }]);
    expect(tile?.startLevel).toBeUndefined();
  });

  it('draws ring arcs and the limit marker', () => {
    const arc = ringArc(25, 50);
    expect(arc.offset).toBeCloseTo(-81.68, 1);
    expect(Number(arc.dash.split(' ')[0])).toBeCloseTo(81.68, 1);
    expect(ringMarker(0)).toEqual({ x1: 60, y1: 17, x2: 60, y2: -1 });
  });

  it('builds a power curve from at least two points', () => {
    expect(powerCurvePath([{ at: '2026-12-21T08:00:00', powerKw: 11 }])).toBeNull();
    const path = powerCurvePath([
      { at: '2026-12-21T08:00:00', powerKw: 11 },
      { at: '2026-12-21T09:00:00', powerKw: 5.5 }
    ]);
    expect(path?.line).toBe('M0,2 L100,15');
    expect(path?.area).toBe('M0,2 L100,15 L100,30 L0,30 Z');
  });

  it('formats durations', () => {
    expect(formatDuration(45)).toBe('45 min');
    expect(formatDuration(120)).toBe('2 h');
    expect(formatDuration(95)).toBe('1 h 35 min');
  });
});
