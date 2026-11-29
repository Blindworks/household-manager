/** Wheel positions as sent by the backend. */
export type TirePosition = 'FL' | 'FR' | 'RL' | 'RR';

/** GET /v1/tesla/vehicle/tires — pressures in bar; missing values are left out. */
export interface TeslaTires {
  configured: boolean;
  frontLeft?: number;
  frontRight?: number;
  rearLeft?: number;
  rearRight?: number;
  recommendedFront?: number;
  recommendedRear?: number;
  lowPressureBar: number;
  /** Tires below the threshold or with Tesla's own TPMS warning */
  lowTires: TirePosition[];
  /** Household time, ISO without zone */
  measuredAt?: string;
}

export interface TeslaTireHistoryPoint {
  at: string;
  frontLeft?: number;
  frontRight?: number;
  rearLeft?: number;
  rearRight?: number;
}

/** GET /v1/tesla/vehicle/tires/history?days= */
export interface TeslaTireHistory {
  days: number;
  recommendedFront?: number;
  recommendedRear?: number;
  lowPressureBar: number;
  points: TeslaTireHistoryPoint[];
}

/** GET/PUT /v1/tesla/settings/tires (ADMIN) */
export interface TeslaTireSettings {
  lowPressureBar: number;
  minLowPressureBar: number;
  maxLowPressureBar: number;
}
