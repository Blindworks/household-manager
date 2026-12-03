/** The views of the combined vehicle card on /tesla (all on the same top view of the car). */
export type TeslaVehicleView = 'climate' | 'openings' | 'tires';

export interface TeslaVehicleViewTab {
  view: TeslaVehicleView;
  label: string;
  icon: string;
}

/** Order of the tabs in the card header. */
export const TESLA_VEHICLE_VIEW_TABS: readonly TeslaVehicleViewTab[] = [
  { view: 'climate', label: 'Klima', icon: 'thermostat' },
  { view: 'openings', label: 'Türen und Fenster', icon: 'sensor_door' },
  { view: 'tires', label: 'Reifen', icon: 'tire_repair' }
];

const STORAGE_KEY = 'tesla.vehicleView';

/**
 * The view to show: the chosen one while it has data, else the first view with data.
 * Null when no view has data (the card is hidden then).
 */
export function activeVehicleView(
  chosen: TeslaVehicleView,
  available: readonly TeslaVehicleView[]
): TeslaVehicleView | null {
  if (available.includes(chosen)) {
    return chosen;
  }
  return TESLA_VEHICLE_VIEW_TABS.map(tab => tab.view).find(view => available.includes(view)) ?? null;
}

/** Last chosen view on this device; climate when nothing (valid) is stored. Never throws. */
export function loadVehicleView(): TeslaVehicleView {
  try {
    const stored = localStorage.getItem(STORAGE_KEY);
    return TESLA_VEHICLE_VIEW_TABS.some(tab => tab.view === stored) ? (stored as TeslaVehicleView) : 'climate';
  } catch {
    return 'climate';
  }
}

/** Remembers the chosen view on this device. Never throws. */
export function saveVehicleView(view: TeslaVehicleView): void {
  try {
    localStorage.setItem(STORAGE_KEY, view);
  } catch {
    // Storage blocked (private window): the choice just isn't remembered.
  }
}
