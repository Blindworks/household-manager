/** One charging session's estimate; household time, ISO without zone. */
export interface TeslaBatteryPoint {
  at: string;
  odometerKm?: number;
  capacityKwh?: number;
  maxRangeKm?: number;
}

/** GET /v1/tesla/battery — unknown values are left out. */
export interface TeslaBattery {
  sessions: number;
  samples: number;
  energyChargedKwh: number;
  capacityKwh?: number;
  originalCapacityKwh?: number;
  maxRangeKm?: number;
  originalMaxRangeKm?: number;
  healthPercent?: number;
  degradationPercent?: number;
  basis?: 'RANGE' | 'CAPACITY';
  cycles?: number;
  points: TeslaBatteryPoint[];
}

/** GET/PUT /v1/tesla/settings/battery (ADMIN) */
export interface TeslaBatterySettings {
  originalCapacityKwh?: number;
  originalMaxRangeKm?: number;
  minCapacityKwh: number;
  maxCapacityKwh: number;
  minMaxRangeKm: number;
  maxMaxRangeKm: number;
}
