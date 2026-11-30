/**
 * GET /v1/tesla/charges?days= — charging sessions reconstructed from polled states, newest first.
 * Times are household time (ISO without zone) and poll times.
 */
export interface TeslaCharges {
  days: number;
  count: number;
  totalEnergyKwh: number;
  charges: TeslaCharge[];
}

export interface TeslaCharge {
  id: number;
  startedAt: string;
  endedAt: string;
  durationMinutes: number;
  latitude?: number;
  longitude?: number;
  atHome?: boolean;
  /** Saved place (Admin → Tesla), missing outside all places. */
  place?: string;
  startBattery?: number;
  endBattery?: number;
  /** Percentage points added */
  batteryAdded?: number;
  startRangeKm?: number;
  endRangeKm?: number;
  chargeLimit?: number;
  energyAddedKwh?: number;
  rangeAddedKm?: number;
  maxPowerKw?: number;
  /** DC fast charger; missing when the car never reported it */
  fastCharger?: boolean;
  outsideTemp?: number;
  odometerKm?: number;
  kmSinceLastCharge?: number;
  polls: number;
}
