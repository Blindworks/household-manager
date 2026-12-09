import { EntityState } from '../models/entity-state.model';
import { HubInsight } from './hub-insight.model';
import { sinceText } from './insight-time.util';

/** A reminder helper shown in the hub while it is on. */
interface ReminderHelper {
  readonly entityId: string;
  readonly title: string;
  readonly text: string;
  readonly icon: string;
}

/**
 * Reminder helpers (manual INPUT_BOOLEAN) that flows switch on and off. While a helper is
 * `on`, the hub shows its card; a tap switches the helper off (`dismissEntityId`).
 *
 * <p>The IDs come from the helper NAME (`EntityIds.build`): only a helper named
 * "Tesla LFP Erinnerung" produces this ID. Set by flow "Tesla LFP: wöchentlich auf
 * 100 % laden erinnern" (on: Saturday check without a 100 % charge, off: battery 100 %).
 */
const REMINDER_HELPERS: ReadonlyArray<ReminderHelper> = [
  {
    entityId: 'input_boolean.manual_tesla_lfp_erinnerung',
    title: 'Tesla auf 100 % laden',
    text: 'Der LFP-Akku war diese Woche noch nicht voll.',
    icon: 'battery_charging_full'
  }
];

/** One tappable card per reminder helper that is explicitly `on`; anything else yields none. */
export function buildReminderInsights(entities: EntityState[], nowMs: number): HubInsight[] {
  return REMINDER_HELPERS
    .map(reminder => ({ reminder, entity: entities.find(e => e.entityId === reminder.entityId) }))
    .filter(({ entity }) => entity?.state === 'on')
    .map(({ reminder, entity }) => ({
      icon: reminder.icon,
      tone: 'tertiary' as const,
      title: reminder.title,
      text: `${reminder.text} ${sinceText(entity!.lastChanged, nowMs, 'Fällig', '')}`.trim(),
      dismissEntityId: reminder.entityId
    }));
}
