/** Tesla alert settings (Admin → Tesla), mirrors `TeslaAlertController`. */
export type TeslaAlertGroup = 'GENERAL' | 'DRIVING' | 'CHARGING' | 'MAINTENANCE';

export interface TeslaAlertRule {
  type: string;
  group: TeslaAlertGroup;
  label: string;
  enabled: boolean;
  thresholdUnit: string | null;
  threshold: number | null;
  thresholdMin: number | null;
  thresholdMax: number | null;
  thresholdStep: number | null;
  optionLabel: string | null;
  option: boolean | null;
  hasTime: boolean;
  time: string | null;
  maintenance: boolean;
  maintenanceByKm: boolean;
  /** ISO date `yyyy-MM-dd`. */
  lastDoneDate: string | null;
  lastDoneKm: number | null;
}

export interface TeslaAlertSettings {
  pushEnabled: boolean;
  telegramEnabled: boolean;
  /** Last odometer reading seen by the alerts, for "done today". */
  lastOdometerKm: number | null;
  rules: TeslaAlertRule[];
}

export interface TeslaAlertTestResult {
  delivered: boolean;
  problem: string | null;
}
