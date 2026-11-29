import { TeslaVehicle } from '../models/tesla.model';

/** Position of the car for the map, or null without coordinates. */
export interface TeslaMapPosition {
  latitude: number;
  longitude: number;
  /** degrees, 0 = north, clockwise; null = no arrow */
  heading: number | null;
}

export function teslaMapPosition(vehicle: TeslaVehicle | undefined): TeslaMapPosition | null {
  if (!vehicle || !isFiniteNumber(vehicle.latitude) || !isFiniteNumber(vehicle.longitude)) {
    return null;
  }
  const heading = isFiniteNumber(vehicle.heading) ? ((vehicle.heading % 360) + 360) % 360 : null;
  return { latitude: vehicle.latitude, longitude: vehicle.longitude, heading };
}

/**
 * Line under the map: "Fährt", "Geparkt seit 14:05" or "Geparkt seit mind. gestern 22:10".
 * Times older than today carry the day. Null when nothing is known.
 */
export function teslaParkingLabel(vehicle: TeslaVehicle | undefined, now: Date): string | null {
  if (!vehicle) {
    return null;
  }
  if (vehicle.shiftState === 'D' || vehicle.shiftState === 'R' || vehicle.shiftState === 'N') {
    return 'Fährt';
  }
  if (!vehicle.parkedSince) {
    return null;
  }
  const since = new Date(vehicle.parkedSince);
  if (Number.isNaN(since.getTime())) {
    return null;
  }
  const prefix = vehicle.parkedSinceMinimum ? 'Geparkt seit mind. ' : 'Geparkt seit ';
  return prefix + dayAndTime(since, now);
}

/** "Position von 14:05" when the GPS fix is older than 15 minutes, else null. */
export function teslaPositionAgeLabel(vehicle: TeslaVehicle | undefined, now: Date): string | null {
  const at = vehicle?.positionAt ? new Date(vehicle.positionAt) : null;
  if (!at || Number.isNaN(at.getTime())) {
    return null;
  }
  return now.getTime() - at.getTime() > 15 * 60_000 ? `Position von ${dayAndTime(at, now)}` : null;
}

/** Marker HTML: a dot, with an arrow rotated to the heading when known. */
export function teslaMarkerHtml(heading: number | null): string {
  if (heading === null) {
    return '<span class="tesla-marker__dot"></span>';
  }
  return `<span class="tesla-marker__arrow" style="transform: rotate(${Math.round(heading)}deg)"></span>`;
}

function dayAndTime(date: Date, now: Date): string {
  const time = date.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
  const days = Math.round((startOfDay(now) - startOfDay(date)) / 86_400_000);
  if (days <= 0) {
    return time;
  }
  if (days === 1) {
    return `gestern ${time}`;
  }
  return `${date.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' })} ${time}`;
}

function startOfDay(date: Date): number {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate()).getTime();
}

function isFiniteNumber(value: number | undefined): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}
