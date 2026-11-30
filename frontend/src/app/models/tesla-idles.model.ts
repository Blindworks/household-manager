/**
 * GET /v1/tesla/idles?days= — parking periods (phantom drain) reconstructed from polled states,
 * newest first, plus the period still running. Times are household time (ISO without zone).
 */
export interface TeslaIdles {
  days: number;
  count: number;
  totalMinutes: number;
  totalBatteryLost: number;
  totalRangeLostKm: number;
  /** The parking period still running; missing while driving/charging or unknown */
  current?: TeslaIdle;
  idles: TeslaIdle[];
}

export interface TeslaIdle {
  /** Missing for the running period */
  id?: number;
  ongoing: boolean;
  startedAt: string;
  endedAt: string;
  /** Last awake parked poll; the loss covers startedAt … measuredUntil */
  measuredUntil: string;
  durationMinutes: number;
  latitude?: number;
  longitude?: number;
  atHome?: boolean;
  /** Saved place (Admin → Tesla), missing outside all places. */
  place?: string;
  startBattery?: number;
  endBattery?: number;
  batteryLost?: number;
  startRangeKm?: number;
  endRangeKm?: number;
  rangeLostKm?: number;
  /** Percentage points per 24 h over the measured window */
  lossPerDay?: number;
  asleepPercent: number;
  pluggedIn: boolean;
  sentryUsed: boolean;
  climateUsed: boolean;
  outsideTemp?: number;
  polls: number;
}
