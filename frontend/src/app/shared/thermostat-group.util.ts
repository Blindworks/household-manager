import { Thermostat, ThermostatMode } from '../models/thermostat.model';
import { userTarget } from './thermostat-view.util';

/** Thermostats sharing one group name, shown as one tile in the heating view. */
export interface ThermostatGroup {
  name: string;
  members: Thermostat[];
  /** Combined state for the group tile (synthetic, negative id). */
  tile: Thermostat;
}

export type HeatingItem =
  | { kind: 'thermostat'; thermostat: Thermostat }
  | { kind: 'group'; group: ThermostatGroup };

/**
 * Overview of the heating view: every group once (at the position of its first member),
 * every thermostat without a group as its own tile. The only grouping rule of the view.
 */
export function buildHeatingItems(thermostats: readonly Thermostat[]): HeatingItem[] {
  const items: HeatingItem[] = [];
  const membersByGroup = new Map<string, Thermostat[]>();
  for (const thermostat of thermostats) {
    const name = groupNameOf(thermostat);
    if (name === null) {
      items.push({ kind: 'thermostat', thermostat });
      continue;
    }
    let members = membersByGroup.get(name);
    if (!members) {
      members = [];
      membersByGroup.set(name, members);
      items.push({ kind: 'group', group: { name, members, tile: null as unknown as Thermostat } });
    }
    members.push(thermostat);
  }
  let index = 0;
  for (const item of items) {
    if (item.kind === 'group') {
      index++;
      item.group.tile = groupTile(item.group.name, item.group.members, -index);
    }
  }
  return items;
}

export function groupNameOf(thermostat: Thermostat): string | null {
  const name = thermostat.groupName?.trim();
  return name ? name : null;
}

/**
 * Combined state of a group: reachable if any member is, current temperature is the mean of
 * the reachable members, target is the common target (first reachable member's when they
 * differ), mode is the common mode (MANUAL when they differ), heating if any member heats.
 * Never a guessed value: without reachable members it is offline without values.
 */
export function groupTile(name: string, members: readonly Thermostat[], id: number): Thermostat {
  const online = members.filter(member => member.online);
  const currents = online.map(member => member.currentTemp).filter((t): t is number => t !== null);
  const targets = online.map(member => userTarget(member)).filter((t): t is number => t !== null);
  const modes = new Set<ThermostatMode>(online.map(member => member.mode));
  const updated = members.map(member => member.lastUpdated).filter((t): t is string => t !== null).sort();
  return {
    id,
    name,
    online: online.length > 0,
    currentTemp: currents.length > 0 ? round1(currents.reduce((a, b) => a + b, 0) / currents.length) : null,
    targetTemp: targets.length > 0 ? targets[0] : null,
    mode: modes.size === 1 ? [...modes][0] : 'MANUAL',
    heating: online.some(member => member.heating),
    batteryLow: members.some(member => member.batteryLow),
    lastUpdated: updated.length > 0 ? updated[updated.length - 1] : null,
    roomSensorId: members.find(member => member.roomSensorId)?.roomSensorId ?? null,
    roomTarget: null,
    groupName: name
  };
}

/** True if the reachable members do not all have the same target. */
export function groupTargetsDiffer(members: readonly Thermostat[]): boolean {
  const targets = new Set(members.filter(member => member.online).map(member => userTarget(member)));
  return targets.size > 1;
}

function round1(value: number): number {
  return Math.round(value * 10) / 10;
}
