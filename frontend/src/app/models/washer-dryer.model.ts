/** Thresholds of the washer/dryer detection (Admin → Waschmaschine/Trockner). */
export interface WasherDryerSettings {
  enabled: boolean;
  powerEntityId: string;
  startWatts: number;
  dryerWatts: number;
  offWatts: number;
  offMinutes: number;
  classifyMinutes: number;
}

/** Mode of the shared plug, same values as the state of `sensor.washer_dryer`. */
export type WasherDryerMode = 'off' | 'starting' | 'washer' | 'dryer';

export interface WasherDryerStatus {
  mode: WasherDryerMode;
  runningSince: string | null;
  lastFinished: 'washer' | 'dryer' | null;
  lastFinishedAt: string | null;
}

/** Wash counter with the drum cleaning reminder. */
export interface WashCount {
  washesSinceCleaning: number;
  totalWashes: number;
  /** Washes after which the drum cleaning is due. */
  threshold: number;
  pushEnabled: boolean;
  lastCleanedAt: string | null;
}

/** Without `washesSinceCleaning` the backend keeps its current count. */
export interface WashCountUpdate {
  threshold: number;
  pushEnabled: boolean;
  washesSinceCleaning?: number;
}
