import { ChargingStation } from '../models/charging.model';
import { TeslaChargingSite } from '../models/tesla.model';

/**
 * Live stall count of a Supercharger, asked from Tesla when the site is tapped on the charging
 * map. The only definition of the matching rule and the display text.
 */
export type SuperchargerAvailability =
  | { state: 'loading' }
  | { state: 'ok'; available: number | null; total: number | null; closed: boolean; fetchedAt: string }
  | { state: 'not-nearby' }
  | { state: 'error'; message: string };

/**
 * Tesla and supercharge.info place the same site a few metres apart; anything further away is
 * another site. Tesla only lists Superchargers near the car, so a far site is simply missing.
 */
export const SITE_MATCH_RADIUS_METERS = 400;

/** Nearest Tesla Supercharger within {@link SITE_MATCH_RADIUS_METERS}, else null. */
export function matchTeslaSite(
  station: Pick<ChargingStation, 'lat' | 'lon'>,
  sites: TeslaChargingSite[]
): TeslaChargingSite | null {
  let best: TeslaChargingSite | null = null;
  let bestMeters = SITE_MATCH_RADIUS_METERS;
  for (const site of sites) {
    if (site.kind !== 'SUPERCHARGER') {
      continue;
    }
    const meters = distanceMeters(station.lat, station.lon, site.latitude, site.longitude);
    if (meters <= bestMeters) {
      best = site;
      bestMeters = meters;
    }
  }
  return best;
}

/** Availability for a station from Tesla's answer. */
export function availabilityFrom(
  station: Pick<ChargingStation, 'lat' | 'lon'>,
  sites: TeslaChargingSite[],
  fetchedAt: string
): SuperchargerAvailability {
  const site = matchTeslaSite(station, sites);
  if (!site) {
    return { state: 'not-nearby' };
  }
  return { state: 'ok', available: site.availableStalls, total: site.totalStalls, closed: site.closed, fetchedAt };
}

/** "4/12 frei laut Tesla (17:42)", "geschlossen", "wird bei Tesla abgefragt …" etc. */
export function availabilityText(availability: SuperchargerAvailability): string {
  switch (availability.state) {
    case 'loading':
      return 'Belegung wird bei Tesla abgefragt …';
    case 'not-nearby':
      return 'Tesla kennt die Belegung nur für Supercharger in der Nähe des Autos';
    case 'error':
      return `Belegung nicht abrufbar: ${availability.message}`;
    case 'ok': {
      const time = formatTime(availability.fetchedAt);
      const suffix = time ? ` (Tesla, ${time})` : ' (Tesla)';
      if (availability.closed) {
        return `geschlossen${suffix}`;
      }
      if (availability.available === null) {
        return `Belegung von Tesla nicht gemeldet${suffix}`;
      }
      const total = availability.total !== null ? `/${availability.total}` : '';
      return `${availability.available}${total} frei${suffix}`;
    }
  }
}

/** Colour of the row dot once Tesla answered; unknown otherwise. */
export function availabilityTone(availability: SuperchargerAvailability | undefined): 'free' | 'busy' | 'unknown' {
  if (!availability || availability.state !== 'ok' || availability.available === null) {
    return 'unknown';
  }
  return !availability.closed && availability.available > 0 ? 'free' : 'busy';
}

function formatTime(iso: string): string {
  const date = new Date(iso);
  return Number.isNaN(date.getTime())
    ? ''
    : date.toLocaleTimeString('de-DE', { hour: '2-digit', minute: '2-digit' });
}

function distanceMeters(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => deg * Math.PI / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 6_371_000 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}
