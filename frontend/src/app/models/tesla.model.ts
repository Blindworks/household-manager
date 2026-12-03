/** Fahrzeugstand aus GET /v1/tesla/vehicle (Tessie). Fehlende Werte fehlen im JSON. */
export interface TeslaVehicle {
  vin: string;
  displayName?: string;
  vehicleState?: string;
  batteryLevel?: number;
  rangeKm?: number;
  chargeLimit?: number;
  /** Tesla-Ladezustand: Charging, Complete, Disconnected, Stopped, Starting, NoPower */
  chargingState?: string;
  charging?: boolean;
  pluggedIn?: boolean;
  chargerPowerKw?: number;
  minutesToFullCharge?: number;
  scheduledChargingPending?: boolean;
  /** Haushaltszeit, ISO ohne Zone */
  scheduledChargeAt?: string;
  chargePortOpen?: boolean;
  locked?: boolean;
  /** Sentry mode on (only fresh while the car is awake) */
  sentryMode?: boolean;
  climateOn?: boolean;
  defrostOn?: boolean;
  insideTemp?: number;
  outsideTemp?: number;
  atHome?: boolean;
  /** Saved place (Admin → Tesla), missing outside all places. */
  place?: string;
  shiftState?: string;
  carType?: string;
  exteriorColor?: string;
  measuredAt?: string;
  /** Charging details; missing values are absent */
  charge?: TeslaChargeDetails;
  latitude?: number;
  longitude?: number;
  /** compass heading in degrees, 0 = north, clockwise */
  heading?: number;
  /** time of the GPS fix, household time, ISO without zone */
  positionAt?: string;
  /** start of the current parking period; missing while driving */
  parkedSince?: string;
  /** true: already parked at the first poll after a backend restart, the real start is earlier */
  parkedSinceMinimum?: boolean;
  /** Doors, frunk, trunk and windows; missing when the car sent none */
  openings?: TeslaOpenings;
  /** Climate settings; missing on Tessie answers without climate_state */
  climate?: TeslaClimateState;
}

export type TeslaKeeperMode = 'OFF' | 'ON' | 'DOG' | 'CAMP';
export type TeslaOverheatProtection = 'OFF' | 'ON' | 'FAN_ONLY';
export type TeslaCopTemperature = 'LOW' | 'MEDIUM' | 'HIGH';
export type TeslaSeat = 'FRONT_LEFT' | 'FRONT_RIGHT' | 'REAR_LEFT' | 'REAR_CENTER' | 'REAR_RIGHT';

/** Climate settings of the car (GET /v1/tesla/vehicle → vehicle.climate). Missing = unknown or not equipped. */
export interface TeslaClimateState {
  driverTemp?: number;
  passengerTemp?: number;
  minTemp?: number;
  maxTemp?: number;
  /** 0 (off) to 3 */
  seatHeaterFrontLeft?: number;
  seatHeaterFrontRight?: number;
  seatHeaterRearLeft?: number;
  seatHeaterRearCenter?: number;
  seatHeaterRearRight?: number;
  /** 0 (off) to 3, ventilated seats only */
  seatCoolerFrontLeft?: number;
  seatCoolerFrontRight?: number;
  steeringWheelHeater?: boolean;
  climateKeeperMode?: TeslaKeeperMode;
  cabinOverheatProtection?: TeslaOverheatProtection;
  copTemperature?: TeslaCopTemperature;
  bioweaponMode?: boolean;
  hasRearSeatHeaters?: boolean;
  hasSeatCooling?: boolean;
}

export type TeslaClimateAction =
  | 'SET_TEMPERATURE' | 'SEAT_HEATER' | 'SEAT_COOLER' | 'STEERING_WHEEL_HEATER'
  | 'CLIMATE_KEEPER' | 'CABIN_OVERHEAT_PROTECTION' | 'COP_TEMPERATURE' | 'BIOWEAPON_MODE';

/** Body of POST /v1/tesla/vehicle/climate; which fields matter depends on the action. */
export interface TeslaClimateCommand {
  action: TeslaClimateAction;
  seat?: TeslaSeat;
  level?: number;
  driverTemp?: number;
  passengerTemp?: number;
  on?: boolean;
  mode?: TeslaKeeperMode | TeslaOverheatProtection | TeslaCopTemperature;
}

/** Charging details from the car (A, V, kWh, km); minutes are after midnight in car time. */
export interface TeslaChargeDetails {
  chargeCurrentRequest?: number;
  chargeCurrentRequestMax?: number;
  chargerVoltage?: number;
  chargerActualCurrent?: number;
  chargerPhases?: number;
  energyAddedKwh?: number;
  rangeAddedKm?: number;
  fastChargerPresent?: boolean;
  chargeLimitMin?: number;
  chargeLimitMax?: number;
  /** Off, StartAt or DepartBy */
  scheduledChargingMode?: string;
  scheduledChargingMinutes?: number;
}

/** true = open (a vented window counts as open); a missing value is unknown, never "closed". */
export interface TeslaOpenings {
  driverFrontDoor?: boolean;
  driverRearDoor?: boolean;
  passengerFrontDoor?: boolean;
  passengerRearDoor?: boolean;
  frunk?: boolean;
  trunk?: boolean;
  driverFrontWindow?: boolean;
  driverRearWindow?: boolean;
  passengerFrontWindow?: boolean;
  passengerRearWindow?: boolean;
}

