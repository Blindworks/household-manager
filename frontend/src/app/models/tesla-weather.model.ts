/** GET /v1/tesla/weather — weather at the car's last known position (Bright Sky, DWD). Local times. */
export interface TeslaWeather {
  enabled: boolean;
  available: boolean;
  /** Why there is no data, or the last read error while older data is shown */
  message?: string;
  fetchedAt?: string;
  /** Last successful read is older than 90 minutes */
  stale?: boolean;
  latitude?: number;
  longitude?: number;
  /** Saved place the position lies in */
  place?: string;
  stationName?: string;
  stationDistanceKm?: number;
  current?: TeslaWeatherHour;
  frost?: boolean;
  rain?: boolean;
  frostExpectedAt?: string;
  rainExpectedAt?: string;
  minTemperatureNext12h?: number;
  frostThresholdC: number;
  hours: TeslaWeatherHour[];
  days: TeslaWeatherDay[];
}

export interface TeslaWeatherHour {
  time: string;
  temperature?: number;
  /** mm in the hour */
  precipitation?: number;
  precipitationProbability?: number;
  /** dry, fog, rain, sleet, snow, hail, thunderstorm */
  condition?: string;
  /** Bright Sky icon: clear-day, partly-cloudy-night, cloudy, fog, wind, rain, sleet, snow, hail, thunderstorm … */
  icon?: string;
  /** km/h */
  windSpeed?: number;
  windGust?: number;
  cloudCover?: number;
  humidity?: number;
}

export interface TeslaWeatherDay {
  date: string;
  temperatureMin?: number;
  temperatureMax?: number;
  precipitation?: number;
  icon?: string;
}

export interface TeslaWeatherSettings {
  enabled: boolean;
  frostThresholdC: number;
  minFrostThresholdC: number;
  maxFrostThresholdC: number;
}
