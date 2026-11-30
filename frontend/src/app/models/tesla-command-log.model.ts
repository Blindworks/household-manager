/** One command sent to the Tesla (GET /api/v1/tesla/commands). */
export interface TeslaCommandLogEntry {
  id: number;
  executedAt: string;
  vin?: string;
  source: 'TESSIE' | 'FLEET' | string;
  command: string;
  label: string;
  params?: string;
  origin: 'USER' | 'FLOW' | 'TELEGRAM' | 'AGENT' | 'SERVICE' | 'SYSTEM' | string;
  originLabel: string;
  success: boolean;
  errorMessage?: string;
  durationMs?: number;
}

export interface TeslaCommandLog {
  days: number;
  total: number;
  failed: number;
  entries: TeslaCommandLogEntry[];
}

export interface TeslaCommandLogSettings {
  retentionDays: number;
  minRetentionDays: number;
  maxRetentionDays: number;
}
