import { TeslaStatus, TeslaVehicle } from '../models/tesla.model';
import { buildTeslaChargingInsight } from './tesla-charging-insight.util';

describe('buildTeslaChargingInsight', () => {
  const now = new Date('2026-12-19T10:00:00');

  function status(vehicle: Partial<TeslaVehicle>, configured = true): TeslaStatus {
    return { configured, vehicle: { vin: 'VIN', measuredAt: '2026-12-19T09:58:00', ...vehicle } };
  }

  it('shows nothing without a configured car or state', () => {
    expect(buildTeslaChargingInsight(null, now)).toBeNull();
    expect(buildTeslaChargingInsight({ configured: false }, now)).toBeNull();
    expect(buildTeslaChargingInsight(status({ chargingState: 'Charging' }, false), now)).toBeNull();
  });

  it('shows nothing while unplugged or stopped', () => {
    expect(buildTeslaChargingInsight(status({ chargingState: 'Disconnected', pluggedIn: false }), now)).toBeNull();
    expect(buildTeslaChargingInsight(status({ chargingState: 'Stopped', pluggedIn: true }), now)).toBeNull();
  });

  it('shows the running charge with battery level and expected end only', () => {
    const insight = buildTeslaChargingInsight(status({
      chargingState: 'Charging', batteryLevel: 62, chargeLimit: 80, chargerPowerKw: 11,
      minutesToFullCharge: 92, charge: { energyAddedKwh: 12.34 }
    }), now);
    expect(insight?.title).toBe('Tesla lädt');
    expect(insight?.tone).toBe('primary');
    expect(insight?.progress).toEqual({ percent: 62, finishTime: '11:30 Uhr' });
    expect(insight?.text).toBe('');
    expect(insight?.link).toBe('/tesla');
  });

  it('names a starting charge', () => {
    expect(buildTeslaChargingInsight(status({ chargingState: 'Starting', batteryLevel: 40 }), now)?.title)
      .toBe('Tesla startet das Laden');
  });

  it('shows the finished card while still plugged in', () => {
    const insight = buildTeslaChargingInsight(status({
      chargingState: 'Complete', pluggedIn: true, batteryLevel: 80, charge: { energyAddedKwh: 20 }
    }), now);
    expect(insight?.title).toBe('Tesla fertig geladen');
    expect(insight?.tone).toBe('secondary');
    expect(insight?.progress?.percent).toBe(80);
    expect(insight?.text).toBe('Bereit zum Abstecken');
  });

  it('drops the finished card once unplugged', () => {
    expect(buildTeslaChargingInsight(status({ chargingState: 'Complete', pluggedIn: false }), now)).toBeNull();
  });

  it('adds the reading time when it is old', () => {
    const insight = buildTeslaChargingInsight(status({
      chargingState: 'Charging', batteryLevel: 50, measuredAt: '2026-12-19T09:30:00'
    }), now);
    expect(insight?.text).toBe('Stand 09:30 Uhr');
    expect(insight?.progress).toEqual({ percent: 50, finishTime: undefined });
  });

  it('shows no percentage while the battery level is unknown', () => {
    expect(buildTeslaChargingInsight(status({ chargingState: 'Charging' }), now)?.progress).toBeUndefined();
  });
});
