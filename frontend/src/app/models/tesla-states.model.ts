/**
 * GET /v1/tesla/states?hours= — state history of the car from the stored regular reads.
 * Times are household time (ISO without zone).
 */
export type TeslaVehicleStateKind = 'DRIVING' | 'CHARGING' | 'ONLINE' | 'ASLEEP' | 'OFFLINE' | 'UNKNOWN';

export interface TeslaStates {
  hours: number;
  from: string;
  to: string;
  /** A read counts for at most this long; longer stretches without a read are UNKNOWN */
  maxGapMinutes: number;
  /** Only states that occur in the window; minutes add up to the window */
  totals: TeslaStateTotal[];
  segments: TeslaStateSegment[];
  /** Key values of the reads, averaged for long windows */
  points: TeslaStatePoint[];
}

export interface TeslaStateTotal {
  kind: TeslaVehicleStateKind;
  minutes: number;
  percent: number;
}

export interface TeslaStateSegment {
  kind: TeslaVehicleStateKind;
  startedAt: string;
  endedAt: string;
  minutes: number;
  /** Number of reads inside the window that make up this piece */
  reads: number;
}

export interface TeslaStatePoint {
  at: string;
  state: TeslaVehicleStateKind;
  batteryLevel?: number;
  rangeKm?: number;
  insideTemp?: number;
  outsideTemp?: number;
  odometerKm?: number;
  chargerPowerKw?: number;
  speedKmh?: number;
}
