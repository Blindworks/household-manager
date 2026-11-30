/**
 * GET /v1/tesla/activity?hours= — gap-free timeline of the last hours built from the recorded
 * drives, charges and parking periods. Times are household time (ISO without zone).
 */
export type TeslaActivityKind = 'DRIVING' | 'CHARGING' | 'PARKED' | 'UNKNOWN';

export interface TeslaActivity {
  hours: number;
  from: string;
  to: string;
  /** Always all four kinds; minutes add up to the window */
  totals: TeslaActivityTotal[];
  distanceKm: number;
  energyAddedKwh: number;
  segments: TeslaActivitySegment[];
  battery: TeslaActivityBatteryPoint[];
}

export interface TeslaActivityTotal {
  kind: TeslaActivityKind;
  minutes: number;
  percent: number;
}

/** Battery, distance and energy describe the whole recorded item, also when it is clipped. */
export interface TeslaActivitySegment {
  kind: TeslaActivityKind;
  sourceId?: number;
  startedAt: string;
  endedAt: string;
  minutes: number;
  ongoing: boolean;
  startBattery?: number;
  endBattery?: number;
  distanceKm?: number;
  energyAddedKwh?: number;
  atHome?: boolean;
}

export interface TeslaActivityBatteryPoint {
  at: string;
  battery: number;
}
