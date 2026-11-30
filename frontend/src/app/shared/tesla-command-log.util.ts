import { TeslaCommandLogEntry } from '../models/tesla-command-log.model';

/** Day ranges offered on the command log card. */
export const COMMAND_LOG_RANGES = [7, 30, 90, 365] as const;

/** "30.11. 18:05" from a local ISO timestamp; the only time format of the command log. */
export function commandTimeLabel(executedAt: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/.exec(executedAt);
  return match ? `${match[3]}.${match[2]}. ${match[4]}:${match[5]}` : executedAt;
}

/** Command with its parameters, e.g. "Ladelimit setzen · 80 %". */
export function commandText(entry: TeslaCommandLogEntry): string {
  return entry.params ? `${entry.label} · ${entry.params}` : entry.label;
}

/** Material symbol for the origin of a command. */
export function originIcon(entry: TeslaCommandLogEntry): string {
  switch (entry.origin) {
    case 'USER': return 'person';
    case 'FLOW': return 'account_tree';
    case 'TELEGRAM': return 'send';
    case 'AGENT': return 'psychology';
    case 'SERVICE': return 'key';
    default: return 'settings';
  }
}

/** Source of the command ("Tessie" or "Tesla direkt") plus the duration, e.g. "Tessie · 2,4 s". */
export function commandMeta(entry: TeslaCommandLogEntry): string {
  const source = entry.source === 'FLEET' ? 'Tesla direkt' : entry.source === 'TESSIE' ? 'Tessie' : entry.source;
  if (entry.durationMs === undefined || entry.durationMs === null) {
    return source;
  }
  const seconds = (entry.durationMs / 1000).toLocaleString('de-DE', { maximumFractionDigits: 1 });
  return `${source} · ${seconds} s`;
}
