import { TeslaWeather, TeslaWeatherHour } from '../models/tesla-weather.model';

/** Only formatting of the weather at the car (Bright Sky icons and conditions, German texts). */

const ICONS: Record<string, string> = {
  'clear-day': 'clear_day',
  'clear-night': 'clear_night',
  'partly-cloudy-day': 'partly_cloudy_day',
  'partly-cloudy-night': 'partly_cloudy_night',
  cloudy: 'cloud',
  fog: 'foggy',
  wind: 'air',
  rain: 'rainy',
  sleet: 'weather_mix',
  snow: 'weather_snowy',
  hail: 'weather_hail',
  thunderstorm: 'thunderstorm'
};

const ICON_LABELS: Record<string, string> = {
  'clear-day': 'Klar',
  'clear-night': 'Klar',
  'partly-cloudy-day': 'Teils bewölkt',
  'partly-cloudy-night': 'Teils bewölkt',
  cloudy: 'Bewölkt',
  fog: 'Nebel',
  wind: 'Windig',
  rain: 'Regen',
  sleet: 'Schneeregen',
  snow: 'Schnee',
  hail: 'Hagel',
  thunderstorm: 'Gewitter'
};

/** Material Symbol for a Bright Sky icon; unknown or missing ⇒ a plain cloud. */
export function weatherSymbol(icon: string | undefined): string {
  return (icon && ICONS[icon]) || 'cloud';
}

/** "Teils bewölkt", "Regen" …; empty when unknown. */
export function weatherLabel(icon: string | undefined): string {
  return (icon && ICON_LABELS[icon]) || '';
}

/** "3,4 °C", "–" when unknown. */
export function formatTemperature(value: number | undefined): string {
  return value === undefined || value === null ? '–' : `${value.toLocaleString('de-DE', { maximumFractionDigits: 1 })} °C`;
}

/** "3°" for the compact hour strip. */
export function formatShortTemperature(value: number | undefined): string {
  return value === undefined || value === null ? '–' : `${Math.round(value)}°`;
}

/** "0,6 mm", empty for none. */
export function formatPrecipitation(value: number | undefined): string {
  return value ? `${value.toLocaleString('de-DE', { maximumFractionDigits: 1 })} mm` : '';
}

function time(iso: string): string {
  return iso.substring(11, 16);
}

/** "06:00" */
export function hourLabel(hour: TeslaWeatherHour): string {
  return time(hour.time);
}

/** "Heute", "Morgen" or "Mi., 02.12." relative to the given today (yyyy-MM-dd). */
export function dayLabel(date: string, today: string): string {
  if (date === today) {
    return 'Heute';
  }
  const d = new Date(`${date}T12:00:00`);
  const t = new Date(`${today}T12:00:00`);
  if (Math.round((d.getTime() - t.getTime()) / 86_400_000) === 1) {
    return 'Morgen';
  }
  return d.toLocaleDateString('de-DE', { weekday: 'short', day: '2-digit', month: '2-digit' });
}

/** Every third hour of the strip, starting with the current one. */
export function hourStrip(hours: TeslaWeatherHour[]): TeslaWeatherHour[] {
  return hours.filter((_, index) => index % 3 === 0);
}

/** "Station FRANKFURT/M-FLUGHAFEN · 16,5 km entfernt", empty without station. */
export function stationLabel(weather: TeslaWeather): string {
  if (!weather.stationName) {
    return '';
  }
  const distance = weather.stationDistanceKm !== undefined
    ? ` · ${weather.stationDistanceKm.toLocaleString('de-DE', { maximumFractionDigits: 1 })} km entfernt`
    : '';
  return `Station ${weather.stationName}${distance}`;
}

/** Frost hint: "Frostgefahr am Auto (Schwelle 3 °C)" or "Frost ab ca. 04:00" within 12 h; null otherwise. */
export function frostLabel(weather: TeslaWeather): string | null {
  const threshold = `Schwelle ${formatTemperature(weather.frostThresholdC)}`;
  if (weather.frost) {
    return `Frostgefahr am Auto (${threshold})`;
  }
  if (weather.frostExpectedAt) {
    return `Frost ab ca. ${time(weather.frostExpectedAt)} Uhr erwartet (${threshold})`;
  }
  return null;
}

/** Rain hint: "Es regnet am Auto" or "Regen ab ca. 09:00 Uhr"; null otherwise. */
export function rainLabel(weather: TeslaWeather): string | null {
  if (weather.rain) {
    return 'Es regnet am Auto';
  }
  if (weather.rainExpectedAt) {
    return `Regen ab ca. ${time(weather.rainExpectedAt)} Uhr erwartet`;
  }
  return null;
}

/** "Stand 06:12" for a stale read, else null. */
export function staleLabel(weather: TeslaWeather): string | null {
  return weather.stale && weather.fetchedAt ? `Stand ${time(weather.fetchedAt)}` : null;
}
