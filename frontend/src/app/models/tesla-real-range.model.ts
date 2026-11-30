/** GET /v1/tesla/real-range — unknown values are left out. */
export interface TeslaRealRange {
  drives: number;
  drivesUsed: number;
  distanceKm: number;
  basisKm?: number;
  efficiencyPercent?: number;
  batteryLevel?: number;
  ratedRangeKm?: number;
  realRangeKm?: number;
  ratedFullRangeKm?: number;
  realFullRangeKm?: number;
  consumptionWhPerKm?: number;
  capacityKwh?: number;
  capacitySource?: 'ESTIMATED' | 'ORIGINAL';
}
