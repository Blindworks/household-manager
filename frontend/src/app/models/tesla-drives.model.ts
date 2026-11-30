/**
 * GET /v1/tesla/drives?days= — drives reconstructed from polled states, newest first.
 * Times are household time (ISO without zone) and poll times: the real drive lies in between.
 */
export interface TeslaDrives {
  days: number;
  count: number;
  totalDistanceKm: number;
  drives: TeslaDrive[];
}

export interface TeslaDrive {
  id: number;
  startedAt: string;
  endedAt: string;
  startLatitude?: number;
  startLongitude?: number;
  endLatitude?: number;
  endLongitude?: number;
  startAtHome?: boolean;
  endAtHome?: boolean;
  distanceKm: number;
  odometerKm: number;
  startBattery?: number;
  endBattery?: number;
  /** Percentage points used */
  batteryUsed?: number;
  rangeUsedKm?: number;
  outsideTemp?: number;
  maxSpeedKmh?: number;
  /** false = the whole drive lay between two polls */
  observed: boolean;
  /** [lat, lon] pairs */
  route: [number, number][];
}
