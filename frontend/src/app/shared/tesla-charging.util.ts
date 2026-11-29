import { TeslaVehicle } from '../models/tesla.model';

/**
 * Only place that turns the car's charging state into texts, bounds and button rules for
 * the charging panel of the Tesla view. Pure functions, no Angular.
 */

export interface TeslaRange {
  min: number;
  max: number;
}

/** A value the user just sent, shown until the car reports it or the hold time ends. */
export interface TeslaPendingValue {
  value: number;
  until: number;
}

/** The car reports a new value only with the next read; keep showing the sent one this long. */
export const TESLA_PENDING_HOLD_MS = 60_000;

/** Fallback when the car does not report its maximum current (11 kW wallbox, 3 × 16 A). */
const DEFAULT_MAX_AMPS = 16;

export function chargeLimitRange(vehicle: TeslaVehicle): TeslaRange {
  const min = Math.max(50, vehicle.charge?.chargeLimitMin ?? 50);
  const max = Math.min(100, vehicle.charge?.chargeLimitMax ?? 100);
  return min <= max ? { min, max } : { min: 50, max: 100 };
}

export function chargingAmpsRange(vehicle: TeslaVehicle): TeslaRange {
  const reported = vehicle.charge?.chargeCurrentRequestMax;
  return { min: 1, max: reported && reported > 0 ? Math.min(48, reported) : DEFAULT_MAX_AMPS };
}

/** Start is offered only with the cable plugged in and the car not charging. */
export function canStartCharging(vehicle: TeslaVehicle): boolean {
  return vehicle.pluggedIn === true && vehicle.charging !== true && vehicle.chargingState !== 'Disconnected';
}

export function canStopCharging(vehicle: TeslaVehicle): boolean {
  return vehicle.charging === true;
}

/** "11 kW · 16 A · 229 V · 3 Phasen" while charging, empty otherwise. */
export function chargingPowerLine(vehicle: TeslaVehicle): string {
  if (vehicle.charging !== true) {
    return '';
  }
  const parts: string[] = [];
  const charge = vehicle.charge;
  if (vehicle.chargerPowerKw !== undefined) {
    parts.push(`${formatNumber(vehicle.chargerPowerKw, 1)} kW`);
  }
  if (charge?.chargerActualCurrent !== undefined) {
    parts.push(`${charge.chargerActualCurrent} A`);
  }
  if (charge?.chargerVoltage) {
    parts.push(`${charge.chargerVoltage} V`);
  }
  if (charge?.chargerPhases) {
    parts.push(charge.chargerPhases === 1 ? '1 Phase' : `${charge.chargerPhases} Phasen`);
  }
  if (charge?.fastChargerPresent) {
    parts.push('Schnelllader');
  }
  return parts.join(' · ');
}

/** "+12,3 kWh · +68 km" of the current or last session, empty without data. */
export function chargeAddedLine(vehicle: TeslaVehicle): string {
  const charge = vehicle.charge;
  const parts: string[] = [];
  if (charge?.energyAddedKwh) {
    parts.push(`+${formatNumber(charge.energyAddedKwh, 1)} kWh`);
  }
  if (charge?.rangeAddedKm) {
    parts.push(`+${formatNumber(charge.rangeAddedKm, 0)} km`);
  }
  return parts.join(' · ');
}

/** Scheduled charging is on when the car reports mode StartAt with a start time. */
export function scheduledChargingMinutes(vehicle: TeslaVehicle): number | null {
  const charge = vehicle.charge;
  return charge?.scheduledChargingMode === 'StartAt' && charge.scheduledChargingMinutes !== undefined
    ? charge.scheduledChargingMinutes
    : null;
}

/** "Geplantes Laden ab 02:00", "Abfahrtszeit eingestellt" or "Kein geplantes Laden". */
export function scheduledChargingLabel(vehicle: TeslaVehicle): string {
  const minutes = scheduledChargingMinutes(vehicle);
  if (minutes !== null) {
    return `Geplantes Laden ab ${minutesToTime(minutes)}`;
  }
  if (vehicle.charge?.scheduledChargingMode === 'DepartBy') {
    return 'Abfahrtszeit im Auto eingestellt';
  }
  return 'Kein geplantes Laden';
}

export function minutesToTime(minutes: number): string {
  const h = Math.floor(minutes / 60) % 24;
  const m = minutes % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

/** "HH:MM" from an <input type=time> to minutes after midnight, null if unreadable. */
export function timeToMinutes(time: string): number | null {
  const match = /^(\d{1,2}):(\d{2})/.exec(time);
  if (!match) {
    return null;
  }
  const h = Number(match[1]);
  const m = Number(match[2]);
  return h < 24 && m < 60 ? h * 60 + m : null;
}

/** The pending value while it is held and the car still reports something else, else the car's value. */
export function shownValue(server: number | undefined, pending: TeslaPendingValue | null, now: number): number | undefined {
  if (pending && now < pending.until && server !== pending.value) {
    return pending.value;
  }
  return server;
}

function formatNumber(value: number, digits: number): string {
  return value.toLocaleString('de-DE', { maximumFractionDigits: digits });
}
