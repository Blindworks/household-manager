import { SwitchEntity } from '../models/switch.model';
import { switchLook } from './switch-look.util';

describe('switchLook', () => {
  const look = (displayName: string, overrides: Partial<SwitchEntity> = {}) => switchLook({
    entityId: 'switch.test_x', domain: 'SWITCH', source: 'TAPO', displayName, state: 'on', available: true,
    icon: 'toggle_on', confirmRequired: false, toggleCount: 0, lastToggledAt: null, ...overrides
  });

  it('derives appliance icons from the name', () => {
    expect(look('Kaffeemaschine')).toEqual({ icon: 'coffee_maker', lamp: false });
    expect(look('PC Büro')).toEqual({ icon: 'computer', lamp: false });
    expect(look('Fernseher')).toEqual({ icon: 'tv', lamp: false });
    expect(look('Küchenzeile')).toEqual({ icon: 'countertops', lamp: false });
  });

  it('recognises lamps by name', () => {
    expect(look('Stehlampe')).toEqual({ icon: 'floor_lamp', lamp: true });
    expect(look('Aussenlampe')).toEqual({ icon: 'wall_lamp', lamp: true });
    expect(look('Desktop Light')).toEqual({ icon: 'table_lamp', lamp: true });
    expect(look('Donut')).toEqual({ icon: 'donut_large', lamp: true });
  });

  it('takes lamps from the house plan even if the name is only a room', () => {
    const entityId = 'switch.kasa_80121a1cd98950323721a763bc9f1b9f1ce0f7c0';
    expect(look('Treppenhaus', { entityId })).toEqual({ icon: 'stairs', lamp: true });
    expect(look('Treppenhaus')).toEqual({ icon: 'toggle_on', lamp: false });
  });

  it('prefers a chosen icon and keeps the default for unknown switches', () => {
    expect(look('Stehlampe', { icon: 'bolt' })).toEqual({ icon: 'bolt', lamp: true });
    expect(look('Irgendwas')).toEqual({ icon: 'toggle_on', lamp: false });
  });
});
