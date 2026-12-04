import * as L from 'leaflet';
import { ChargePoint, ChargingStation } from '../models/charging.model';
import {
  formatOccupiedDuration, formatPower, formatPrice, stationTone
} from './charging-status.util';
import { SuperchargerAvailability, availabilityText, availabilityTone } from './supercharger-availability.util';

/**
 * Marker-Icon einer Ladesaeule: farbiger Kreis mit der Zahl freier Ladepunkte, Stern bei
 * Favoriten. Die Klassen `charging-marker--free|busy|unknown` und `charging-marker--favorite`
 * stylen beide Seiten in ihrer eigenen SCSS (Leaflet rendert divIcons ausserhalb der
 * Komponenten-Kapselung, deshalb per ::ng-deep bzw. global in der Seite).
 */
export type MarkerShape = 'dot' | 'pin';

/** Rahmen und Anker je Form; bei der Tropfenform liegt der Anker auf der Spitze. */
export const MARKER_GEOMETRY: Record<MarkerShape, { size: [number, number]; anchor: [number, number]; popup: [number, number] }> = {
  dot: { size: [30, 30], anchor: [15, 15], popup: [0, -14] },
  pin: { size: [30, 40], anchor: [15, 40], popup: [0, -38] }
};

/**
 * Marker-Icon einer Ladesaeule: farbige Form mit der Zahl freier Ladepunkte, Stern bei
 * Favoriten. `dot` ist ein Kreis um den Standort (Website), `pin` eine Tropfenform, deren
 * SPITZE auf dem Standort steht - der Anker muss dann auf der Spitze liegen, sonst wandert
 * der Pin beim Zoomen um den festen Pixelversatz gegen die Karte (real passiert).
 * Die Klassen `charging-marker--*` stylt jede Seite in ihrer eigenen SCSS (Leaflet rendert
 * divIcons ausserhalb der Komponenten-Kapselung, deshalb per ::ng-deep).
 */
export function stationIcon(
  station: ChargingStation,
  shape: MarkerShape = 'dot',
  availability?: SuperchargerAvailability
): L.DivIcon {
  const tone = station.supercharger ? availabilityTone(availability) : stationTone(station);
  const label = station.supercharger
    ? superchargerFreeLabel(availability)
    : station.total > 0 ? String(station.free) : '–';
  const geometry = MARKER_GEOMETRY[shape];
  return L.divIcon({
    className: `charging-marker charging-marker--${shape} charging-marker--${tone}`
      + `${station.favorite ? ' charging-marker--favorite' : ''}`,
    html: `<span class="charging-marker__count">${label}</span>`,
    iconSize: geometry.size,
    iconAnchor: geometry.anchor,
    popupAnchor: geometry.popup
  });
}

/**
 * Popup-Inhalt als kleine Karte: Name, Betreiber, Adresse, dann drei Kennzahlen (frei,
 * Leistung, Preis). Die Klassen `charging-popup*` stylt jede Seite in ihrer eigenen SCSS
 * (Leaflet rendert Popups ausserhalb der Komponenten-Kapselung). Alle Texte der Quelle
 * werden escaped - Betreiber- und Adresstexte kommen von einem Fremdsystem.
 */
export function stationPopupText(
  station: ChargingStation,
  now: Date = new Date(),
  availability?: SuperchargerAvailability
): string {
  if (station.supercharger) {
    return superchargerPopupText(station, availability);
  }
  const tone = stationTone(station);
  const facts = [
    `<div class="charging-popup__fact"><span class="charging-popup__value charging-popup__value--${tone}">`
      + `${station.free}<small>/${station.total}</small></span><span class="charging-popup__label">frei</span></div>`,
    `<div class="charging-popup__fact"><span class="charging-popup__value">${escapeHtml(formatPower(station.maxPowerKw))}`
      + `</span><span class="charging-popup__label">Leistung</span></div>`
  ];
  if (station.pricePerKwh !== undefined && station.pricePerKwh !== null) {
    const label = station.favorite
      ? `Direktpreis${station.priceNote ? ` · ${station.priceNote}` : ''}` : 'EnBW-Tarif';
    facts.push(`<div class="charging-popup__fact"><span class="charging-popup__value">`
      + `${escapeHtml(formatPrice(station.pricePerKwh))}</span><span class="charging-popup__label">${escapeHtml(label)}</span></div>`);
  }
  const subtitle = [station.operator, station.address].filter(s => !!s).map(s => escapeHtml(s!)).join(' · ');
  return `<div class="charging-popup">`
    + `<div class="charging-popup__title">${station.favorite ? '<span class="charging-popup__star">★</span>' : ''}`
    + `${escapeHtml(station.name)}</div>`
    + (subtitle ? `<div class="charging-popup__subtitle">${subtitle}</div>` : '')
    + `<div class="charging-popup__facts">${facts.join('')}</div>`
    + chargePointsHtml(station.chargePoints, now, !station.favorite)
    + `</div>`;
}

/** Free stalls Tesla reported, '–' while unknown or closed. */
function superchargerFreeLabel(availability?: SuperchargerAvailability): string {
  return availability?.state === 'ok' && !availability.closed && availability.available !== null
    ? String(availability.available) : '–';
}

/**
 * Supercharger: same facts as an EnBW station (free stalls from Tesla once asked, power, the
 * Supercharger price set under Admin → Tesla), then a status line saying where the count comes
 * from. Without Tesla's answer the free count stays '–', never a guessed 0.
 */
