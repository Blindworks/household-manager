import { TeslaCommand, TeslaVehicle } from '../models/tesla.model';

/**
 * Einzige Aufbereitung des Tesla-Stands für die Dashboard-Kachel (Texte, Farbstufe,
 * Knöpfe). Reine Funktionen, kein Angular.
 */

export type TeslaBatteryTone = 'ok' | 'mid' | 'low';

export interface TeslaButton {
  command: TeslaCommand;
  label: string;
  icon: string;
  /** What a tap does, shown as tooltip and read by screen readers. */
  hint: string;
  /** State "on" (locked, climate running, port open, sentry on): button filled blue */
  active: boolean;
  /** Ask before sending (unlock, sentry mode off) */
  confirm: boolean;
}

export interface TeslaStatusItem {
  icon: string;
  text: string;
}

/** Unter 20 % rot, unter 35 % gelb, sonst grün. */
export function teslaBatteryTone(level: number | undefined): TeslaBatteryTone {
  if (level === undefined) {
    return 'ok';
  }
  if (level < 20) {
    return 'low';
  }
  return level < 35 ? 'mid' : 'ok';
}

export function teslaRangeLabel(rangeKm: number | undefined): string {
  return rangeKm === undefined ? '–' : `${rangeKm.toLocaleString('de-DE', { maximumFractionDigits: 0 })} km`;
}

/** Die drei Zeilen unter dem Akkubalken: Ort, Ladeplan, Ladezustand (fehlende Angaben fallen weg). */
export function teslaStatusItems(vehicle: TeslaVehicle): TeslaStatusItem[] {
  const items: TeslaStatusItem[] = [];
  const location = locationLabel(vehicle);
  if (location) {
    items.push(location);
  }
  items.push(scheduleLabel(vehicle));
  const charging = chargingLabel(vehicle);
  if (charging) {
    items.push(charging);
  }
  return items;
}

function locationLabel(vehicle: TeslaVehicle): TeslaStatusItem | null {
  if (vehicle.shiftState === 'D' || vehicle.shiftState === 'R') {
    return { icon: 'directions_car', text: 'Fährt' };
  }
  if (vehicle.place) {
    return { icon: vehicle.atHome === true ? 'home' : 'location_on', text: vehicle.place };
  }
  if (vehicle.atHome === true) {
    return { icon: 'home', text: 'Zuhause' };
  }
  if (vehicle.atHome === false) {
    return { icon: 'location_on', text: 'Unterwegs' };
  }
  return null;
}

function scheduleLabel(vehicle: TeslaVehicle): TeslaStatusItem {
  if (vehicle.scheduledChargingPending && vehicle.scheduledChargeAt) {
    return { icon: 'schedule', text: `Laden ab ${timeOf(vehicle.scheduledChargeAt)}` };
  }
  return { icon: 'event_busy', text: 'Kein Ladeplan' };
}

function chargingLabel(vehicle: TeslaVehicle): TeslaStatusItem | null {
  switch (vehicle.chargingState) {
    case 'Charging': {
      const parts = ['Lädt'];
      if (vehicle.chargerPowerKw) {
        parts.push(`${vehicle.chargerPowerKw} kW`);
      }
      if (vehicle.minutesToFullCharge) {
        parts.push(`voll in ${durationLabel(vehicle.minutesToFullCharge)}`);
      }
      return { icon: 'bolt', text: parts.join(' · ') };
    }
    case 'Starting':
      return { icon: 'bolt', text: 'Laden startet' };
    case 'Complete':
      return { icon: 'battery_full', text: 'Geladen' };
    case 'Stopped':
      return { icon: 'power', text: 'Laden pausiert' };
    case 'NoPower':
      return { icon: 'power_off', text: 'Kein Strom am Kabel' };
    case 'Disconnected':
      return { icon: 'power_off', text: 'Lädt nicht' };
    case undefined:
      return null;
    default:
      return { icon: 'power', text: vehicle.chargingState };
  }
}

/**
 * Die Knöpfe der Kachel, als An/Aus-Schalter: die Beschriftung nennt die Funktion bzw. den
 * Schlosszustand, `active` (blau gefüllt) heißt „an“, `hint` sagt, was ein Tipp tut.
 * Jeder schaltet in die Gegenrichtung des bekannten Zustands; ist der Schlosszustand unbekannt,
 * wird Verriegeln angeboten (nie ein ungefragtes Entriegeln).
 * Same rule for sentry mode: unknown offers switching it on, switching it off asks first.
 */
