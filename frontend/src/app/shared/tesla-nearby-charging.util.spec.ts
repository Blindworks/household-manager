import { TeslaChargingSite } from '../models/tesla.model';
import {
  chargingSiteAvailability,
  chargingSiteTone,
  formatFetchedAt,
  formatSiteDistance
} from './tesla-nearby-charging.util';

function site(overrides: Partial<TeslaChargingSite> = {}): TeslaChargingSite {
  return {
    kind: 'SUPERCHARGER', name: 'SC', latitude: 50, longitude: 8, distanceKm: 4.8,
    availableStalls: 7, totalStalls: 12, closed: false, ...overrides
  };
}

describe('tesla-nearby-charging.util', () => {
  it('derives the tone from closed state and free stalls', () => {
    expect(chargingSiteTone(site())).toBe('free');
    expect(chargingSiteTone(site({ availableStalls: 0 }))).toBe('full');
    expect(chargingSiteTone(site({ closed: true }))).toBe('closed');
    expect(chargingSiteTone(site({ kind: 'DESTINATION', availableStalls: null, totalStalls: null }))).toBe('unknown');
  });

  it('describes availability without guessing', () => {
    expect(chargingSiteAvailability(site())).toBe('7 von 12 frei');
    expect(chargingSiteAvailability(site({ totalStalls: null }))).toBe('7 frei');
    expect(chargingSiteAvailability(site({ availableStalls: null }))).toBe('Belegung unbekannt');
    expect(chargingSiteAvailability(site({ closed: true }))).toBe('geschlossen');
    expect(chargingSiteAvailability(site({ kind: 'DESTINATION', availableStalls: null }))).toBe('Ziel-Lader');
  });

  it('formats distances in m and km', () => {
    expect(formatSiteDistance(0.85)).toBe('850 m');
    expect(formatSiteDistance(4.8)).toBe('4,8 km');
    expect(formatSiteDistance(23.4)).toBe('23 km');
    expect(formatSiteDistance(null)).toBe('');
  });

  it('formats the fetch time', () => {
    expect(formatFetchedAt('2026-11-30T18:04:12')).toBe('Stand 18:04');
    expect(formatFetchedAt('')).toBe('');
  });
});
