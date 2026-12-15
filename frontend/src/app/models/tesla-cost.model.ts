export type TeslaCostKind = 'HOME' | 'SUPERCHARGER' | 'OTHER';

export interface TeslaCostBucket {
  kind: TeslaCostKind;
  sessions: number;
  energyAddedKwh: number;
  gridKwh: number;
  cost?: number;
  priceMissing: boolean;
}

/** GET /v1/tesla/cost-forecast — costs in €, unknown values are left out. */
export interface TeslaCostForecast {
  days: number;
  basisDays: number;
  dataSince?: string;
  sessions: number;
  energyAddedKwh: number;
  gridKwh: number;
  cost: number;
  priceMissing: boolean;
  perMonth?: number;
  perYear?: number;
  perFiveYears?: number;
  distanceKm: number;
  costPer100Km?: number;
  homePricePerKwh?: number;
  homePriceSource?: 'SETTING' | 'UTILITY';
  superchargerPricePerKwh?: number;
  otherPricePerKwh?: number;
  acLossPercent: number;
  dcLossPercent: number;
  buckets: TeslaCostBucket[];
}

/** GET/PUT /v1/tesla/settings/cost (ADMIN) */
export interface TeslaCostSettings {
  homePricePerKwh?: number;
  superchargerPricePerKwh?: number;
  otherPricePerKwh?: number;
  acLossPercent: number;
  dcLossPercent: number;
  fuelPricePerLiter?: number;
  fuelConsumptionLPer100Km?: number;
  minPrice: number;
  maxPrice: number;
  minLossPercent: number;
  maxLossPercent: number;
  minFuelPrice: number;
  maxFuelPrice: number;
  minFuelConsumption: number;
  maxFuelConsumption: number;
}

export interface TeslaCostSettingsRequest {
  homePricePerKwh: number | null;
  superchargerPricePerKwh: number | null;
  otherPricePerKwh: number | null;
  acLossPercent: number | null;
  dcLossPercent: number | null;
  fuelPricePerLiter: number | null;
  fuelConsumptionLPer100Km: number | null;
}

export type TeslaChargingCostGroup = 'WEEK' | 'MONTH' | 'YEAR';

export interface TeslaChargingCostSum {
  sessions: number;
  energyAddedKwh: number;
  gridKwh: number;
  cost: number;
  priceMissing: boolean;
  distanceKm: number;
  combustionCost?: number;
  savings?: number;
  pricePerKwh?: number;
  costPer100Km?: number;
}

export interface TeslaChargingCostPeriod {
  start: string;
  sum: TeslaChargingCostSum;
}

export interface TeslaChargingCostPlace {
  key: string;
  /** Charging favorite (/charging) the sessions happened at. */
  stationId?: string;
  /** Saved Tesla place, only without a charging favorite. */
  placeId?: number;
  name: string;
  kind: TeslaCostKind;
  chargerPowerKw?: number;
  sessions: number;
  gridKwh: number;
  cost?: number;
  priceMissing: boolean;
  pricePerKwh?: number;
  sharePercent: number;
}

/** GET /v1/tesla/charging-costs — costs in €, periods oldest first, places by grid energy. */
export interface TeslaChargingCosts {
  group: TeslaChargingCostGroup;
  from: string;
  dataSince?: string;
  fuelPricePerLiter?: number;
  fuelConsumptionLPer100Km?: number;
  acLossPercent: number;
  dcLossPercent: number;
  total: TeslaChargingCostSum;
  periods: TeslaChargingCostPeriod[];
  places: TeslaChargingCostPlace[];
}
