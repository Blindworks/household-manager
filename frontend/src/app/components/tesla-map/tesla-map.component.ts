import { AfterViewInit, Component, DestroyRef, ElementRef, OnDestroy, OnInit, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import * as L from 'leaflet';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus, TeslaVehicle } from '../../models/tesla.model';
import {
  TeslaMapPosition,
  teslaMapPosition,
  teslaMarkerHtml,
  teslaParkingLabel,
  teslaPositionAgeLabel
} from '../../shared/tesla-map.util';

/**
 * Map with the last known position of the car (from the regular poll, no extra Tesla request),
 * a heading arrow and "parked since". Reads GET /v1/tesla/vehicle every 60 s like the card;
 * a failed read keeps the last state. Hidden without a configured car.
 *
 * The map container is always in the DOM (hint as overlay), so Leaflet can be built in
 * ngAfterViewInit regardless of when the data arrives.
 */
@Component({
  selector: 'app-tesla-map',
  standalone: true,
  templateUrl: './tesla-map.component.html',
  styleUrls: ['./tesla-map.component.scss'],
  host: { '[hidden]': '!visible' }
})
export class TeslaMapComponent implements OnInit, AfterViewInit, OnDestroy {
  static readonly REFRESH_MS = 60_000;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  status: TeslaStatus | null = null;
  now = new Date();
  private map?: L.Map;
  private marker?: L.Marker;
  private viewReady = false;

  get vehicle(): TeslaVehicle | undefined {
    return this.status?.configured ? this.status.vehicle : undefined;
  }

  get visible(): boolean {
    return !!this.vehicle;
  }

  get position(): TeslaMapPosition | null {
    return teslaMapPosition(this.vehicle);
  }

  /** Saved place (Admin → Tesla) the car is at, if any. */
  get placeName(): string | null {
    return this.vehicle?.place ?? null;
  }

  get parkingLabel(): string | null {
    return teslaParkingLabel(this.vehicle, this.now);
  }

  get positionAgeLabel(): string | null {
    return teslaPositionAgeLabel(this.vehicle, this.now);
  }

  ngOnInit(): void {
    interval(TeslaMapComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getStatus().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(status => {
        this.status = status;
        this.now = new Date();
        // The host becomes visible with the first vehicle; let it lay out before Leaflet measures.
        setTimeout(() => this.renderMap());
      });
  }

  ngAfterViewInit(): void {
    this.viewReady = true;
    this.renderMap();
  }

  ngOnDestroy(): void {
    this.map?.remove();
    this.map = undefined;
    this.marker = undefined;
  }

  /** Builds the map once and afterwards only moves the marker (a rebuild would reload the tiles). */
  private renderMap(): void {
    const position = this.position;
    const container = this.mapContainer?.nativeElement;
    if (!this.viewReady || !position || !container || !this.visible) {
      return;
    }
    const latLng: L.LatLngExpression = [position.latitude, position.longitude];
    const icon = L.divIcon({
      className: 'tesla-marker',
      html: teslaMarkerHtml(position.heading),
      iconSize: [28, 28],
      iconAnchor: [14, 14]
    });
    if (!this.map) {
      // Same look as the map in /tablet/charging: OSM tiles darkened per CSS filter (see SCSS),
      // no zoom buttons (pinch/scroll zoom stays).
      this.map = L.map(container, { zoomControl: false }).setView(latLng, 16);
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap',
        maxZoom: 19
      }).addTo(this.map);
    } else {
      this.map.invalidateSize();
    }
    if (this.marker) {
      this.marker.setLatLng(latLng).setIcon(icon);
    } else {
      this.marker = L.marker(latLng, { icon, keyboard: false }).addTo(this.map);
    }
    this.map.setView(latLng);
  }
}