export interface TeslaStatus {
  configured: boolean;
  vehicle?: TeslaVehicle;
  polledAt?: string;
  error?: string;
  /** Schlüssel des Fahrzeugbilds (GET /v1/tesla/vehicle/image); fehlt ohne Bild */
  imageVersion?: string;
  /** Key of the side view (GET /v1/tesla/vehicle/image?view=side); missing without one */
  sideImageVersion?: string;
  /** true when the last read found the car asleep (offers the wake-up button) */
  asleep?: boolean;
}

export type TeslaCommand =
  | 'LOCK' | 'UNLOCK'
  | 'OPEN_CHARGE_PORT' | 'CLOSE_CHARGE_PORT'
  | 'START_CLIMATE' | 'STOP_CLIMATE'
  | 'START_DEFROST' | 'STOP_DEFROST'
  | 'START_CHARGING' | 'STOP_CHARGING'
  | 'SET_CHARGE_LIMIT' | 'SET_CHARGING_AMPS'
  | 'SET_SCHEDULED_CHARGING' | 'CANCEL_SCHEDULED_CHARGING'
  | 'ENABLE_SENTRY' | 'DISABLE_SENTRY'
  | 'OPEN_FRUNK' | 'TOGGLE_TRUNK'
  | 'VENT_WINDOWS' | 'CLOSE_WINDOWS';

/** Where the car data comes from: Tessie or Tesla's Fleet API directly. */
export type TeslaSource = 'TESSIE' | 'FLEET';

export interface TeslaSettings {
  source: TeslaSource;
  tokenConfigured: boolean;
  vin: string | null;
  pollIntervalMinutes: number;
  minPollIntervalMinutes: number;
  maxPollIntervalMinutes: number;
  /** eigene Bildadresse, null = Bild aus Teslas Konfigurator */
  imageUrl: string | null;
  /** faster interval while the last read showed the car driving */
  drivingPollIntervalMinutes: number;
  /** faster interval while the last read showed the car charging */
  chargingPollIntervalMinutes: number;
}

export interface TeslaSettingsUpdate {
  /** undefined/null = unverändert */
  source?: TeslaSource | null;
  /** undefined/null = unverändert, '' = entfernen */
  apiToken?: string | null;
  vin: string | null;
  pollIntervalMinutes: number;
  drivingPollIntervalMinutes?: number | null;
  chargingPollIntervalMinutes?: number | null;
  /** null/'' = Bild aus Teslas Konfigurator */
  imageUrl: string | null;
}

export interface TessieVehicle {
  vin: string;
  displayName: string | null;
}

export type TeslaFleetRegion = 'EU' | 'NA';

/** State of the direct Tesla connection (GET /v1/tesla/settings/fleet). Secrets are never sent. */
export interface TeslaFleetStatus {
  clientId: string | null;
  clientSecretConfigured: boolean;
  region: TeslaFleetRegion;
  appDomain: string | null;
  telemetryHostname: string | null;
  telemetryPort: number;
  redirectUri: string | null;
  publicKeyUrl: string | null;
  pairingUrl: string | null;
  keyMaterialReady: boolean;
  keyMaterialError: string | null;
  registeredDomain: string | null;
  registeredAt: string | null;
  connected: boolean;
  telemetryCertHost: string | null;
  telemetryVin: string | null;
  telemetryTarget: string | null;
  telemetryExpiresAt: string | null;
  telemetryRestartHint: boolean;
  lastTelemetryAt: string | null;
}

export interface TeslaFleetSettingsUpdate {
  clientId: string | null;
  /** null/'' = unverändert */
  clientSecret: string | null;
  region: TeslaFleetRegion;
  appDomain: string | null;
  telemetryHostname: string | null;
  telemetryPort: number | null;
}

export type TeslaFleetBillingCategory = 'DATA' | 'COMMAND' | 'WAKE';

/** Billed Fleet API requests of the current month (GET /v1/tesla/settings/fleet/usage), amounts in USD. */
export interface TeslaFleetUsage {
  month: string;
  items: {
    category: TeslaFleetBillingCategory;
    label: string;
    count: number;
    pricePerRequestUsd: number;
    costUsd: number;
  }[];
  totalUsd: number;
  monthlyCreditUsd: number;
  /** null in the first hours of a month */
  projectedUsd: number | null;
  readsPerMonth: number;
  pollingEstimateUsd: number;
  previousMonth: string;
  previousTotalUsd: number;
}

/** Saved place offered as navigation destination (GET /v1/tesla/navigation/places). */
export interface TeslaDestinationPlace {
  id: number;
  name: string;
}

/** One address suggestion while typing a destination (GET /v1/tesla/navigation/search). */
export interface TeslaAddressSuggestion {
  label: string;
  latitude: number;
  longitude: number;
}

/** Destination to send to the car: a free-text address, the id of a saved place or coordinates. */
export type TeslaNavigationRequest =
  | { address: string }
  | { placeId: number }
  | { latitude: number; longitude: number; name: string };

/** One charging site near the car as Tesla reports it; stall counts only for Superchargers. */
export interface TeslaChargingSite {
  kind: 'SUPERCHARGER' | 'DESTINATION';
  name: string;
  latitude: number;
  longitude: number;
  distanceKm: number | null;
  availableStalls: number | null;
  totalStalls: number | null;
  closed: boolean;
}

/** Charging sites near the car, nearest first; {@code cached} when a request under a minute ago was reused. */
export interface TeslaNearbyCharging {
  fetchedAt: string;
  cached: boolean;
  sites: TeslaChargingSite[];
}
