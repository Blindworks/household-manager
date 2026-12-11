import { buildReminderInsights } from './reminder-insight.util';
import { EntityState } from '../models/entity-state.model';

const ID = 'input_boolean.manual_tesla_lfp_erinnerung';
const NOW_MS = new Date('2026-12-12T12:00:00').getTime();

function helper(state: string): EntityState {
  return {
    entityId: ID,
    domain: 'INPUT_BOOLEAN',
    source: 'MANUAL',
    sourceRef: ID,
    friendlyName: ID,
    displayName: ID,
    state,
    attributes: {},
    lastChanged: '2026-12-12T10:00:00',
    lastUpdated: '2026-12-12T10:00:00'
  };
}

describe('buildReminderInsights', () => {
  it('shows a tappable card while the Tesla reminder helper is on', () => {
    const insights = buildReminderInsights([helper('on')], NOW_MS);

    expect(insights.length).toBe(1);
    expect(insights[0].title).toBe('Tesla auf 100 % laden');
    expect(insights[0].text).toContain('Fällig seit 10:00 Uhr.');
    expect(insights[0].dismissEntityId).toBe(ID);
  });

  it('shows nothing when the helper is off, unavailable or missing', () => {
    expect(buildReminderInsights([helper('off')], NOW_MS)).toEqual([]);
    expect(buildReminderInsights([helper('unavailable')], NOW_MS)).toEqual([]);
    expect(buildReminderInsights([], NOW_MS)).toEqual([]);
  });
});
