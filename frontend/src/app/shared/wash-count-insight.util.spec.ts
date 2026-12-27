import { buildDrumCleaningInsight, WASH_COUNT_ENTITY_ID } from './wash-count-insight.util';
import { EntityState } from '../models/entity-state.model';

function washCount(state: string, cleaningDue: boolean): EntityState {
  return {
    entityId: WASH_COUNT_ENTITY_ID,
    domain: 'SENSOR',
    source: 'WASHER_DRYER',
    sourceRef: 'washer_dryer',
    friendlyName: 'Waschgänge',
    displayName: 'Waschgänge',
    state,
    attributes: { cleaningDue, threshold: 30 },
    lastChanged: '2026-12-27T10:00:00',
    lastUpdated: '2026-12-27T10:00:00'
  };
}

describe('buildDrumCleaningInsight', () => {
  it('shows a tappable card once the cleaning is due', () => {
    const insight = buildDrumCleaningInsight([washCount('31', true)]);

    expect(insight?.title).toBe('Trommelreinigung fällig');
    expect(insight?.text).toContain('31 Waschgänge');
    expect(insight?.tapAction).toBe('drum-cleaned');
  });

  it('shows nothing below the threshold, without a value or without the entity', () => {
    expect(buildDrumCleaningInsight([washCount('12', false)])).toBeNull();
    expect(buildDrumCleaningInsight([washCount('unavailable', true)])).toBeNull();
    expect(buildDrumCleaningInsight([])).toBeNull();
  });
});
