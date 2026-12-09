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
  /** Saved place (Admin → Tesla) at the start, missing outside all places. */
  startPlace?: string;
  endPlace?: string;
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

/**
 * GET /v1/tesla/drives/{id} — one drive with everything the own history holds: duration, energy,
 * addresses (OpenStreetMap) and the regular reads during the drive. Missing values are left out.
 */
export interface TeslaDriveDetail {
  drive: TeslaDrive;
  durationMinutes: number;
  /** Only when a poll saw the car driving */
  averageSpeedKmh?: number;
  energyKwh?: number;
  whPerKm?: number;
  energyBasis?: 'RATED_RANGE' | 'BATTERY';
  /** Distance per rated range used × 100 */
  efficiencyPercent?: number;
  startRangeKm?: number;
  endRangeKm?: number;
  insideTempStart?: number;
  insideTempEnd?: number;
  outsideTempStart?: number;
  outsideTempEnd?: number;
  climateOn?: boolean;
  startAddress?: string;
  endAddress?: string;
  samples: TeslaDriveSample[];
}

export interface TeslaDriveSample {
  at: string;
  state: string;
  speedKmh?: number;
  batteryLevel?: number;
  rangeKm?: number;
  insideTemp?: number;
  outsideTemp?: number;
}

/** GET /v1/tesla/drives/{id}/addresses; a missing field means unknown. */
export interface TeslaDriveAddresses {
  startAddress?: string;
  endAddress?: string;
}
