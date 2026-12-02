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

/** Spot on the side photo (STUD_SIDE, car facing left, driver side visible). */
export type TeslaSideSpot = 'frunk' | 'frontDoor' | 'rearDoor' | 'frontWindow' | 'rearWindow' | 'trunk';

export interface TeslaSideMarker {
  spot: TeslaSideSpot;
  /** Position in percent of the full compositor image (720 × 405) */
  x: number;
  y: number;
  /** Doors and lids red, windows yellow (like the drawing) */
  tone: 'door' | 'window';
  /** Names the open part(s), as tooltip; the summary line below the photo says the same */
  label: string;
}

/**
 * Only definition of where a part sits on the side photo. Measured on the Model 3 profile of
 * the compositor (2026-12-01); the photo shows the driver side, so a spot stands for both sides.
 * The photo shows dots only (labels overlapped); the summary line names the exact parts.
 */
const SIDE_SPOTS: { spot: TeslaSideSpot; x: number; y: number; tone: 'door' | 'window'; parts: TeslaOpeningPart[] }[] = [
  { spot: 'frunk', x: 23, y: 44, tone: 'door', parts: ['frunk'] },
  { spot: 'frontWindow', x: 48, y: 33, tone: 'window', parts: ['driverFrontWindow', 'passengerFrontWindow'] },
  { spot: 'rearWindow', x: 64, y: 33, tone: 'window', parts: ['driverRearWindow', 'passengerRearWindow'] },
  { spot: 'frontDoor', x: 44, y: 52, tone: 'door', parts: ['driverFrontDoor', 'passengerFrontDoor'] },
  { spot: 'rearDoor', x: 62, y: 52, tone: 'door', parts: ['driverRearDoor', 'passengerRearDoor'] },
  { spot: 'trunk', x: 81, y: 38, tone: 'door', parts: ['trunk'] }
];

/** Markers for the open parts on the side photo; empty when nothing is known to be open. */
export function teslaSideMarkers(openings: TeslaOpenings | undefined): TeslaSideMarker[] {
  if (!openings) {
    return [];
  }
  return SIDE_SPOTS
    .map(spot => ({ spot, open: spot.parts.filter(part => openings[part] === true) }))
    .filter(entry => entry.open.length > 0)
    .map(({ spot, open }) => ({
      spot: spot.spot,
      x: spot.x,
      y: spot.y,
      tone: spot.tone,
      label: open.map(part => TESLA_OPENING_LABELS[part]).join(', ')
    }));
}

/** Static top view of a Model 3 (Tesla render, car facing right, driver side on top). */
export const TESLA_MODEL3_TOP_IMAGE = 'assets/tesla/model3-top.png';

/** True when the static top view fits the car (Model 3 only; other bodies differ too much). */
export function teslaHasTopView(carType: string | undefined): boolean {
  return (carType ?? '').toLowerCase().replace(/[^a-z0-9]/g, '') === 'model3';
}

/** One marker per part on the top view, so driver and passenger side are told apart. */
export interface TeslaTopMarker {
  part: TeslaOpeningPart;
  /** Position in percent of the top image */
  x: number;
  y: number;
  tone: 'door' | 'window';
  label: string;
}

/**
 * Only definition of where a part sits on the top view (assets/tesla/model3-top.png, 800 × 363),
 * shown rotated so the front points up and the driver sits on the left, like the climate and
 * tire cards. Percent of the rotated view (x across, y from the front). Doors on the outer edge,
 * windows just inside them.
 */
const TOP_SPOTS: { part: TeslaOpeningPart; x: number; y: number; tone: 'door' | 'window' }[] = [
  { part: 'frunk', x: 50, y: 14, tone: 'door' },
  { part: 'trunk', x: 50, y: 92, tone: 'door' },
  { part: 'driverFrontDoor', x: 9, y: 46, tone: 'door' },
  { part: 'driverRearDoor', x: 9, y: 66, tone: 'door' },
  { part: 'passengerFrontDoor', x: 91, y: 46, tone: 'door' },
  { part: 'passengerRearDoor', x: 91, y: 66, tone: 'door' },
  { part: 'driverFrontWindow', x: 22, y: 46, tone: 'window' },
  { part: 'driverRearWindow', x: 22, y: 66, tone: 'window' },
  { part: 'passengerFrontWindow', x: 78, y: 46, tone: 'window' },
  { part: 'passengerRearWindow', x: 78, y: 66, tone: 'window' }
];

/** Markers for the open parts on the top view; empty when nothing is known to be open. */
export function teslaTopMarkers(openings: TeslaOpenings | undefined): TeslaTopMarker[] {
  if (!openings) {
    return [];
  }
  return TOP_SPOTS
    .filter(spot => openings[spot.part] === true)
    .map(spot => ({ ...spot, label: TESLA_OPENING_LABELS[spot.part] }));
}
