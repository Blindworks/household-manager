import { TeslaCommand, TeslaOpenings, TeslaVehicle } from '../models/tesla.model';

/**
 * Only place that turns doors, frunk, trunk and windows into texts and buttons for the
 * Tesla view. Pure functions, no Angular. Unknown values are never shown as "closed".
 */

export type TeslaOpeningPart =
  | 'driverFrontDoor' | 'driverRearDoor' | 'passengerFrontDoor' | 'passengerRearDoor'
  | 'frunk' | 'trunk'
  | 'driverFrontWindow' | 'driverRearWindow' | 'passengerFrontWindow' | 'passengerRearWindow';

export const TESLA_OPENING_LABELS: Record<TeslaOpeningPart, string> = {
  driverFrontDoor: 'Fahrertür',
  driverRearDoor: 'Tür hinten links',
  passengerFrontDoor: 'Beifahrertür',
  passengerRearDoor: 'Tür hinten rechts',
  frunk: 'Frunk',
  trunk: 'Kofferraum',
  driverFrontWindow: 'Fenster vorne links',
  driverRearWindow: 'Fenster hinten links',
  passengerFrontWindow: 'Fenster vorne rechts',
  passengerRearWindow: 'Fenster hinten rechts'
};

const WINDOWS: TeslaOpeningPart[] = [
  'driverFrontWindow', 'driverRearWindow', 'passengerFrontWindow', 'passengerRearWindow'
];

export interface TeslaOpeningButton {
  command: TeslaCommand;
  label: string;
  icon: string;
  /** Part is open: button highlighted */
  active: boolean;
  /** Ask before sending (opening something from afar) */
  confirm: boolean;
  /** Question shown in the confirmation */
  question?: string;
}

/** Open parts in display order; empty when everything known is closed. */
export function teslaOpenParts(openings: TeslaOpenings | undefined): TeslaOpeningPart[] {
  if (!openings) {
    return [];
  }
  return (Object.keys(TESLA_OPENING_LABELS) as TeslaOpeningPart[]).filter(part => openings[part] === true);
}

/** True when at least one part has a known state. */
export function teslaOpeningsKnown(openings: TeslaOpenings | undefined): boolean {
  return !!openings && (Object.keys(TESLA_OPENING_LABELS) as TeslaOpeningPart[])
    .some(part => openings[part] !== undefined);
}

/** "Alles zu", "Beifahrertür, Kofferraum offen" or "Zustand unbekannt". */
export function teslaOpeningsSummary(openings: TeslaOpenings | undefined): string {
  if (!teslaOpeningsKnown(openings)) {
    return 'Zustand unbekannt';
  }
  const open = teslaOpenParts(openings);
  if (open.length === 0) {
    return 'Türen, Klappen und Fenster zu';
  }
  return `${open.map(part => TESLA_OPENING_LABELS[part]).join(', ')} offen`;
}

export function teslaAnyWindowOpen(openings: TeslaOpenings | undefined): boolean {
  return !!openings && WINDOWS.some(part => openings[part] === true);
}

/** Lock line: "Verriegelt", "Entriegelt" or null when unknown. */
export function teslaLockLabel(vehicle: TeslaVehicle): string | null {
  if (vehicle.locked === undefined) {
    return null;
  }
  return vehicle.locked ? 'Verriegelt' : 'Entriegelt';
}

export function teslaIsDriving(vehicle: TeslaVehicle): boolean {
  return vehicle.shiftState === 'D' || vehicle.shiftState === 'R';
}

/**
 * Buttons for the openings. The frunk can only be opened remotely (closing is by hand);
 * the trunk toggles (closing needs a power liftgate). Opening asks first, closing is direct.
 */
export function teslaOpeningButtons(vehicle: TeslaVehicle): TeslaOpeningButton[] {
  const openings = vehicle.openings;
  const frunkOpen = openings?.frunk === true;
  const trunkOpen = openings?.trunk === true;
  const windowsOpen = teslaAnyWindowOpen(openings);
  const buttons: TeslaOpeningButton[] = [];
  if (!frunkOpen) {
    buttons.push({
      command: 'OPEN_FRUNK', label: 'Frunk öffnen', icon: 'garage', active: false, confirm: true,
      question: 'Frunk wirklich öffnen? Schließen geht nur von Hand.'
    });
  }
  buttons.push(trunkOpen
    ? { command: 'TOGGLE_TRUNK', label: 'Kofferraum zu', icon: 'garage', active: true, confirm: false }
    : {
      command: 'TOGGLE_TRUNK', label: 'Kofferraum öffnen', icon: 'garage', active: false, confirm: true,
      question: 'Kofferraum wirklich öffnen?'
    });
  buttons.push(windowsOpen
    ? { command: 'CLOSE_WINDOWS', label: 'Fenster schließen', icon: 'window', active: true, confirm: false }
    : {
      command: 'VENT_WINDOWS', label: 'Fenster lüften', icon: 'window', active: false, confirm: true,
      question: 'Fenster wirklich einen Spalt öffnen?'
    });
  return buttons;
}

/**
 * Is the button still offered for the current state? Compares command and direction, because
 * TOGGLE_TRUNK would close a trunk that was opened elsewhere meanwhile (rule confirmToggle).
 */
export function teslaOpeningStillApplies(vehicle: TeslaVehicle | undefined, button: TeslaOpeningButton): boolean {
  return !!vehicle && !teslaIsDriving(vehicle)
    && teslaOpeningButtons(vehicle).some(b => b.command === button.command && b.active === button.active);
}
