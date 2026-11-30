import { TeslaIdle } from '../models/tesla-idles.model';
import { formatBatteryLost, idleFacts, idleMeasuredNote, idlePlaceLabel, idleSocLabel, idleTimeLabel } from './tesla-idles.util';

const idle: TeslaIdle = {
  id: 1, ongoing: false, startedAt: '2026-11-30T08:00:00', endedAt: '2026-11-30T17:30:00',
  measuredUntil: '2026-11-30T12:15:00', durationMinutes: 570, atHome: false, startBattery: 70, endBattery: 68,
  batteryLost: 2, rangeLostKm: 9.6, lossPerDay: 11.3, asleepPercent: 45, pluggedIn: false, sentryUsed: false,
  climateUsed: true, polls: 18
};

describe('tesla-idles.util', () => {
  it('formats loss, times, place and SOC', () => {
    expect(formatBatteryLost(2)).toBe('−2 %');
    expect(formatBatteryLost(0)).toBe('0 %');
    expect(formatBatteryLost(undefined)).toBe('–');
    expect(idleTimeLabel(idle)).toBe('08:00–17:30');
    expect(idleTimeLabel({ ...idle, ongoing: true })).toBe('seit 08:00');
    expect(idlePlaceLabel(idle)).toBe('Unterwegs');
    expect(idlePlaceLabel({ ...idle, atHome: true, pluggedIn: true })).toBe('Zuhause · am Kabel');
    expect(idlePlaceLabel({ ...idle, place: 'Arbeit' })).toContain('Arbeit');
    expect(idleSocLabel(idle)).toBe('70 % → 68 %');
    expect(idleSocLabel({ ...idle, endBattery: undefined })).toBeNull();
  });

  it('lists the known facts only', () => {
    expect(idleFacts(idle)).toEqual(['9 h 30 min', '−10 km', '11,3 %/Tag', '45 % geschlafen', 'Klima an']);
    expect(idleFacts({ ...idle, rangeLostKm: undefined, lossPerDay: undefined, climateUsed: false }))
      .toEqual(['9 h 30 min', '45 % geschlafen']);
  });

  it('names the end of the measured window only when the car slept at the end', () => {
    expect(idleMeasuredNote(idle)).toBe('Verlust gemessen bis 12:15');
    expect(idleMeasuredNote({ ...idle, measuredUntil: idle.endedAt })).toBeNull();
  });
});
