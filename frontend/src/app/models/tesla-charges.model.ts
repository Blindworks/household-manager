/**
 * GET /v1/tesla/charges?days= — charging sessions reconstructed from polled states, newest first.
 * Times are household time (ISO without zone) and poll times.
 */
export interface TeslaCharges {
  days: number;
  count: number;
  totalEnergyKwh: number;
  /** Sum of {@link TeslaCharge.gridKwh}: energy from the grid / billed by the chargers. */
  totalGridKwh?: number;
  charges: TeslaCharge[];
  /**
   * Session running right now (id {@link CURRENT_CHARGE_ID}, endedAt = last charging poll); not in
   * {@link charges} and not in the totals. Missing when the car is not charging.
   */
  current?: TeslaCharge;
}

/** Id of the running session; its details come from GET /v1/tesla/charges/current. */
export const CURRENT_CHARGE_ID = 0;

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
  /** Charging favorite (/charging) within 150 m of the session. */
  stationId?: string;
  station?: string;
  /** Operator of that favorite (set by hand or from the charging source). */
  stationOperator?: string;
  stationAddress?: string;
  /** STATION = price of the favorite, else the kind whose price from Admin → Tesla applies. */
  priceSource?: 'STATION' | 'HOME' | 'SUPERCHARGER' | 'OTHER';
  pricePerKwh?: number;
  /**
   * Energy from the grid or billed by the charger: energy added plus the AC/DC charging loss from Admin → Tesla.
   * The car itself only reports what reached the battery ({@link energyAddedKwh}).
   */
  gridKwh?: number;
  /** Grid energy × price; missing without price. */
  cost?: number;
}

/** GET /v1/tesla/charges/{id}/station — the charging station of a session (favorites carry the price). */
export interface TeslaChargeStation {
  chargeId: number;
  found: boolean;
  stationId?: string;
  name?: string;
  operator?: string;
  address?: string;
  distanceMeters?: number;
  favorite: boolean;
  pricePerKwh?: number;
  priceNote?: string;
  kind: 'HOME' | 'SUPERCHARGER' | 'OTHER';
}

/**
 * GET /v1/tesla/charges/{id} — charging curve and derived values of one session (own history, poll times).
 * Efficiency, input energy, voltage, current and phases only for AC sessions with dense enough reads.
 */
export interface TeslaChargeDetail {
  chargeId: number;
  /** Energy added / duration, including taper and pauses */
  averagePowerKw?: number;
  /** Rated km added per hour */
  rangePerHourKm?: number;
  /** Energy taken from the charger over the covered part of the session */
  measuredInputKwh?: number;
  /** Energy reaching the battery per energy taken from the charger, in % */
  efficiencyPercent?: number;
  averageVoltage?: number;
  averageCurrent?: number;
  phases?: number;
  insideTempStart?: number;
  insideTempEnd?: number;
  outsideTempStart?: number;
  outsideTempEnd?: number;
  samples: TeslaChargeSample[];
}

export interface TeslaChargeSample {
  at: string;
  batteryLevel?: number;
  powerKw?: number;
  energyAddedKwh?: number;
  rangeKm?: number;
  voltage?: number;
  current?: number;
}
