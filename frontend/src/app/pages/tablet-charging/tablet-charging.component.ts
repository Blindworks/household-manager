import {
  AfterViewInit, Component, ElementRef, OnDestroy, OnInit, ViewChild, inject
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { TabletShellComponent } from '../../components/tablet-shell/tablet-shell.component';
import { ChargingService } from '../../services/charging.service';
import {
  ChargePoint, ChargingForecast, ChargingPointForecast, ChargingStation, ChargingStationsResponse,
  ChargingWatch, ChargingWatchCandidate
} from '../../models/charging.model';
import {
  formatDirectPrice, formatDistance, formatOccupiedDuration, formatPower, formatPrice, sortStations, stationTone,
  stationsInView, superchargerMeta, withChargePoints
} from '../../shared/charging-status.util';
import { ViewModeService } from '../../services/view-mode.service';
import {
  FORECAST_HORIZONS_MIN, HEATMAP_DAY_LABELS, HeatmapLevel, ProbabilityTone, forecastLine, freeWindow, heatmapLevel,
  occupiedSinceText, probabilityTone, probabilityWord
} from '../../shared/charging-forecast.util';
import { homeIcon, initialViewRadiusMeters, stationIcon, stationPopupText } from '../../shared/charging-map.util';
import { useLocalLeafletIcons } from '../../shared/leaflet-icons.util';
import { SearchBox, SearchButtonState, searchButtonState } from '../../shared/charging-search.util';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';
import { TeslaService } from '../../services/tesla.service';
import {
  SuperchargerAvailability, availabilityFrom, availabilityTone
} from '../../shared/supercharger-availability.util';

useLocalLeafletIcons();

/**
 * Ladesaeulen-Uebersicht fuer das Wandtablet: Karte links, Liste rechts (Favoriten mit
 * Ladepunkten und Belegungsdauer zuerst, dann die uebrigen nach Entfernung).
 */
@Component({
  selector: 'app-tablet-charging',
  standalone: true,
  imports: [CommonModule, TabletShellComponent],
  templateUrl: './tablet-charging.component.html',
  styleUrl: './tablet-charging.component.scss'
})
export class TabletChargingComponent implements OnInit, AfterViewInit, OnDestroy {
  private static readonly REFRESH_INTERVAL_MS = 60_000;
  /** Die Dauer laeuft zwischen zwei Abrufen weiter - minuetlich neu rechnen. */
  private static readonly TICK_INTERVAL_MS = 60_000;

  private readonly chargingService = inject(ChargingService);
  private readonly teslaService = inject(TeslaService);
  /** Ohne Tablet-Modus fehlt die feste Bildschirmhoehe der Hoehenkette - die Seite setzt dann selbst eine. */
  readonly viewMode = inject(ViewModeService);

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  private map?: L.Map;
  private markerLayer?: L.LayerGroup;
  /** Marker je Station, damit eine Auswahl in der Liste den Pin auf der Karte findet. */
  private markers = new Map<string, L.Marker>();
  /**
   * Nachgeladene Ladepunkte je Station: die Umkreisliste liefert nur Zaehler, Details kommen
   * erst beim Antippen. Jeder Refresh und jedes erneute Antippen laedt sie frisch nach (das
   * Backend haelt sie 60 s); scheitert das, faellt der Eintrag weg. Ein dauerhaft gehaltener
   * Stand zeigte einen laengst freien Ladepunkt stundenlang als "belegt seit ..." an.
   */
  private loadedChargePoints = new Map<string, ChargePoint[]>();
  private loadingChargePoints = new Set<string>();
  /**
   * Supercharger-Belegung laut Tesla, je Station; abgefragt nur beim Antippen (jede Abfrage kostet
   * und kann das Auto wecken), nie beim 60-s-Refresh. Bleibt bis zum naechsten Antippen stehen.
   */
  private superchargerAvailability = new Map<string, SuperchargerAvailability>();
  private teslaRequest: Subscription | null = null;
  /** Angetippte Supercharger, auf die die laufende Tesla-Abfrage antworten soll. */
  private teslaPendingIds = new Set<string>();
  private homeLayer?: L.LayerGroup;
  private viewInitialized = false;
  /** Zuletzt sichtbarer Kartenausschnitt; null, solange die Karte noch nicht steht. */
  private visibleBounds: L.LatLngBounds | null = null;
  private refreshTimer: number | null = null;
  private tickTimer: number | null = null;
  private pendingRequest: Subscription | null = null;
  private searchRequest: Subscription | null = null;
  /** Zuletzt sichtbarer Ausschnitt in den Namen des Such-Vertrags; null wie visibleBounds. */
  private visibleBox: SearchBox | null = null;

  data: ChargingStationsResponse | null = null;
  error: string | null = null;
  refreshing = false;
  refreshError: string | null = null;
  /** Station, deren Stern gerade gespeichert wird (sperrt den Knopf gegen Doppeltippen). */
  favoriteBusyId: string | null = null;
  /** Hebt die zuletzt angetippte Station in der Liste hervor. */
  selectedStationId: string | null = null;
  /** Wird minuetlich hochgezaehlt, damit die Dauer-Getter neu ausgewertet werden. */
  now = new Date();
  /** Station, deren Vorhersage-Detail die Karte verdeckt; nur Favoriten. */
  detailStationId: string | null = null;
  forecast: ChargingForecast | null = null;
  forecastError: string | null = null;
  /**
   * Ergebnis der letzten "In diesem Bereich suchen"-Suche. Bleibt bis zur naechsten Suche oder
   * zum Neuladen der Seite stehen; der 60-s-Refresh ersetzt nur `data` und aktualisiert sie nicht.
   */
  searchResults: ChargingStation[] = [];
  searchedAt: string | null = null;
  searching = false;
  searchError: string | null = null;
  /** Ausschnitt der letzten erfolgreichen Suche; null vor der ersten. */
  private searchedBox: SearchBox | null = null;
  readonly dayLabels = HEATMAP_DAY_LABELS;
  readonly hours = Array.from({ length: 24 }, (_, hour) => hour);
  private forecastRequest: Subscription | null = null;

  /** Laufende Auftraege "Benachrichtigen, wenn frei"; kommen mit jedem Refresh frisch vom Server. */
  watches: ChargingWatch[] = [];
  /** Station, fuer die gerade die Personenauswahl offen ist. */
  watchDialogStation: ChargingStation | null = null;
  watchCandidates: ChargingWatchCandidate[] | null = null;
  watchError: string | null = null;
  watchBusy = false;
  private watchesRequest: Subscription | null = null;

  ngOnInit(): void {
    this.load(false);
    this.refreshTimer = window.setInterval(() => this.reload(), TabletChargingComponent.REFRESH_INTERVAL_MS);
    this.tickTimer = window.setInterval(() => { this.now = new Date(); }, TabletChargingComponent.TICK_INTERVAL_MS);
  }

  ngAfterViewInit(): void {
    this.viewInitialized = true;
    this.renderMap();
  }

  ngOnDestroy(): void {
    if (this.refreshTimer !== null) {
      window.clearInterval(this.refreshTimer);
    }
    if (this.tickTimer !== null) {
      window.clearInterval(this.tickTimer);
    }
    this.pendingRequest?.unsubscribe();
    this.searchRequest?.unsubscribe();
    this.forecastRequest?.unsubscribe();
    this.watchesRequest?.unsubscribe();
    this.teslaRequest?.unsubscribe();
    this.map?.remove();
    this.map = undefined;
  }

  /** Stationen mit nachgeladenen Ladepunkten zusammengefuehrt; eigene Details des Favoriten gewinnen. */
  get stations(): ChargingStation[] {
    return sortStations(this.baseStations.map(s => this.withLoadedPoints(s)));
  }

  /**
   * Umkreis-/Favoriten-Stand plus Suchergebnisse, je stationId einmal; der Stand gewinnt (er traegt
   * Favoritenstatus und Details, ein Suchergebnis ist nur eine Momentaufnahme). Ohne Stand keine Liste.
   */
  private get baseStations(): ChargingStation[] {
    if (!this.data) {
      return [];
    }
    const known = new Set(this.data.stations.map(s => s.stationId));
    return [...this.data.stations, ...this.searchResults.filter(s => !known.has(s.stationId))];
  }

  /** Zustand des Suchknopfs fuer den gerade sichtbaren Ausschnitt. */
  get searchState(): SearchButtonState {
    return searchButtonState(this.visibleBox, this.data?.home ?? null, this.data?.radiusKm ?? null, this.searchedBox);
  }

  get searchLabel(): string {
    if (this.searching) {
      return 'Suche läuft…';
    }
    return this.searchState === 'zoom-in' ? 'Näher heranzoomen' : 'In diesem Bereich suchen';
  }

  /** Zeile ueber der Liste: wann gesucht wurde, bzw. dass der Bereich leer war. */
  get searchNote(): string | null {
    if (!this.searchedAt) {
      return null;
    }
    const at = new Date(this.searchedAt);
    const time = `${at.getHours().toString().padStart(2, '0')}:${at.getMinutes().toString().padStart(2, '0')}`;
    return `Suche von ${time}`;
  }

  /** Tippen auf "In diesem Bereich suchen": sucht genau den sichtbaren Ausschnitt (einmalig, nicht nachgefuehrt). */
  searchHere(): void {
    const box = this.visibleBox;
    if (!box || this.searching || this.searchState !== 'search') {
      return;
    }
    this.searching = true;
    this.searchError = null;
    this.searchRequest?.unsubscribe();
    this.searchRequest = this.chargingService.search(box).subscribe({
      next: response => {
        this.searching = false;
        this.searchResults = response.stations;
        this.searchedAt = response.searchedAt;
        this.searchedBox = box;
        this.renderMap();
      },
      error: (err: HttpErrorResponse) => {
        this.searching = false;
        this.searchError = err.error?.message ?? 'Suche fehlgeschlagen.';
      }
    });
  }

  /** Liste rechts: nur was die Karte gerade zeigt, Favoriten immer (die Marker zeigen weiter alle). */
  get listedStations(): ChargingStation[] {
    const bounds = this.visibleBounds;
    return stationsInView(this.stations, bounds ? (lat, lon) => bounds.contains([lat, lon]) : null);
  }

  /**
   * Ein Kartencontainer ohne Flaeche (noch nicht ausgelegt) liefert einen punktfoermigen
   * Ausschnitt - die Liste waere bis auf die Favoriten leer. Dann lieber ungefiltert lassen.
   */
  private rememberVisibleBounds(): void {
    const size = this.map?.getSize();
    this.visibleBounds = this.map && size && size.x > 0 && size.y > 0 ? this.map.getBounds() : null;
    const bounds = this.visibleBounds;
    this.visibleBox = bounds
      ? { fromLat: bounds.getSouth(), toLat: bounds.getNorth(), fromLon: bounds.getWest(), toLon: bounds.getEast() }
      : null;
    // Eine alte Meldung ("Bitte kurz warten") gehoert zum vorigen Ausschnitt, nicht zum neuen.
    this.searchError = null;
  }

  private withLoadedPoints(station: ChargingStation): ChargingStation {
    if (station.chargePoints) {
      return station;
    }
    const loaded = this.loadedChargePoints.get(station.stationId);
    return loaded ? withChargePoints(station, loaded) : station;
  }

  get lastPolledLabel(): string {
    if (!this.data?.lastPolledAt) {
      return 'Noch keine Daten';
    }
    const at = new Date(this.data.lastPolledAt);
    return `Stand ${at.getHours().toString().padStart(2, '0')}:${at.getMinutes().toString().padStart(2, '0')}`;
  }

  reload(): void {
    this.load(true);
  }

  refreshNow(): void {
    this.refreshing = true;
    this.refreshError = null;
    this.chargingService.refresh().subscribe({
      next: response => {
        this.refreshing = false;
        this.apply(response);
      },
      error: (err: HttpErrorResponse) => {
        this.refreshing = false;
        this.refreshError = err.error?.message ?? 'Aktualisierung fehlgeschlagen.';
      }
    });
  }

  /**
   * Stern in der Listenzeile: setzt oder entfernt den Favoriten. Die Antwort traegt die ganze
   * Liste, sie ersetzt den Stand wie ein Refresh. Ein entfernter Favorit mit offenem Detail
   * schliesst es - fuer Nicht-Favoriten gibt es keine Vorhersage.
   */
  toggleFavorite(station: ChargingStation): void {
    this.favoriteBusyId = station.stationId;
    this.refreshError = null;
    const call = station.favorite
      ? this.chargingService.removeFavorite(station.stationId)
      : this.chargingService.addFavorite(station.stationId);
    call.subscribe({
      next: response => {
        this.favoriteBusyId = null;
        if (station.favorite && this.detailStationId === station.stationId) {
          this.closeDetail();
        }
        this.apply(response);
      },
      error: (err: HttpErrorResponse) => {
        this.favoriteBusyId = null;
        this.refreshError = err.error?.message ?? 'Favorit konnte nicht geändert werden.';
      }
    });
  }

  /**
   * Auswahl aus Liste oder Karte: hebt die Zeile UND den Pin hervor, oeffnet das Popup und
   * schwenkt die Karte auf den Standort - ohne den Zoom anzufassen (ein gezoomter Blick soll
   * bleiben, Muster wie beim Refresh).
   */
  select(stationId: string, options: { fromMap?: boolean } = {}): void {
    this.selectedStationId = stationId;
    this.applySelectionToMarkers();
    this.loadChargePoints(stationId);
    this.loadSuperchargerAvailability(stationId);
    const marker = this.markers.get(stationId);
    if (!marker || !this.map) {
      return;
    }
    if (!options.fromMap) {
      this.map.panTo(marker.getLatLng(), { animate: true });
      marker.openPopup();
      this.bringMapIntoView();
    }
  }

  /** Antippen einer Listenzeile: Auswahl, bei Favoriten zusaetzlich das Vorhersage-Detail. */
  onRowTap(station: ChargingStation): void {
    if (!station.favorite && this.detailStationId) {
      // Erst die Karte zurueckholen, sonst schwenkte select() auf eine verdeckte Karte.
      this.closeDetail();
    }
    this.select(station.stationId);
    if (station.favorite) {
      this.openDetail(station.stationId);
    }
  }

  openDetail(stationId: string): void {
    if (this.detailStationId !== stationId) {
      this.forecast = null;
    }
    this.detailStationId = stationId;
    this.forecastError = null;
    this.loadForecast();
  }

  closeDetail(): void {
    this.detailStationId = null;
    this.forecast = null;
    this.forecastError = null;
    this.forecastRequest?.unsubscribe();
    // Die Karte war verdeckt (display: none) und hat ihre Groesse verloren.
    setTimeout(() => this.map?.invalidateSize(), 0);
  }

  private loadForecast(): void {
    const stationId = this.detailStationId;
    if (!stationId) {
      return;
    }
    this.forecastRequest?.unsubscribe();
    this.forecastRequest = this.chargingService.getForecast(stationId).subscribe({
      next: forecast => {
        this.forecast = forecast;
        this.forecastError = null;
      },
      // Ein Fehler behaelt die zuletzt gezeigte Vorhersage.
      error: (err: HttpErrorResponse) => {
        console.error('Vorhersage konnte nicht geladen werden:', err);
        this.forecastError = 'Vorhersage konnte nicht geladen werden.';
      }
    });
  }

  get detailStation(): ChargingStation | undefined {
    return this.stations.find(s => s.stationId === this.detailStationId);
  }

  forecastText(station: ChargingStation): string | null {
    return forecastLine(station.forecast);
  }

  pointWindow(point: ChargingPointForecast): string | null {
    return freeWindow(point.expectedFreeAt, point.expectedFreeLatest);
  }

  /** Detailzeile je Punkt; ohne Schaetzung wenigstens den Beginn zeigen statt den Punkt wegzulassen. */
  pointText(point: ChargingPointForecast): string | null {
    return this.pointWindow(point) ?? occupiedSinceText(point.occupiedSince);
  }

  pointPower(point: ChargingPointForecast): string {
    const known = this.detailStation?.chargePoints?.find(p => p.chargePointId === point.chargePointId);
    return known ? this.power(known.maxPowerKw) : point.chargePointId;
  }

  readonly horizons = FORECAST_HORIZONS_MIN;

  /** Frei-Wahrscheinlichkeit in Prozent fuer den Horizont, undefined ohne Wert. */
  probabilityValue(minutes: number): number | undefined {
    return this.forecast?.freeProbabilityPercent?.[String(minutes)];
  }

  probability(minutes: number): string {
    const value = this.probabilityValue(minutes);
    return value === undefined ? '–' : `${value} %`;
  }

  probabilityTone(minutes: number): ProbabilityTone | null {
    const value = this.probabilityValue(minutes);
    return value === undefined ? null : probabilityTone(value);
  }

  probabilityWord(minutes: number): string {
    const value = this.probabilityValue(minutes);
    return value === undefined ? 'keine Angabe' : probabilityWord(value);
  }

  level(value: number | null): HeatmapLevel {
    return heatmapLevel(value);
  }

  /** Zeile der Heatmap fuer heute (Mo..So); Feiertage zaehlen im Backend als So/Ft, hier nur der Wochentag. */
  isNow(dayIndex: number, hour: number): boolean {
    return dayIndex === (this.now.getDay() + 6) % 7 && hour === this.now.getHours();
  }

  /**
   * Handy: die Karte steht ueber der Liste, und ein Tipp auf eine Zeile waere
   * sonst unsichtbar (die Karte ist dann ausser Bild). Auf dem Tablet stehen
   * beide nebeneinander, dort bleibt es beim Verschieben der Karte.
   */
  private bringMapIntoView(): void {
    if (!window.matchMedia('(max-width: 600px)').matches) {
      return;
    }
    this.mapContainer?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  /**
   * Laedt die Ladepunkte einer Station (neu) und aktualisiert danach das Popup des Pins. Ein
   * Fehler bleibt still, verwirft aber den alten Stand - das Popup zeigt dann die Kennzahlen.
   */
  private loadChargePoints(stationId: string): void {
    const station = this.baseStations.find(s => s.stationId === stationId);
    // Supercharger kennen nur den Standort: das Backend lehnt Ladepunkte fuer sie mit 400 ab.
    if (!station || station.supercharger || station.chargePoints) {
      this.loadedChargePoints.delete(stationId);
      return;
    }
    if (this.loadingChargePoints.has(stationId)) {
      return;
    }
    this.loadingChargePoints.add(stationId);
    this.chargingService.getChargePoints(stationId).subscribe({
      next: points => {
        this.loadingChargePoints.delete(stationId);
        this.loadedChargePoints.set(stationId, points);
        this.refreshPopup(stationId);
      },
      error: (err: HttpErrorResponse) => {
        this.loadingChargePoints.delete(stationId);
        this.loadedChargePoints.delete(stationId);
        this.refreshPopup(stationId);
        console.error('Ladepunkte konnten nicht geladen werden:', err);
      }
    });
  }

  /**
   * Fragt Tesla nach Superchargern in der Naehe des Autos und uebernimmt die Belegung des
   * angetippten Standorts. Eine Antwort traegt alle Supercharger in der Naehe, deshalb werden
   * die uebrigen bekannten Standorte gleich mit aktualisiert.
   */
  private loadSuperchargerAvailability(stationId: string): void {
    const station = this.baseStations.find(s => s.stationId === stationId);
    if (!station?.supercharger) {
      return;
    }
    this.superchargerAvailability.set(stationId, { state: 'loading' });
    this.teslaPendingIds.add(stationId);
    this.refreshPopup(stationId);
    if (this.teslaRequest) {
      return;
    }
    this.teslaRequest = this.teslaService.findNearbyCharging().subscribe({
      next: response => {
        const pending = this.takePendingTeslaIds();
        for (const candidate of this.baseStations.filter(s => s.supercharger)) {
          const availability = availabilityFrom(candidate, response.sites, response.fetchedAt);
          if (pending.has(candidate.stationId) || availability.state === 'ok') {
            this.superchargerAvailability.set(candidate.stationId, availability);
            this.refreshPopup(candidate.stationId);
          }
        }
      },
      error: (err: Error) => {
        for (const id of this.takePendingTeslaIds()) {
          this.superchargerAvailability.set(id, { state: 'error', message: err.message });
          this.refreshPopup(id);
        }
      }
    });
  }

  private takePendingTeslaIds(): Set<string> {
    const pending = new Set(this.teslaPendingIds);
    this.teslaPendingIds.clear();
    this.teslaRequest = null;
    return pending;
  }

  availabilityOf(station: ChargingStation): SuperchargerAvailability | undefined {
    return this.superchargerAvailability.get(station.stationId);
  }

  private reloadChargePoints(): void {
    [...this.loadedChargePoints.keys()].forEach(stationId => this.loadChargePoints(stationId));
  }

  private refreshPopup(stationId: string): void {
    const marker = this.markers.get(stationId);
    const station = this.stations.find(s => s.stationId === stationId);
    if (marker && station) {
      marker.setPopupContent(stationPopupText(station, this.now, this.availabilityOf(station)));
      // Die Zahl im Pin stammt aus der Umkreisliste; nach dem Nachladen zaehlt die frische.
      marker.setIcon(stationIcon(station, 'pin', this.availabilityOf(station)));
      this.applySelectionToMarkers();
    }
  }

  /** Setzt die Hervorhebungsklasse auf genau einem Pin; ueberlebt auch den Marker-Austausch. */
  private applySelectionToMarkers(): void {
    for (const [stationId, marker] of this.markers) {
      const element = marker.getElement();
      if (element) {
        element.classList.toggle('charging-marker--selected', stationId === this.selectedStationId);
      }
    }
  }

  get hasSupercharger(): boolean {
    return this.baseStations.some(s => s.supercharger);
  }

  superchargerText(station: ChargingStation): string {
    return superchargerMeta(station, this.availabilityOf(station));
  }

  tone(station: ChargingStation): string {
    return station.supercharger ? availabilityTone(this.availabilityOf(station)) : stationTone(station);
  }

  pointTone(point: ChargePoint): string {
    return point.status === 'FREE' ? 'free' : point.status === 'OCCUPIED' ? 'busy' : 'unknown';
  }

  power(kw: number | undefined): string {
    return formatPower(kw);
  }

  distance(meters: number): string {
    return formatDistance(meters);
  }

  price(eurPerKwh: number | undefined): string {
    return formatPrice(eurPerKwh);
  }

  /** Favoriten: Direktpreis mit Notiz; Nicht-Favoriten: nur der (nachgeladene) Tarif. */
  directPrice(station: ChargingStation): string {
    return formatDirectPrice(station.pricePerKwh, station.priceNote);
  }

  duration(point: ChargePoint): string {
    return formatOccupiedDuration(point.occupiedSince, point.minimumDuration, this.now);
  }

  pointLabel(point: ChargePoint): string {
    switch (point.status) {
      case 'FREE': return 'frei';
      case 'OCCUPIED': return 'belegt';
      case 'OUT_OF_SERVICE': return 'außer Betrieb';
      case 'UNKNOWN': return 'unbekannt';
    }
  }

  /** Wartende Personen einer Station. */
  watchesFor(station: ChargingStation): ChargingWatch[] {
    return this.watches.filter(w => w.stationId === station.stationId);
  }

  /** Knopf nur, wenn wirklich kein Ladepunkt frei ist - sonst ist Warten sinnlos (Spec 2026-11-23). */
  canWatch(station: ChargingStation): boolean {
    return !station.supercharger && station.total > 0 && station.free === 0;
  }

  /** Oeffnet die Personenauswahl; die Kandidaten kommen frisch (wer hat gerade Push eingeschaltet). */
  openWatchDialog(station: ChargingStation): void {
    this.watchDialogStation = station;
    this.watchCandidates = null;
    this.watchError = null;
    this.chargingService.getWatchCandidates().subscribe({
      next: candidates => { this.watchCandidates = candidates; },
      error: () => {
        this.watchCandidates = [];
        this.watchError = 'Personen konnten nicht geladen werden.';
      }
    });
  }

  closeWatchDialog(): void {
    this.watchDialogStation = null;
    this.watchCandidates = null;
    this.watchError = null;
  }

  /** Personen, die an dieser Station noch nicht warten. */
  get openCandidates(): ChargingWatchCandidate[] {
    const stationId = this.watchDialogStation?.stationId;
    const waiting = new Set(this.watches.filter(w => w.stationId === stationId).map(w => w.userId));
    return (this.watchCandidates ?? []).filter(c => !waiting.has(c.userId));
  }

  startWatch(candidate: ChargingWatchCandidate): void {
    const station = this.watchDialogStation;
    if (!station || this.watchBusy) {
      return;
    }
    this.watchBusy = true;
    this.watchError = null;
    this.chargingService.addWatch(station.stationId, candidate.userId).subscribe({
      next: watches => {
        this.watchBusy = false;
        this.watches = watches;
        this.closeWatchDialog();
      },
      error: (err: HttpErrorResponse) => {
        this.watchBusy = false;
        this.watchError = err.error?.message ?? 'Konnte nicht gespeichert werden.';
      }
    });
  }

  stopWatch(watch: ChargingWatch): void {
    if (this.watchBusy) {
      return;
    }
    this.watchBusy = true;
    this.refreshError = null;
    this.chargingService.removeWatch(watch.stationId, watch.userId).subscribe({
      next: watches => {
        this.watchBusy = false;
        this.watches = watches;
      },
      error: (err: HttpErrorResponse) => {
        this.watchBusy = false;
        this.refreshError = err.error?.message ?? 'Benachrichtigung konnte nicht aufgehoben werden.';
      }
    });
  }

  /** Nur fuer Tests: Zugriff auf die Karte, um Ausschnitt-Erhalt zu pruefen. */
  mapForTest(): L.Map | undefined {
    return this.map;
  }

  private load(silent: boolean): void {
    if (!silent) {
      this.error = null;
    }
    this.pendingRequest?.unsubscribe();
    this.pendingRequest = this.chargingService.getStations().subscribe({
      next: response => this.apply(response),
      error: (err: HttpErrorResponse) => {
        console.error('Ladesaeulen konnten nicht geladen werden:', err);
        if (!silent) {
          this.error = 'Ladesäulen konnten nicht geladen werden.';
        }
      }
    });
  }

  private loadWatches(): void {
    this.watchesRequest?.unsubscribe();
    // Ein Fehler behaelt still den letzten Stand (Muster der uebrigen Tablet-Kacheln).
    this.watchesRequest = this.chargingService.getWatches().subscribe({
      next: watches => { this.watches = watches; },
      error: (err: HttpErrorResponse) => console.error('Lade-Auftraege konnten nicht geladen werden:', err)
    });
  }

  private apply(response: ChargingStationsResponse): void {
    this.loadWatches();
    this.data = response;
    this.error = null;
    this.now = new Date();
    this.renderMap();
    this.reloadChargePoints();
    if (this.detailStationId) {
      this.loadForecast();
    }
  }

  /**
   * Karte einmal anlegen, Ausschnitt nur beim ersten Mal setzen; danach werden nur die
   * Marker ausgetauscht - ein Refresh darf einen gezoomten Blick nicht zuruecksetzen.
   */
  private renderMap(): void {
    const container = this.mapContainer?.nativeElement;
    if (!this.viewInitialized || !container || !this.data?.configured || !this.data.home) {
      return;
    }
    const home: L.LatLngExpression = [this.data.home.lat, this.data.home.lon];
    if (!this.map) {
      this.map = L.map(container, { zoomControl: false });
      // Vor dem ersten fitBounds anmelden, damit schon der Startausschnitt die Liste filtert.
      this.map.on('moveend', () => this.rememberVisibleBounds());
      // Dark Esri tiles, the same base map as the Tesla maps.
      addDarkMapTiles(this.map);
      this.homeLayer = L.layerGroup().addTo(this.map);
      this.markerLayer = L.layerGroup().addTo(this.map);
      const radiusMeters = (this.data.radiusKm ?? 10) * 1000;
      L.circle(home, { radius: radiusMeters, color: 'rgba(255, 255, 255, 0.45)', weight: 1, dashArray: '6 6', fillOpacity: 0.03 }).addTo(this.homeLayer);
      L.marker(home, { icon: homeIcon(), interactive: false }).addTo(this.homeLayer);
      const viewRadiusMeters = initialViewRadiusMeters(this.stations, this.data.radiusKm ?? 10);
      this.map.fitBounds(L.latLng(home).toBounds(viewRadiusMeters * 2), { padding: [8, 8] });
    }
    this.markerLayer!.clearLayers();
    this.markers.clear();
    for (const station of this.stations) {
      const marker = L.marker([station.lat, station.lon], { icon: stationIcon(station, 'pin', this.availabilityOf(station)) })
        .bindPopup(stationPopupText(station, this.now, this.availabilityOf(station)))
        .on('click', () => this.select(station.stationId, { fromMap: true }))
        .addTo(this.markerLayer!);
      this.markers.set(station.stationId, marker);
    }
    // Nach dem Austausch tragen die neuen Pins die Auswahl noch nicht.
    this.applySelectionToMarkers();
  }
}
