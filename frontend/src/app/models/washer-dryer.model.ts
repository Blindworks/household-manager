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
