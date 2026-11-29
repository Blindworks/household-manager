import { TeslaVehicle } from '../models/tesla.model';
import {
  canStartCharging,
  canStopCharging,
  chargeAddedLine,
  chargeLimitRange,
  chargingAmpsRange,
  chargingPowerLine,
  scheduledChargingLabel,
  shownValue,
  timeToMinutes
} from './tesla-charging.util';

describe('tesla-charging.util', () => {
  const charging: TeslaVehicle = {
    vin: 'V1', charging: true, pluggedIn: true, chargingState: 'Charging', chargerPowerKw: 11,
    charge: { chargerActualCurrent: 16, chargerVoltage: 229, chargerPhases: 3, energyAddedKwh: 12.34, rangeAddedKm: 68.2 }
  };

  it('offers start only when plugged in and not charging', () => {
    expect(canStartCharging({ vin: 'V', pluggedIn: true, charging: false, chargingState: 'Stopped' })).toBeTrue();
    expect(canStartCharging({ vin: 'V', pluggedIn: false, charging: false, chargingState: 'Disconnected' })).toBeFalse();
    expect(canStartCharging(charging)).toBeFalse();
    expect(canStopCharging(charging)).toBeTrue();
  });

  it('formats power and added energy', () => {
    expect(chargingPowerLine(charging)).toBe('11 kW · 16 A · 229 V · 3 Phasen');
    expect(chargeAddedLine(charging)).toBe('+12,3 kWh · +68 km');
    expect(chargingPowerLine({ ...charging, charging: false })).toBe('');
  });

  it('narrows the ranges to what the car reports', () => {
    expect(chargeLimitRange({ vin: 'V', charge: { chargeLimitMin: 50, chargeLimitMax: 90 } })).toEqual({ min: 50, max: 90 });
    expect(chargeLimitRange({ vin: 'V' })).toEqual({ min: 50, max: 100 });
    expect(chargingAmpsRange({ vin: 'V', charge: { chargeCurrentRequestMax: 32 } })).toEqual({ min: 1, max: 32 });
    expect(chargingAmpsRange({ vin: 'V' })).toEqual({ min: 1, max: 16 });
  });

  it('describes scheduled charging', () => {
    expect(scheduledChargingLabel({ vin: 'V', charge: { scheduledChargingMode: 'StartAt', scheduledChargingMinutes: 135 } }))
      .toBe('Geplantes Laden ab 02:15');
    expect(scheduledChargingLabel({ vin: 'V', charge: { scheduledChargingMode: 'Off', scheduledChargingMinutes: 135 } }))
      .toBe('Kein geplantes Laden');
    expect(timeToMinutes('02:15')).toBe(135);
    expect(timeToMinutes('')).toBeNull();
  });

  it('keeps a sent value until the car reports it or the hold ends', () => {
    const pending = { value: 90, until: 1000 };
    expect(shownValue(80, pending, 500)).toBe(90);
    expect(shownValue(90, pending, 500)).toBe(90);
    expect(shownValue(80, pending, 1500)).toBe(80);
    expect(shownValue(80, null, 500)).toBe(80);
  });
});
