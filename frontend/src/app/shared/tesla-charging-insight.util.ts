import { TeslaStatus, TeslaVehicle } from '../models/tesla.model';
import { HubInsight } from './hub-insight.model';

/** Charging states Tesla reports while energy flows or is about to. */
const CHARGING_STATES = ['charging', 'starting'];
/** A reading older than this gets its time in the text, so an old value is not taken for live. */
export const TESLA_CHARGING_STALE_AFTER_MS = 15 * 60_000;

/**
 * Builds the hub card for the Tesla while it charges ("Tesla lädt") or after it finished
 * while still plugged in ("Tesla fertig geladen"). The finished card disappears once the
 * cable is pulled (Tesla then reports Disconnected). Unknown values are left out, never guessed.
 *
 * @returns `null` when the car is neither charging nor finished, or no state is known.
 */
export function buildTeslaChargingInsight(status: TeslaStatus | null, now: Date): HubInsight | null {
  const vehicle = status?.configured ? status.vehicle : undefined;
  if (!vehicle) {
    return null;
  }
  const state = vehicle.chargingState?.toLowerCase();
  if (vehicle.charging === true || (state != null && CHARGING_STATES.includes(state))) {
    return {
      icon: 'ev_station',
      tone: 'primary',
      title: state === 'starting' ? 'Tesla startet das Laden' : 'Tesla lädt',
      text: join([...chargingParts(vehicle, now), staleText(vehicle, now)]),
      link: '/tesla'
    };
  }
  if (state === 'complete' && vehicle.pluggedIn !== false) {
    return {
      icon: 'battery_full',
      tone: 'secondary',
      title: 'Tesla fertig geladen',
      text: join([
        vehicle.batteryLevel != null ? `Akku ${vehicle.batteryLevel} %` : null,
        energyText(vehicle),
        'bereit zum Abstecken',
        staleText(vehicle, now)
      ]),
      link: '/tesla'
    };
  }
  return null;
}

function chargingParts(vehicle: TeslaVehicle, now: Date): (string | null)[] {
  const battery = vehicle.batteryLevel != null
    ? (vehicle.chargeLimit != null ? `${vehicle.batteryLevel} % → ${vehicle.chargeLimit} %` : `Akku ${vehicle.batteryLevel} %`)
    : null;
  const power = vehicle.chargerPowerKw != null && vehicle.chargerPowerKw > 0
    ? `${formatNumber(vehicle.chargerPowerKw)} kW`
    : null;
  return [battery, power, energyText(vehicle), finishText(vehicle, now)];
}

function energyText(vehicle: TeslaVehicle): string | null {
  const kwh = vehicle.charge?.energyAddedKwh;
  return kwh != null && kwh > 0 ? `+${formatNumber(kwh)} kWh` : null;
}

/** Expected end from the car's minutes to full, counted from its measuring time. */
function finishText(vehicle: TeslaVehicle, now: Date): string | null {
  const minutes = vehicle.minutesToFullCharge;
  if (minutes == null || minutes <= 0) {
    return null;
  }
  const measured = vehicle.measuredAt ? new Date(vehicle.measuredAt) : now;
  const base = isNaN(measured.getTime()) ? now : measured;
  const end = new Date(base.getTime() + minutes * 60_000);
  return `fertig ca. ${formatTime(end)} Uhr`;
}

function staleText(vehicle: TeslaVehicle, now: Date): string | null {
  if (!vehicle.measuredAt) {
    return null;
  }
  const measured = new Date(vehicle.measuredAt);
  if (isNaN(measured.getTime()) || now.getTime() - measured.getTime() < TESLA_CHARGING_STALE_AFTER_MS) {
    return null;
  }
  return `Stand ${formatTime(measured)} Uhr`;
}

function join(parts: (string | null)[]): string {
  return parts.filter((part): part is string => !!part).join(' · ');
}

function formatNumber(value: number): string {
  return value.toLocaleString('de-DE', { maximumFractionDigits: 1 });
}

function formatTime(date: Date): string {
  return date.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
}
