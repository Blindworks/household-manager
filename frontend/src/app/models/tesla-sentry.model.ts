/** GET /v1/tesla/sentry — recorded sentry mode periods (own history, never a Tesla request). */
export interface TeslaSentryHistory {
  days: number;
  count: number;
  totalMinutes: number;
  homeMinutes: number;
  awayMinutes: number;
  totalBatteryUsed: number;
  /** The sentry period still running; missing while sentry mode is off or unknown */
  current?: TeslaSentrySession;
  sessions: TeslaSentrySession[];
}

export interface TeslaSentrySession {
  /** Missing for the running period */
  id?: number;
  ongoing: boolean;
  startedAt: string;
  /** First observation without sentry mode (running period: the last poll) */
  endedAt: string;
  /** Last poll with sentry mode on; the battery use covers startedAt … lastOnAt */
  lastOnAt: string;
  durationMinutes: number;
  latitude?: number;
  longitude?: number;
  atHome?: boolean;
  /** Saved place (Admin → Tesla), missing outside all places. */
  place?: string;
  startBattery?: number;
  endBattery?: number;
  batteryUsed?: number;
  rangeUsedKm?: number;
  /** Percentage points per hour over the measured window */
  usePerHour?: number;
  outsideTemp?: number;
  polls: number;
}
