import { Thermostat } from '../models/thermostat.model';
import { buildHeatingItems, groupTargetsDiffer, groupTile } from './thermostat-group.util';

function thermostat(id: number, overrides: Partial<Thermostat> = {}): Thermostat {
  return {
    id, name: `T${id}`, online: true, currentTemp: 20, targetTemp: 21, mode: 'MANUAL',
    heating: false, batteryLow: false, lastUpdated: '2026-12-20T09:00:00', roomSensorId: null,
    ...overrides
  };
}

describe('thermostat-group.util', () => {
  it('fasst gleiche Gruppen an der Stelle des ersten Mitglieds zusammen', () => {
    const items = buildHeatingItems([
      thermostat(1, { groupName: 'Wohnzimmer' }),
      thermostat(2),
      thermostat(3, { groupName: ' Wohnzimmer ' }),
      thermostat(4, { groupName: '' })
    ]);
    expect(items.map(item => item.kind === 'group' ? item.group.name : item.thermostat.id))
      .toEqual(['Wohnzimmer', 2, 4]);
    const group = items[0].kind === 'group' ? items[0].group : null;
    expect(group?.members.map(m => m.id)).toEqual([1, 3]);
    expect(group?.tile.id).toBeLessThan(0);
  });

  it('rechnet den gemeinsamen Zustand nur aus erreichbaren Mitgliedern', () => {
    const tile = groupTile('Wohnzimmer', [
      thermostat(1, { currentTemp: 18, targetTemp: 21, heating: true }),
      thermostat(2, { currentTemp: 19, targetTemp: 21 }),
      thermostat(3, { online: false, currentTemp: 30, targetTemp: 5, mode: 'OFF', batteryLow: true })
    ], -1);
    expect(tile.online).toBeTrue();
    expect(tile.currentTemp).toBe(18.5);
    expect(tile.targetTemp).toBe(21);
    expect(tile.mode).toBe('MANUAL');
    expect(tile.heating).toBeTrue();
    expect(tile.batteryLow).toBeTrue();
  });

  it('ist ohne erreichbares Mitglied offline ohne Werte', () => {
    const tile = groupTile('X', [thermostat(1, { online: false })], -1);
    expect(tile.online).toBeFalse();
    expect(tile.currentTemp).toBeNull();
    expect(tile.targetTemp).toBeNull();
  });

  it('nutzt das Raum-Soll eines geregelten Mitglieds als Sollwert', () => {
    const tile = groupTile('X', [
      thermostat(1, { roomSensorId: 'dirigera:3', roomTarget: 21, targetTemp: 25 }),
      thermostat(2, { targetTemp: 21 })
    ], -1);
    expect(tile.targetTemp).toBe(21);
    expect(tile.roomSensorId).toBe('dirigera:3');
    expect(groupTargetsDiffer([
      thermostat(1, { roomSensorId: 'dirigera:3', roomTarget: 21, targetTemp: 25 }),
      thermostat(2, { targetTemp: 21 })
    ])).toBeFalse();
    expect(groupTargetsDiffer([thermostat(1), thermostat(2, { targetTemp: 19 })])).toBeTrue();
  });
});
