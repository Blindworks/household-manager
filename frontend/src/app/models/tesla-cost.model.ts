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
  buckets: TeslaCostBucket[];
}

/** GET/PUT /v1/tesla/settings/cost (ADMIN) */
export interface TeslaCostSettings {
  homePricePerKwh?: number;
  superchargerPricePerKwh?: number;
  otherPricePerKwh?: number;
  acLossPercent: number;
  minPrice: number;
  maxPrice: number;
  minLossPercent: number;
  maxLossPercent: number;
}

export interface TeslaCostSettingsRequest {
  homePricePerKwh: number | null;
  superchargerPricePerKwh: number | null;
  otherPricePerKwh: number | null;
  acLossPercent: number | null;
}
