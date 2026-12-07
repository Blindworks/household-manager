import { TeslaCharge } from '../models/tesla-charges.model';
import { chargeFacts, chargePlaceLabel, chargeSocLabel, chargeTimeLabel, formatDuration, formatKwh } from './tesla-charges.util';

const charge: TeslaCharge = {
  id: 1, startedAt: '2026-11-30T18:00:00', endedAt: '2026-11-30T20:05:00', durationMinutes: 125,
  atHome: true, startBattery: 42, endBattery: 80, batteryAdded: 38, energyAddedKwh: 28.4,
  rangeAddedKm: 180.2, maxPowerKw: 11, fastCharger: false, kmSinceLastCharge: 210.4, polls: 9
};

describe('tesla-charges.util', () => {
  it('formats energy, duration, times and place', () => {
    expect(formatKwh(28.4)).toBe('28,4 kWh');
    expect(formatKwh(undefined)).toBe('–');
    expect(formatDuration(45)).toBe('45 min');
    expect(formatDuration(125)).toBe('2 h 05 min');
    expect(chargeTimeLabel(charge)).toBe('18:00–20:05');
    expect(chargePlaceLabel(charge)).toBe('Zuhause · AC');
    expect(chargePlaceLabel({ ...charge, place: 'Eltern' })).toBe('Eltern · AC');
    expect(chargePlaceLabel({ ...charge, atHome: false, fastCharger: undefined })).toBe('Unterwegs');
    expect(chargePlaceLabel({ ...charge, station: 'Hauptstr. 1', stationOperator: 'Aldi', fastCharger: true }))
      .toBe('Aldi · Hauptstr. 1 · DC');
    expect(chargeSocLabel(charge)).toBe('42 % → 80 %');
    expect(chargeSocLabel({ ...charge, startBattery: undefined })).toBeNull();
  });

  it('lists the known facts only', () => {
    expect(chargeFacts(charge)).toEqual(['2 h 05 min', '+180 km', 'bis 11,0 kW', '210 km seit letzter Ladung']);
    expect(chargeFacts({ ...charge, rangeAddedKm: undefined, maxPowerKw: undefined, kmSinceLastCharge: undefined }))
      .toEqual(['2 h 05 min']);
  });
});
