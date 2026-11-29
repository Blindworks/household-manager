import {
  frontSeatHeaters,
  hasClimateControls,
  nextSeatLevel,
  rearSeatHeaters,
  seatCoolers,
  stepTemperature,
  temperatureLabel
} from './tesla-climate.util';

describe('tesla-climate.util', () => {
  it('cycles seat levels off → 1 → 2 → 3 → off', () => {
    expect([0, 1, 2, 3].map(nextSeatLevel)).toEqual([1, 2, 3, 0]);
  });

  it('steps temperature in half degrees inside the car range', () => {
    expect(stepTemperature(21, 1)).toBe(21.5);
    expect(stepTemperature(15, -1)).toBe(15);
    expect(stepTemperature(27.5, 1, { maxTemp: 27.5 })).toBe(27.5);
  });

  it('shows only reported seats and hides rear seats without heaters', () => {
    expect(frontSeatHeaters({ seatHeaterFrontLeft: 2 }).map(s => s.seat)).toEqual(['FRONT_LEFT']);
    expect(rearSeatHeaters({ seatHeaterRearLeft: 0, hasRearSeatHeaters: false })).toEqual([]);
    expect(rearSeatHeaters({ seatHeaterRearLeft: 1, seatHeaterRearRight: 0 }).length).toBe(2);
  });

  it('offers seat cooling only when the car reports it', () => {
    expect(seatCoolers({ seatCoolerFrontLeft: 0 })).toEqual([]);
    expect(seatCoolers({ seatCoolerFrontLeft: 0, seatCoolerFrontRight: 1, hasSeatCooling: true }).length).toBe(2);
  });

  it('formats temperatures in German', () => {
    expect(temperatureLabel(21.5)).toBe('21,5 °C');
    expect(temperatureLabel(undefined)).toBe('–');
  });

  it('has controls only with at least one reported setting', () => {
    expect(hasClimateControls(undefined)).toBeFalse();
    expect(hasClimateControls({})).toBeFalse();
    expect(hasClimateControls({ driverTemp: 20 })).toBeTrue();
  });
});
