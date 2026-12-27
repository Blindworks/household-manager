import { EntityState } from '../models/entity-state.model';
import { HubInsight } from './hub-insight.model';

/** State = washes since the last drum cleaning, written by the backend's wash counter. */
export const WASH_COUNT_ENTITY_ID = 'sensor.washer_wash_count';

/**
 * Card "Trommelreinigung fällig" once the counted washes reach the threshold. The backend
 * decides (`cleaningDue`); a missing or unavailable count yields no card. A tap confirms that
 * the cleaning program was run.
 */
export function buildDrumCleaningInsight(entities: EntityState[]): HubInsight | null {
  const entity = entities.find(e => e.entityId === WASH_COUNT_ENTITY_ID);
  if (!entity || entity.state === 'unavailable' || entity.attributes['cleaningDue'] !== true) {
    return null;
  }
  return {
    icon: 'cleaning_services',
    tone: 'tertiary',
    title: 'Trommelreinigung fällig',
    text: `${entity.state} Waschgänge seit der letzten Reinigung. Nach dem Reinigungsprogramm hier antippen.`,
    tapAction: 'drum-cleaned'
  };
}