function superchargerPopupText(station: ChargingStation, availability?: SuperchargerAvailability): string {
  const tone = availabilityTone(availability);
  const total = availability?.state === 'ok' && availability.total !== null ? availability.total : station.total;
  const facts = [
    `<div class="charging-popup__fact"><span class="charging-popup__value charging-popup__value--${tone}">`
      + `${superchargerFreeLabel(availability)}<small>/${total}</small></span><span class="charging-popup__label">frei</span></div>`,
    `<div class="charging-popup__fact"><span class="charging-popup__value">${escapeHtml(formatPower(station.maxPowerKw))}`
      + `</span><span class="charging-popup__label">Leistung</span></div>`
  ];
  if (station.pricePerKwh !== undefined && station.pricePerKwh !== null) {
    facts.push(`<div class="charging-popup__fact"><span class="charging-popup__value">`
      + `${escapeHtml(formatPrice(station.pricePerKwh))}</span><span class="charging-popup__label">Supercharger-Preis</span></div>`);
  }
  const status = (availability ? availabilityText(availability) : 'Belegung unbekannt')
    + (station.teslaOnly ? ' · nur Tesla' : '');
  return `<div class="charging-popup">`
    + `<div class="charging-popup__title">${escapeHtml(station.name)}</div>`
    + (station.address ? `<div class="charging-popup__subtitle">${escapeHtml(station.address)}</div>` : '')
    + `<div class="charging-popup__facts">${facts.join('')}</div>`
    + `<div class="charging-popup__subtitle">${escapeHtml(status)}</div>`
    + `</div>`;
}

/**
 * Ladepunkte einzeln (nur Favoriten liefern sie): Leistung, Status, bei Belegung die Dauer
 * ("seit 38 min" / "seit mind. 38 min") und der Preis. Die Dauer wird beim Bauen des Popups
 * gerechnet; die Seiten tauschen die Marker mit jedem Refresh aus, sie altert also hoechstens
 * eine Minute.
 */
/** Favoriten zeigen keine EnBW-Ladepunkt-Preise (nur den Direktpreis an der Station). */
function chargePointsHtml(points: ChargePoint[] | undefined, now: Date, showPrices: boolean): string {
  if (!points || points.length === 0) {
    return '';
  }
  const rows = points.map(point => {
    const status = point.status.toLowerCase();
    const label = pointLabel(point);
    const since = point.status === 'OCCUPIED'
      ? formatOccupiedDuration(point.occupiedSince, point.minimumDuration, now) : '';
    const price = showPrices && point.pricePerKwh !== undefined && point.pricePerKwh !== null ? formatPrice(point.pricePerKwh) : '';
    return `<li class="charging-popup__point charging-popup__point--${status}">`
      + `<span class="charging-popup__point-power">${escapeHtml(formatPower(point.maxPowerKw))}</span>`
      + `<span class="charging-popup__point-status">${label}</span>`
      + (since ? `<span class="charging-popup__point-since">${escapeHtml(since)}</span>` : '')
      + (price ? `<span class="charging-popup__point-price">${escapeHtml(price)}</span>` : '')
      + `</li>`;
  });
  return `<ul class="charging-popup__points">${rows.join('')}</ul>`;
}

function pointLabel(point: ChargePoint): string {
  switch (point.status) {
    case 'FREE': return 'frei';
    case 'OCCUPIED': return 'belegt';
    case 'OUT_OF_SERVICE': return 'außer Betrieb';
    case 'UNKNOWN': return 'unbekannt';
  }
}

/** Zuhause-Marker: kleiner blauer Punkt. */
export function homeIcon(): L.DivIcon {
  return L.divIcon({ className: 'charging-home', iconSize: [14, 14], iconAnchor: [7, 7] });
}

function escapeHtml(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

/** So viele naechste Stationen zeigt der Startausschnitt der Karte. */
export const INITIAL_VIEW_STATION_COUNT = 5;
/** Untergrenze des Startausschnitts - sonst zoomte eine Saeule vor der Tuer auf Strassenebene. */
export const INITIAL_VIEW_MIN_RADIUS_METERS = 1000;
/** Ausschnitt ohne jede Station im Umkreis (z. B. alle zu schwach fuer die Mindestleistung). */
export const INITIAL_VIEW_FALLBACK_RADIUS_METERS = 3000;

/**
 * Radius des Startausschnitts um das Zuhause, fuer Tablet- und Website-Karte gleich.
 * Frueher passte der Start den ganzen Suchkreis ein (bis 50 km) - auf Handy und Tablet ein
 * Gewimmel aus Pins. Jetzt reicht der Ausschnitt bis zur fuenftnaechsten Station, mindestens
 * 1 km und nie ueber den Suchradius hinaus; wer mehr sehen will, zoomt heraus.
 */
export function initialViewRadiusMeters(stations: ChargingStation[], searchRadiusKm: number): number {
  const searchRadiusMeters = searchRadiusKm * 1000;
  const distances = stations
    .map(station => station.distanceMeters)
    .filter(distance => Number.isFinite(distance))
    .sort((a, b) => a - b);
  const wanted = distances.length
    ? distances[Math.min(INITIAL_VIEW_STATION_COUNT, distances.length) - 1]
    : INITIAL_VIEW_FALLBACK_RADIUS_METERS;
  return Math.min(searchRadiusMeters, Math.max(INITIAL_VIEW_MIN_RADIUS_METERS, wanted));
}
