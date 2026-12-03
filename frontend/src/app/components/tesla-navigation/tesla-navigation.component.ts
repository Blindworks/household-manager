import { Component, DestroyRef, ElementRef, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subject, catchError, debounceTime, distinctUntilChanged, map, of, switchMap } from 'rxjs';
import * as L from 'leaflet';
import { TeslaService } from '../../services/tesla.service';
import {
  TeslaAddressSuggestion,
  TeslaDestinationPlace,
  TeslaNavigationRequest
} from '../../models/tesla.model';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';

/** Longest address the backend accepts (TeslaDestination.MAX_ADDRESS_LENGTH). */
export const TESLA_MAX_ADDRESS_LENGTH = 300;

/** Shortest input that triggers address suggestions (TeslaAddressSearchService.MIN_QUERY_LENGTH). */
export const ADDRESS_SEARCH_MIN_LENGTH = 3;

/** Pause after the last key stroke before suggestions are fetched. */
export const ADDRESS_SEARCH_DEBOUNCE_MS = 300;

/**
 * Sends a navigation destination to the car: a saved place (Admin → Tesla „Orte“) or an address.
 * While typing, matching addresses are suggested; a picked suggestion is shown on a map (with the
 * car's last known position) and sent as coordinates. Never polls: it shows itself once the Tesla
 * card reported a configured car ({@link TeslaService.statusUpdates$}) and loads the place names
 * once. Each send is one command and wakes the car. Own styles, colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-navigation',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-navigation.component.html',
  styleUrls: ['./tesla-navigation.component.scss']
})
export class TeslaNavigationComponent implements OnInit, OnDestroy {
  readonly maxLength = TESLA_MAX_ADDRESS_LENGTH;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly queries = new Subject<string>();

  configured = false;
  places: TeslaDestinationPlace[] = [];
  address = '';
  suggestions: TeslaAddressSuggestion[] = [];
  searchFailed = false;
  selected: TeslaAddressSuggestion | null = null;
  carPosition: L.LatLngTuple | null = null;
  busy = false;
  sent: string | null = null;
  error: string | null = null;

  private map?: L.Map;

  /** The map container exists only while a suggestion is picked; the map follows it. */
  @ViewChild('mapContainer')
  set mapContainer(ref: ElementRef<HTMLElement> | undefined) {
    if (ref) {
      this.renderMap(ref.nativeElement);
    } else {
      this.removeMap();
    }
  }

  ngOnInit(): void {
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => {
        this.configured = status.configured;
        const car = status.vehicle;
        this.carPosition = car?.latitude != null && car?.longitude != null ? [car.latitude, car.longitude] : null;
      });
    this.service.getDestinationPlaces()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: places => this.places = places, error: () => this.places = [] });
    this.queries
      .pipe(
        map(query => query.trim()),
        debounceTime(ADDRESS_SEARCH_DEBOUNCE_MS),
        distinctUntilChanged(),
        switchMap(query => query.length < ADDRESS_SEARCH_MIN_LENGTH
          ? of({ suggestions: [] as TeslaAddressSuggestion[], failed: false })
          : this.service.searchAddresses(query).pipe(
              map(suggestions => ({ suggestions, failed: false })),
              catchError(() => of({ suggestions: [] as TeslaAddressSuggestion[], failed: true })))),
        takeUntilDestroyed(this.destroyRef))
      .subscribe(result => {
        // A suggestion picked meanwhile wins over late results.
        this.suggestions = this.selected ? [] : result.suggestions;
        this.searchFailed = !this.selected && result.failed;
      });
  }

  ngOnDestroy(): void {
    this.removeMap();
  }

  get canSendAddress(): boolean {
    const trimmed = this.address.trim();
    return !this.busy && trimmed.length > 0 && trimmed.length <= this.maxLength;
  }

  onAddressChange(value: string): void {
    this.address = value;
    if (this.selected && value !== this.selected.label) {
      this.selected = null;
    }
    this.queries.next(value);
  }

  pick(suggestion: TeslaAddressSuggestion): void {
    this.selected = suggestion;
    this.address = suggestion.label;
    this.suggestions = [];
    this.searchFailed = false;
    this.sent = null;
    this.error = null;
    this.showDestination();
  }

  sendPlace(place: TeslaDestinationPlace): void {
    this.send({ placeId: place.id }, place.name);
  }

  sendAddress(): void {
    if (!this.canSendAddress) {
      return;
    }
    this.suggestions = [];
    const picked = this.selected;
    if (picked) {
      this.send({ latitude: picked.latitude, longitude: picked.longitude, name: picked.label }, picked.label);
      return;
    }
    const address = this.address.trim();
    this.send({ address }, address);
  }

  private send(request: TeslaNavigationRequest, label: string): void {
    if (this.busy) {
      return;
    }
    this.busy = true;
    this.sent = null;
    this.error = null;
    this.service.sendDestination(request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.busy = false;
          this.sent = label;
        },
        error: (error: Error) => {
          this.busy = false;
          this.error = error.message;
        }
      });
  }

  private renderMap(container: HTMLElement): void {
    if (this.map) {
      return;
    }
    this.map = L.map(container, { zoomControl: false });
    addDarkMapTiles(this.map);
    this.showDestination();
  }

  /** Destination pin plus car marker; the view fits both, or centres the destination alone. */
  private showDestination(): void {
    const map = this.map;
    const destination = this.selected;
    if (!map || !destination) {
      return;
    }
    map.eachLayer(layer => {
      if (layer instanceof L.Marker) {
        map.removeLayer(layer);
      }
    });
    const target: L.LatLngTuple = [destination.latitude, destination.longitude];
    L.marker(target, {
      keyboard: false,
      icon: L.divIcon({
        className: 'tesla-destination-marker',
        html: '<span class="material-symbols-outlined">location_on</span>',
        iconSize: [36, 36],
        iconAnchor: [18, 34]
      })
    }).addTo(map);
    if (this.carPosition) {
      L.marker(this.carPosition, {
        keyboard: false,
        icon: L.divIcon({ className: 'tesla-marker', html: teslaMarkerHtml(null), iconSize: [28, 28], iconAnchor: [14, 14] })
      }).addTo(map);
      map.fitBounds(L.latLngBounds([target, this.carPosition]), { padding: [36, 36], maxZoom: 16 });
    } else {
      map.setView(target, 15);
    }
    map.invalidateSize();
  }

  private removeMap(): void {
    this.map?.remove();
    this.map = undefined;
  }
}
