import { TeslaStatus, TeslaVehicle } from '../models/tesla.model';
import { TeslaChargeSample } from '../models/tesla-charges.model';

/**
 * Only place that turns the car's state into the charging tile of the wall tablet view
 * (/tablet/tesla). Pure functions, no Angular. Unknown values stay unknown, never guessed.
 */

export type TeslaChargingTileMode = 'charging' | 'starting' | 'complete';

export interface TeslaChargingTile {
  mode: TeslaChargingTileMode;
  title: string;
  batteryLevel?: number;
  chargeLimit?: number;
  /** Battery level when the running session started (from its curve), for the "added" arc. */
  startLevel?: number;
  powerKw?: number;
  /** 0..1 of the power scale (AC 11 kW or DC 250 kW, wider if the car reports more). */
  powerFraction: number;
  powerScaleKw: number;
  fastCharger: boolean;
  energyAddedKwh?: number;
  rangeAddedKm?: number;
  rangeKm?: number;
  /** "1 h 20 min" until the limit is reached */
  remainingLabel?: string;
  /** "14:35" expected end, counted from the car's measuring time */
  finishLabel?: string;
  /** "Stand 12:04" when the reading is older than {@link TESLA_CHARGING_TILE_STALE_MS} */
  staleLabel?: string;
}

export interface TeslaRingArc {
  /** stroke-dasharray value for a circle of {@link TESLA_RING_CIRCUMFERENCE} */
  dash: string;
  /** stroke-dashoffset value */
  offset: number;
}

/** Radius 52 in a 120 × 120 view box. */
export const TESLA_RING_RADIUS = 52;
export const TESLA_RING_CIRCUMFERENCE = 2 * Math.PI * TESLA_RING_RADIUS;
export const TESLA_CHARGING_TILE_STALE_MS = 15 * 60_000;

const AC_SCALE_KW = 11;
const DC_SCALE_KW = 250;
const CHARGING_STATES = ['charging', 'starting'];

/**
 * The tile is shown while the car charges or is about to, and after it finished while the cable is
 * still in (like the hub card). Returns `null` otherwise.
 */
export function buildChargingTile(status: TeslaStatus | null, now: Date,
                                  samples: TeslaChargeSample[] = []): TeslaChargingTile | null {
  const vehicle = status?.configured ? status.vehicle : undefined;
  if (!vehicle) {
    return null;
  }
  const state = vehicle.chargingState?.toLowerCase();
  let mode: TeslaChargingTileMode;
  if (state === 'starting') {
    mode = 'starting';
  } else if (vehicle.charging === true || (state != null && CHARGING_STATES.includes(state))) {
    mode = 'charging';
  } else if (state === 'complete' && vehicle.pluggedIn !== false) {
    mode = 'complete';
  } else {
    return null;
  }

  const fastCharger = vehicle.charge?.fastChargerPresent === true;
  const powerKw = mode === 'complete' ? undefined : positive(vehicle.chargerPowerKw);
  const powerScaleKw = Math.max(fastCharger ? DC_SCALE_KW : AC_SCALE_KW, powerKw ?? 0);
  const minutes = mode === 'complete' ? undefined : positive(vehicle.minutesToFullCharge);
  const measured = parseTime(vehicle.measuredAt);

  return {
    mode,
    title: mode === 'complete' ? 'Fertig geladen' : mode === 'starting' ? 'Laden startet' : 'Lädt',
    batteryLevel: vehicle.batteryLevel,
    chargeLimit: vehicle.chargeLimit,
    startLevel: sessionStartLevel(samples, vehicle),
    powerKw,
    powerFraction: powerKw != null ? Math.min(1, powerKw / powerScaleKw) : 0,
    powerScaleKw,
    fastCharger,
    energyAddedKwh: positive(vehicle.charge?.energyAddedKwh),
    rangeAddedKm: positive(vehicle.charge?.rangeAddedKm),
    rangeKm: vehicle.rangeKm,
    remainingLabel: minutes != null ? formatDuration(minutes) : undefined,
    finishLabel: minutes != null ? formatTime(new Date((measured ?? now).getTime() + minutes * 60_000)) : undefined,
    staleLabel: measured && now.getTime() - measured.getTime() >= TESLA_CHARGING_TILE_STALE_MS
      ? `Stand ${formatTime(measured)}`
      : undefined
  };
}

