import { TeslaWeather } from '../models/tesla-weather.model';
import {
  dayLabel, formatPrecipitation, formatTemperature, frostLabel, hourStrip, rainLabel, staleLabel, stationLabel,
  weatherSymbol
} from './tesla-weather.util';

function weather(partial: Partial<TeslaWeather>): TeslaWeather {
  return { enabled: true, available: true, frost: false, rain: false, hours: [], days: [], ...partial } as TeslaWeather;
}

describe('tesla-weather.util', () => {
  it('maps icons and falls back to a cloud', () => {
    expect(weatherSymbol('rain')).toBe('rainy');
    expect(weatherSymbol('unknown')).toBe('cloud');
    expect(weatherSymbol(undefined)).toBe('cloud');
  });

  it('formats temperatures and precipitation', () => {
    expect(formatTemperature(3.4)).toBe('3,4 °C');
    expect(formatTemperature(undefined)).toBe('–');
    expect(formatPrecipitation(0)).toBe('');
    expect(formatPrecipitation(0.6)).toBe('0,6 mm');
  });

  it('names today and tomorrow', () => {
    expect(dayLabel('2026-12-01', '2026-12-01')).toBe('Heute');
    expect(dayLabel('2026-12-02', '2026-12-01')).toBe('Morgen');
  });

  it('takes every third hour', () => {
    const hours = Array.from({ length: 7 }, (_, i) => ({ time: `2026-12-01T0${i}:00:00` }));
    expect(hourStrip(hours as never).map(h => h.time.substring(11, 13))).toEqual(['00', '03', '06']);
  });

  it('describes frost, expected frost and nothing', () => {
    expect(frostLabel(weather({ frost: true, frostThresholdC: 3 }))).toBe('Frostgefahr am Auto (Schwelle 3 °C)');
    expect(frostLabel(weather({ frostExpectedAt: '2026-12-01T04:00:00', frostThresholdC: 3 })))
      .toBe('Frost ab ca. 04:00 Uhr erwartet (Schwelle 3 °C)');
    expect(frostLabel(weather({}))).toBeNull();
  });

  it('describes rain', () => {
    expect(rainLabel(weather({ rain: true }))).toBe('Es regnet am Auto');
    expect(rainLabel(weather({ rainExpectedAt: '2026-12-01T09:00:00' }))).toBe('Regen ab ca. 09:00 Uhr erwartet');
    expect(rainLabel(weather({}))).toBeNull();
  });

  it('shows station and stale time only when known', () => {
    expect(stationLabel(weather({ stationName: 'FRANKFURT', stationDistanceKm: 16.5 })))
      .toBe('Station FRANKFURT · 16,5 km entfernt');
    expect(stationLabel(weather({}))).toBe('');
    expect(staleLabel(weather({ stale: true, fetchedAt: '2026-12-01T06:12:00' }))).toBe('Stand 06:12');
    expect(staleLabel(weather({ stale: false, fetchedAt: '2026-12-01T06:12:00' }))).toBeNull();
  });
});