export function teslaButtons(vehicle: TeslaVehicle): TeslaButton[] {
  return [
    lockButton(vehicle.locked),
    vehicle.chargePortOpen
      ? { command: 'CLOSE_CHARGE_PORT', label: 'Ladeklappe', hint: 'Ladeklappe schließen', icon: 'ev_station', active: true, confirm: false }
      : { command: 'OPEN_CHARGE_PORT', label: 'Ladeklappe', hint: 'Ladeklappe öffnen', icon: 'ev_station', active: false, confirm: false },
    vehicle.climateOn
      ? { command: 'STOP_CLIMATE', label: 'Klima', hint: 'Klima ausschalten', icon: 'mode_fan', active: true, confirm: false }
      : { command: 'START_CLIMATE', label: 'Klima', hint: 'Klima einschalten', icon: 'mode_fan', active: false, confirm: false },
    vehicle.defrostOn
      ? { command: 'STOP_DEFROST', label: 'Enteisen', hint: 'Enteisen ausschalten', icon: 'ac_unit', active: true, confirm: false }
      : { command: 'START_DEFROST', label: 'Enteisen', hint: 'Enteisen einschalten', icon: 'ac_unit', active: false, confirm: false },
    vehicle.sentryMode === true
      ? { command: 'DISABLE_SENTRY', label: 'Wächter', hint: 'Wächtermodus ausschalten', icon: 'shield', active: true, confirm: true }
      : { command: 'ENABLE_SENTRY', label: 'Wächter', hint: 'Wächtermodus einschalten', icon: 'shield', active: false, confirm: false }
  ];
}

function lockButton(locked: boolean | undefined): TeslaButton {
  if (locked === true) {
    return { command: 'UNLOCK', label: 'Verriegelt', hint: 'Auto entriegeln', icon: 'lock', active: true, confirm: true };
  }
  if (locked === false) {
    return { command: 'LOCK', label: 'Entriegelt', hint: 'Auto verriegeln', icon: 'lock_open', active: false, confirm: false };
  }
  return { command: 'LOCK', label: 'Verriegeln', hint: 'Auto verriegeln', icon: 'lock', active: false, confirm: false };
}

/** Question and confirm label for a button that asks before sending. */
export function teslaConfirmation(command: TeslaCommand): { question: string; action: string } {
  return command === 'DISABLE_SENTRY'
    ? { question: 'Wächtermodus wirklich ausschalten?', action: 'Ausschalten' }
    : { question: 'Auto wirklich entriegeln?', action: 'Entriegeln' };
}

/** Gilt der Befehl im aktuellen Stand noch? (Regel confirmToggle: nie in die Gegenrichtung schalten.) */
export function teslaCommandStillApplies(vehicle: TeslaVehicle | undefined, command: TeslaCommand): boolean {
  return !!vehicle && teslaButtons(vehicle).some(button => button.command === command);
}

/** „Stand 07:12“, wenn der Zeitstempel älter als 15 Minuten ist, sonst null. */
export function teslaStaleLabel(measuredAt: string | undefined, now: Date): string | null {
  if (!measuredAt) {
    return null;
  }
  const time = new Date(measuredAt);
  if (Number.isNaN(time.getTime()) || now.getTime() - time.getTime() < 15 * 60_000) {
    return null;
  }
  const sameDay = time.toDateString() === now.toDateString();
  const date = sameDay ? '' : `${time.getDate()}.${time.getMonth() + 1}. `;
  return `Stand ${date}${timeOf(measuredAt)}`;
}

/**
 * Time of the last update for the card headers, always shown: "Stand 08:12" today,
 * "Stand 30.11. 20:42" on another day; null without a valid time.
 */
export function teslaUpdatedLabel(measuredAt: string | undefined, now: Date, prefix = 'Stand'): string | null {
  if (!measuredAt) {
    return null;
  }
  const time = new Date(measuredAt);
  if (Number.isNaN(time.getTime())) {
    return null;
  }
  const sameDay = time.toDateString() === now.toDateString();
  const date = sameDay ? '' : `${String(time.getDate()).padStart(2, '0')}.${String(time.getMonth() + 1).padStart(2, '0')}. `;
  return `${prefix} ${date}${timeOf(measuredAt)}`;
}

/** Grobe Lackfarbe für die Zeichnung; unbekannt = hellgrau. */
export function teslaPaint(exteriorColor: string | undefined): string {
  const color = (exteriorColor ?? '').toLowerCase();
  if (color.includes('black') || color.includes('obsidian')) {
    return '#1c1d20';
  }
  if (color.includes('blue')) {
    return '#2b4f8f';
  }
  if (color.includes('red')) {
    return '#a3141f';
  }
  if (color.includes('grey') || color.includes('gray') || color.includes('graphite') || color.includes('stealth')) {
    return '#5d6066';
  }
  if (color.includes('silver') || color.includes('quicksilver')) {
    return '#a9adb3';
  }
  return '#e9eaec';
}

function timeOf(iso: string): string {
  const date = new Date(iso);
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`;
}

function durationLabel(minutes: number): string {
  if (minutes < 60) {
    return `${minutes} min`;
  }
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return m === 0 ? `${h} h` : `${h} h ${m} min`;
}
