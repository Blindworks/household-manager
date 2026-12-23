import { HOUSE_DEVICES } from './house/house-devices';
import { SwitchEntity } from '../models/switch.model';

/** Icon and tone of a switch card. Lamps glow warm, everything else is blue. */
export interface SwitchLook {
  /** Material Symbols name. */
  icon: string;
  lamp: boolean;
}

/** Icon the backend sends when no icon was chosen for the entity. */
const DEFAULT_ICON = 'toggle_on';

const LAMP_ENTITY_IDS: ReadonlySet<string> = new Set(
  HOUSE_DEVICES.flatMap(device => (device.kind === 'switch' && device.lamp ? [device.entityId] : []))
);

/** Name patterns of appliances; the first match wins and beats the lamp patterns. */
const APPLIANCE_ICONS: readonly (readonly [RegExp, string])[] = [
  [/kaffee|espresso/, 'coffee_maker'],
  [/k(ü|ue)hlschrank|gefrier/, 'kitchen'],
  [/sp(ü|ue)lmaschine/, 'dishwasher_gen'],
  [/waschmaschine|trockner/, 'local_laundry_service'],
  [/k(ü|ue)chenzeile/, 'countertops'],
  [/fernseher|\btv\b/, 'tv'],
  [/drucker/, 'print'],
  [/\bpc\b|computer|laptop/, 'computer'],
  [/laufband/, 'directions_run'],
  [/kamera/, 'videocam'],
  [/staubsauger/, 'vacuum'],
  [/pumpe/, 'water_pump'],
  [/klima/, 'mode_cool'],
  [/ventilator/, 'mode_fan'],
  [/router|wlan/, 'router'],
  [/lade|charger/, 'power'],
  [/tablet/, 'tablet']
];

const LAMP_ICONS: readonly (readonly [RegExp, string])[] = [
  [/stehlampe/, 'floor_lamp'],
  [/au(ss|ß)en(lampe|licht)/, 'wall_lamp'],
  [/desktop light|schreibtisch|tischlampe/, 'table_lamp'],
  [/lichterkette|lichtstreifen/, 'fluorescent'],
  [/\bstern\b/, 'star'],
  [/\bdonut\b/, 'donut_large'],
  [/lampe|leuchte|licht|\blight\b/, 'lightbulb']
];

/** Rooms: only used for switches known to be lamps, a room name alone says nothing. */
const LAMP_ROOM_ICONS: readonly (readonly [RegExp, string])[] = [
  [/treppenhaus/, 'stairs'],
  [/esszimmer/, 'table_restaurant'],
  [/schlafzimmer/, 'bed'],
  [/flur/, 'light']
];

function iconFor(name: string, rules: readonly (readonly [RegExp, string])[]): string | undefined {
  return rules.find(([pattern]) => pattern.test(name))?.[1];
}

/**
 * Only definition of how a switch looks: whether it is a lamp comes from the
 * house plan (`lamp` in house-devices.ts), otherwise from its name. An icon
 * chosen for the entity always wins over the derived one.
 */
export function switchLook(entity: SwitchEntity): SwitchLook {
  const name = entity.displayName.toLowerCase();
  const knownLamp = LAMP_ENTITY_IDS.has(entity.entityId);
  const applianceIcon = knownLamp ? undefined : iconFor(name, APPLIANCE_ICONS);
  const lampIcon = applianceIcon ? undefined : iconFor(name, LAMP_ICONS);
  const lamp = knownLamp || lampIcon !== undefined;
  const roomIcon = lamp ? iconFor(name, LAMP_ROOM_ICONS) : undefined;
  const derived = applianceIcon ?? (lampIcon === 'lightbulb' ? roomIcon : undefined) ?? lampIcon ?? roomIcon
    ?? (lamp ? 'lightbulb' : DEFAULT_ICON);
  const chosen = entity.icon && entity.icon !== DEFAULT_ICON ? entity.icon : undefined;
  return { icon: chosen ?? derived, lamp };
}
