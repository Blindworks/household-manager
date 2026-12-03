import { TeslaChargingSite } from '../models/tesla.model';
import { availabilityFrom, availabilityText, availabilityTone, matchTeslaSite } from './supercharger-availability.util';

describe('supercharger-availability.util', () => {
  const site = (overrides: Partial<TeslaChargingSite>): TeslaChargingSite => ({
    kind: 'SUPERCHARGER', name: 'SC', latitude: 50, longitude: 8, distanceKm: 1,
    availableStalls: 3, totalStalls: 8, closed: false, ...overrides
  });

  it('matches the nearest Supercharger within the radius', () => {
    const near = site({ name: 'near', latitude: 50.001 });
    const nearer = site({ name: 'nearer', latitude: 50.0005 });
    expect(matchTeslaSite({ lat: 50, lon: 8 }, [near, nearer])?.name).toBe('nearer');
  });

  it('ignores destination chargers and sites further than the radius', () => {
    const far = site({ latitude: 50.01 });
    const destination = site({ kind: 'DESTINATION' });
    expect(matchTeslaSite({ lat: 50, lon: 8 }, [far, destination])).toBeNull();
  });

  it('reports a site Tesla did not list as not nearby', () => {
    expect(availabilityFrom({ lat: 50, lon: 8 }, [], '2026-09-19T12:00:00').state).toBe('not-nearby');
  });

  it('formats counts, closed sites and missing counts', () => {
    const base = { state: 'ok' as const, fetchedAt: '2026-09-19T12:00:00', closed: false };
    expect(availabilityText({ ...base, available: 3, total: 8 })).toBe('3/8 frei (Tesla, 12:00)');
    expect(availabilityText({ ...base, available: 3, total: 8, closed: true })).toBe('geschlossen (Tesla, 12:00)');
    expect(availabilityText({ ...base, available: null, total: null })).toContain('nicht gemeldet');
  });

  it('colours only known counts', () => {
    const base = { state: 'ok' as const, fetchedAt: '', closed: false, total: 8 };
    expect(availabilityTone({ ...base, available: 2 })).toBe('free');
    expect(availabilityTone({ ...base, available: 0 })).toBe('busy');
    expect(availabilityTone({ state: 'loading' })).toBe('unknown');
    expect(availabilityTone(undefined)).toBe('unknown');
  });
});
