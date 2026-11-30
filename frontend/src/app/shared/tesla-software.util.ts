import { TeslaSoftwareHistory, TeslaSoftwareVersion } from '../models/tesla-software.model';

/** Only formatting of the Tesla software history. */

function day(iso: string): string {
  return new Date(iso).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });
}

/** "1 Tag", "12 Tage" */
export function formatDays(days: number): string {
  return days === 1 ? '1 Tag' : `${days} Tage`;
}

/** "seit 30.11.2026", "spätestens seit 30.11.2026" (initial version), "" when unknown. */
export function softwareSinceLabel(data: TeslaSoftwareHistory): string {
  if (!data.currentSince) {
    return '';
  }
  return `${data.currentSinceRecording ? 'spätestens seit' : 'seit'} ${day(data.currentSince)}`;
}

/** German text for Tesla's update status, null when no update is pending. */
export function softwareUpdateLabel(data: TeslaSoftwareHistory): string | null {
  if (!data.updateStatus) {
    return null;
  }
  const version = data.updateVersion ? ` ${data.updateVersion}` : '';
  switch (data.updateStatus.toLowerCase()) {
    case 'available':
      return `Update${version} verfügbar`;
    case 'downloading':
    case 'downloading_wifi_wait':
      return `Update${version} wird geladen`;
    case 'scheduled':
      return `Update${version} geplant`;
    case 'installing':
      return `Update${version} wird installiert`;
    default:
      return `Update${version}: ${data.updateStatus}`;
  }
}

/** "seit 30.11.2026 · 12 Tage", "30.10.2026 – 30.11.2026 · 31 Tage", initial: "vor Aufzeichnung – …". */
export function versionPeriodLabel(version: TeslaSoftwareVersion): string {
  const start = version.initial ? `spätestens ${day(version.seenAt)}` : day(version.seenAt);
  const span = version.until ? `${start} – ${day(version.until)}` : `seit ${start}`;
  return `${span} · ${formatDays(version.days)}`;
}
