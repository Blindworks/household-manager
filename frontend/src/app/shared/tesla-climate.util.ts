import {
  TeslaClimateState,
  TeslaCopTemperature,
  TeslaKeeperMode,
  TeslaOverheatProtection,
  TeslaSeat
} from '../models/tesla.model';

/**
 * Only preparation of the Tesla climate settings for the Tesla view (seats, temperature steps,
 * mode labels). Pure functions, no Angular.
 */

export const TESLA_MIN_TEMP = 15;
export const TESLA_MAX_TEMP = 28;
export const TESLA_TEMP_STEP = 0.5;
export const TESLA_MAX_SEAT_LEVEL = 3;

export interface TeslaClimateSeat {
  seat: TeslaSeat;
  label: string;
  /** 0 (off) to 3 */
  level: number;
}

export interface TeslaModeOption<T extends string> {
  value: T;
  label: string;
}

export const KEEPER_OPTIONS: TeslaModeOption<TeslaKeeperMode>[] = [
  { value: 'OFF', label: 'Aus' },
  { value: 'ON', label: 'Halten' },
  { value: 'DOG', label: 'Hund' },
  { value: 'CAMP', label: 'Camping' }
];

export const OVERHEAT_OPTIONS: TeslaModeOption<TeslaOverheatProtection>[] = [
  { value: 'OFF', label: 'Aus' },
  { value: 'ON', label: 'An' },
  { value: 'FAN_ONLY', label: 'Nur Lüfter' }
];

export const COP_TEMPERATURE_OPTIONS: TeslaModeOption<TeslaCopTemperature>[] = [
  { value: 'LOW', label: '30 °C' },
  { value: 'MEDIUM', label: '35 °C' },
  { value: 'HIGH', label: '40 °C' }
];

/** Front seats with a reported heater level (missing = not reported, no button). */
export function frontSeatHeaters(climate: TeslaClimateState): TeslaClimateSeat[] {
  return seats([
    ['FRONT_LEFT', 'Fahrer', climate.seatHeaterFrontLeft],
    ['FRONT_RIGHT', 'Beifahrer', climate.seatHeaterFrontRight]
  ]);
}

/** Rear seats, unless the car says it has no rear seat heaters. */
export function rearSeatHeaters(climate: TeslaClimateState): TeslaClimateSeat[] {
  if (climate.hasRearSeatHeaters === false) {
    return [];
  }
  return seats([
    ['REAR_LEFT', 'Hinten links', climate.seatHeaterRearLeft],
    ['REAR_CENTER', 'Hinten Mitte', climate.seatHeaterRearCenter],
    ['REAR_RIGHT', 'Hinten rechts', climate.seatHeaterRearRight]
  ]);
}

/** Ventilated front seats, only when the car reports the equipment. */
export function seatCoolers(climate: TeslaClimateState): TeslaClimateSeat[] {
  if (climate.hasSeatCooling !== true) {
    return [];
  }
  return seats([
    ['FRONT_LEFT', 'Fahrer', climate.seatCoolerFrontLeft],
    ['FRONT_RIGHT', 'Beifahrer', climate.seatCoolerFrontRight]
  ]);
}

/** Tapping a seat cycles off → 1 → 2 → 3 → off. */
export function nextSeatLevel(level: number): number {
  return level >= TESLA_MAX_SEAT_LEVEL ? 0 : Math.max(0, level) + 1;
}

/** One ± step on 0.5 °C, kept inside the range the car accepts. */
export function stepTemperature(current: number, direction: 1 | -1, climate?: TeslaClimateState): number {
  const min = Math.max(TESLA_MIN_TEMP, climate?.minTemp ?? TESLA_MIN_TEMP);
  const max = Math.min(TESLA_MAX_TEMP, climate?.maxTemp ?? TESLA_MAX_TEMP);
  const stepped = Math.round((current + direction * TESLA_TEMP_STEP) * 2) / 2;
  return Math.min(max, Math.max(min, stepped));
}

export function temperatureLabel(value: number | undefined): string {
  return value === undefined ? '–' : `${value.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} °C`;
}

export function seatLevelLabel(level: number): string {
  return level <= 0 ? 'Aus' : `Stufe ${level}`;
}

/** A heater hotspot on the Model 3 top view (assets/tesla/model3-top.png rotated so the front points up). */
export interface TeslaClimateSpot {
  /** Seat, or 'WHEEL' for the steering wheel heater */
  target: TeslaSeat | 'WHEEL';
  /** Position in percent of the rotated top view (x across, y from the front) */
  x: number;
  y: number;
}

/**
 * Only definition of where a heater sits on the rotated top view; measured on the image
 * (driver on the left, front up).
 */
const CLIMATE_TOP_SPOTS: TeslaClimateSpot[] = [
  { target: 'WHEEL', x: 32, y: 41 },
  { target: 'FRONT_LEFT', x: 32, y: 50 },
  { target: 'FRONT_RIGHT', x: 67, y: 50 },
  { target: 'REAR_LEFT', x: 33, y: 66 },
  { target: 'REAR_CENTER', x: 50, y: 66 },
  { target: 'REAR_RIGHT', x: 67, y: 66 }
];

export function climateTopSpot(target: TeslaSeat | 'WHEEL'): TeslaClimateSpot | undefined {
  return CLIMATE_TOP_SPOTS.find(spot => spot.target === target);
}

/** True when the view has anything to show for this car. */
export function hasClimateControls(climate: TeslaClimateState | undefined): climate is TeslaClimateState {
  return !!climate && (climate.driverTemp !== undefined
    || frontSeatHeaters(climate).length > 0
    || climate.steeringWheelHeater !== undefined
    || climate.climateKeeperMode !== undefined
    || climate.cabinOverheatProtection !== undefined);
}

function seats(entries: [TeslaSeat, string, number | undefined][]): TeslaClimateSeat[] {
  return entries
    .filter((entry): entry is [TeslaSeat, string, number] => entry[2] !== undefined)
    .map(([seat, label, level]) => ({ seat, label, level }));
}
