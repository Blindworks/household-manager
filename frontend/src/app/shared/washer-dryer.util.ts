import { EntityState } from '../models/entity-state.model';
import { WasherDryerMode } from '../models/washer-dryer.model';

/** Entity of the washer/dryer detection (backend `WasherDryerEntityReporter`). */
export const WASHER_DRYER_ENTITY_ID = 'sensor.washer_dryer';

const MODE_LABELS: Record<WasherDryerMode, string> = {
  off: 'Aus',
  starting: 'Läuft an',
  washer: 'Waschmaschine läuft',
  dryer: 'Trockner läuft'
};

export function washerDryerModeLabel(mode: string | null | undefined): string {
  return mode && mode in MODE_LABELS ? MODE_LABELS[mode as WasherDryerMode] : 'Unbekannt';
}

/**
 * Which machine the shared plug powers according to the detection: `dryer` while the dryer
 * runs or, once off, when the last finished run was the dryer; `washer` likewise; `null`
 * when the detection says nothing (missing, starting, unknown) — the caller keeps its default.
 */
export function detectedMachine(entities: EntityState[], running: boolean): 'washer' | 'dryer' | null {
  const entity = entities.find(candidate => candidate.entityId === WASHER_DRYER_ENTITY_ID);
  if (!entity) {
    return null;
  }
  const value = running ? entity.state : (entity.state === 'off' ? entity.attributes?.['lastFinished'] : entity.state);
  return value === 'washer' || value === 'dryer' ? value : null;
}
