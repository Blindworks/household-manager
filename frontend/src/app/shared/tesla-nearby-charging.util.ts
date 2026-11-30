import { TeslaChargingSite } from '../models/tesla.model';

/** Visual tone of a site: free stalls, full, closed, or unknown (destination chargers report no stalls). */
export type TeslaChargingSiteTone = 'free' | 'full' | 'closed' | 'unknown';

export function chargingSiteTone(site: TeslaChargingSite): TeslaChargingSiteTone {
  if (site.closed) {
    return 'closed';
  }
  if (site.availableStalls === null) {
    return 'unknown';
  }
  return site.availableStalls > 0 ? 'free' : 'full';
}

/** "7 von 12 frei", "geschlossen", "Ziel-Lader" — never a guessed availability. */
export function chargingSiteAvailability(site: TeslaChargingSite): string {
  if (site.closed) {
    return 'geschlossen';
  }
  if (site.kind === 'DESTINATION') {
    return 'Ziel-Lader';
  }
  if (site.availableStalls === null) {
    return 'Belegung unbekannt';
  }
  return site.totalStalls === null
    ? `${site.availableStalls} frei`
    : `${site.availableStalls} von ${site.totalStalls} frei`;
}

/** "850 m", "4,8 km", "23 km"; empty when Tesla gave no distance. */
export function formatSiteDistance(km: number | null): string {
  if (km === null || !Number.isFinite(km)) {
    return '';
  }
  if (km < 1) {
    return `${Math.round(km * 1000)} m`;
  }
  return km < 10
    ? `${km.toLocaleString('de-DE', { minimumFractionDigits: 1, maximumFractionDigits: 1 })} km`
    : `${Math.round(km)} km`;
}

/** "Stand 18:04" from the backend's local timestamp. */
export function formatFetchedAt(fetchedAt: string): string {
  const time = fetchedAt.slice(11, 16);
  return time.length === 5 ? `Stand ${time}` : '';
}

/** Stable key of a site for tracking and the "sending" state. */
export function chargingSiteKey(site: TeslaChargingSite): string {
  return `${site.kind}:${site.latitude},${site.longitude}`;
}
