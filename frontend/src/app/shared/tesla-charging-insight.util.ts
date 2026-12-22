import { TeslaStatus, TeslaVehicle } from '../models/tesla.model';
import { HubInsight, HubInsightProgress } from './hub-insight.model';

/** Charging states Tesla reports while energy flows or is about to. */
const CHARGING_STATES = ['charging', 'starting'];
/** A reading older than this gets its time in the text, so an old value is not taken for live. */
export const TESLA_CHARGING_STALE_AFTER_MS = 15 * 60_000;

/**
 * Builds the hub card for the Tesla while it charges ("Tesla lädt") or after it finished
 * while still plugged in ("Tesla fertig geladen"). The finished card disappears once the
 * cable is pulled (Tesla then reports Disconnected). On purpose only the battery level and the
 * expected end, readable at a glance; power and energy are on /tesla. Unknown values are left
 * out, never guessed.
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
      text: staleText(vehicle, now) ?? '',
      progress: progress(vehicle, finishTime(vehicle, now)),
      link: '/tesla'
    };
  }
  if (state === 'complete' && vehicle.pluggedIn !== false) {
    return {
      icon: 'battery_full',
      tone: 'secondary',
      title: 'Tesla fertig geladen',
      text: ['Bereit zum Abstecken', staleText(vehicle, now)].filter(part => !!part).join(' · '),
      progress: progress(vehicle),
      link: '/tesla'
    };
  }
  return null;
}

function progress(vehicle: TeslaVehicle, finishTime?: string): HubInsightProgress | undefined {
  if (vehicle.batteryLevel == null) {
    return undefined;
  }
  return { percent: Math.min(100, Math.max(0, Math.round(vehicle.batteryLevel))), finishTime };
}

/** Expected end from the car's minutes to full, counted from its measuring time. */
function finishTime(vehicle: TeslaVehicle, now: Date): string | undefined {
  const minutes = vehicle.minutesToFullCharge;
  if (minutes == null || minutes <= 0) {
    return undefined;
  }
  const measured = vehicle.measuredAt ? new Date(vehicle.measuredAt) : now;
  const base = isNaN(measured.getTime()) ? now : measured;
  const end = new Date(base.getTime() + minutes * 60_000);
  return `${formatTime(end)} Uhr`;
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

function formatTime(date: Date): string {
  return date.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
}
