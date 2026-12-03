import { activeVehicleView, loadVehicleView, saveVehicleView } from './tesla-vehicle-views.util';

describe('tesla-vehicle-views.util', () => {
  afterEach(() => localStorage.removeItem('tesla.vehicleView'));

  it('keeps the chosen view while it has data', () => {
    expect(activeVehicleView('tires', ['climate', 'tires'])).toBe('tires');
  });

  it('falls back to the first view with data', () => {
    expect(activeVehicleView('climate', ['tires', 'openings'])).toBe('openings');
  });

  it('has no view without any data', () => {
    expect(activeVehicleView('climate', [])).toBeNull();
  });

  it('remembers the chosen view', () => {
    saveVehicleView('openings');
    expect(loadVehicleView()).toBe('openings');
  });

  it('starts with climate when nothing valid is stored', () => {
    localStorage.setItem('tesla.vehicleView', 'radio');
    expect(loadVehicleView()).toBe('climate');
  });
});