/** Arc from `fromPercent` to `toPercent` of the ring, starting at 12 o'clock (the svg is rotated −90°). */
export function ringArc(fromPercent: number, toPercent: number): TeslaRingArc {
  const from = clamp(fromPercent) / 100;
  const to = clamp(toPercent) / 100;
  const length = Math.max(0, to - from) * TESLA_RING_CIRCUMFERENCE;
  return {
    dash: `${round(length)} ${round(TESLA_RING_CIRCUMFERENCE)}`,
    offset: round(-from * TESLA_RING_CIRCUMFERENCE)
  };
}

/** Position of the charge limit tick on the ring, in view box coordinates (120 × 120, not rotated). */
export function ringMarker(percent: number): { x1: number; y1: number; x2: number; y2: number } {
  const angle = (clamp(percent) / 100) * 2 * Math.PI - Math.PI / 2;
  const inner = TESLA_RING_RADIUS - 9;
  const outer = TESLA_RING_RADIUS + 9;
  return {
    x1: round(60 + inner * Math.cos(angle)),
    y1: round(60 + inner * Math.sin(angle)),
    x2: round(60 + outer * Math.cos(angle)),
    y2: round(60 + outer * Math.sin(angle))
  };
}

/**
 * Area path of the charging power over the session in a 100 × 30 view box; `null` with fewer than two
 * points with power. The highest value fills the height.
 */
export function powerCurvePath(samples: TeslaChargeSample[]): { line: string; area: string } | null {
  const points = samples
    .map(sample => ({ at: parseTime(sample.at)?.getTime(), kw: sample.powerKw }))
    .filter((p): p is { at: number; kw: number } => p.at != null && p.kw != null && p.kw >= 0)
    .sort((a, b) => a.at - b.at);
  if (points.length < 2) {
    return null;
  }
  const start = points[0].at;
  const span = points[points.length - 1].at - start || 1;
  const max = Math.max(...points.map(p => p.kw)) || 1;
  const coords = points.map(p => `${round(((p.at - start) / span) * 100)},${round(28 - (p.kw / max) * 26)}`);
  const line = `M${coords.join(' L')}`;
  return { line, area: `${line} L100,30 L0,30 Z` };
}

/** "1 h 20 min", "45 min" */
export function formatDuration(minutes: number): string {
  const total = Math.round(minutes);
  const hours = Math.floor(total / 60);
  const rest = total % 60;
  if (hours === 0) {
    return `${rest} min`;
  }
  return rest === 0 ? `${hours} h` : `${hours} h ${rest} min`;
}

export function formatKw(value: number): string {
  return value.toLocaleString('de-DE', { maximumFractionDigits: value >= 100 ? 0 : 1 });
}

function sessionStartLevel(samples: TeslaChargeSample[], vehicle: TeslaVehicle): number | undefined {
  const first = samples.find(sample => sample.batteryLevel != null)?.batteryLevel;
  if (first == null || vehicle.batteryLevel == null || first > vehicle.batteryLevel) {
    return undefined;
  }
  return first;
}

function positive(value: number | undefined): number | undefined {
  return value != null && value > 0 ? value : undefined;
}

function parseTime(value: string | undefined): Date | undefined {
  if (!value) {
    return undefined;
  }
  const date = new Date(value);
  return isNaN(date.getTime()) ? undefined : date;
}

function clamp(percent: number): number {
  return Math.min(100, Math.max(0, percent));
}

function round(value: number): number {
  return Math.round(value * 100) / 100;
}

function formatTime(date: Date): string {
  return date.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
}
