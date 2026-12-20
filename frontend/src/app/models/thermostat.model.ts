/** Betriebsart eines Heizkoerperthermostats. OFF heisst: Zieltemperatur 5 Grad (das Geraet kennt kein echtes Aus). */
export type ThermostatMode = 'MANUAL' | 'FROST_PROTECTION' | 'OFF';

export interface Thermostat {
  id: number;
  name: string;
  online: boolean;
  currentTemp: number | null;
  targetTemp: number | null;
  mode: ThermostatMode;
  /** Ventil offen. */
  heating: boolean;
  batteryLow: boolean;
  /** Lokale Haushaltszeit, null wenn nie gemeldet. */
  lastUpdated: string | null;
  /**
   * Zugeordneter Raumfuehler als sensorId aus `/v1/temperatures/current`
   * (z. B. "dirigera:3"), null = kein Fuehler im Raum.
   */
  roomSensorId: string | null;
  /**
   * Raum-Solltemperatur der Raumregelung: mit Raumfuehler stellt das Backend den Sollwert des
   * Thermostats so nach, dass der Raum diesen Wert erreicht. null/fehlt = keine Raumregelung.
   */
  roomTarget?: number | null;
  /** Optional group (e.g. "Wohnzimmer"): thermostats with the same group share one tile. null/missing = no group. */
  groupName?: string | null;
}

export interface ThermostatHistoryPoint {
  time: string;
  currentTemp: number | null;
  targetTemp: number | null;
  heating: boolean;
}

export interface ThermostatHistoryResponse {
  points: ThermostatHistoryPoint[];
}

export type ThermostatRange = 'DAY' | 'WEEK';
