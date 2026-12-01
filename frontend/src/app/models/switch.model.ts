import { TileVisibility } from './entity-state.model';

/**
 * Ein schaltbarer Eintrag: SmartDevice-Steckdose (Kasa/Tapo/Meross) oder
 * manueller Boolean-Helfer.
 */
export interface SwitchEntity {
  entityId: string;
  domain: 'SWITCH' | 'INPUT_BOOLEAN';
  source: string;
  displayName: string;
  /** "on", "off" oder "unavailable". */
  state: string;
  available: boolean;
  /** Material-Symbols-Name. */
  icon: string;
  /** Erfordert im Dashboard eine Bestätigung vor dem AUSschalten; Einschalten läuft direkt. */
  confirmRequired: boolean;
  /** Aktuelle Leistung in Watt; null/fehlend wenn keine frische Messung vorliegt. */
  powerWatts?: number | null;
  /** Rule on the dashboard switch tile; missing on older backends = AUTO. */
  tileVisibility?: TileVisibility;
  toggleCount: number;
  lastToggledAt: string | null;
}
