/** GET /v1/tesla/consumption — unknown values are left out. */
export interface TeslaConsumption {
  days: number;
  group: ConsumptionGroup;
  /** RATED_RANGE or BATTERY, missing without capacity */
  energyBasis?: 'RATED_RANGE' | 'BATTERY';
  capacityKwh?: number;
  capacitySource?: 'ESTIMATED' | 'ORIGINAL';
  drives: number;
  drivesUsed: number;
  distanceKm: number;
  energyKwh?: number;
  whPerKm?: number;
  periods: TeslaConsumptionPeriod[];
  temperatures: TeslaConsumptionBand[];
}

export type ConsumptionGroup = 'DAY' | 'WEEK' | 'MONTH';

export interface TeslaConsumptionPeriod {
  /** ISO date, first day of the period */
  start: string;
  drives: number;
  distanceKm: number;
  energyKwh?: number;
  whPerKm?: number;
  outsideTemp?: number;
}

export interface TeslaConsumptionBand {
  fromC: number;
  toC: number;
  drives: number;
  distanceKm: number;
  whPerKm?: number;
}
