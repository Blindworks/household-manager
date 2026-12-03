import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import * as L from 'leaflet';
import { TeslaService } from '../../services/tesla.service';
import { TeslaChargingSite, TeslaNearbyCharging } from '../../models/tesla.model';
import {
  chargingSiteAvailability,
  chargingSiteKey,
  chargingSiteTone,
  formatFetchedAt,
  formatSiteDistance
} from '../../shared/tesla-nearby-charging.util';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';

/**
 * Superchargers and destination chargers near the car, straight from Tesla. Never polls: the list
 * is fetched only when the user taps „Suchen“ (one billed request, may wake the car). Tapping a
 * site shows it on a map below the list (tap again hides it); only the arrow button on the right
 * sends it as navigation destination (one command). The map container is always in the DOM. Shows itself once the Tesla card
 * reported a configured car ({@link TeslaService.statusUpdates$}). Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-nearby-charging',
  standalone: true,
  templateUrl: './tesla-nearby-charging.component.html',
  styleUrls: ['./tesla-nearby-charging.component.scss']
})
export class TeslaNearbyChargingComponent implements OnInit {
  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  readonly tone = chargingSiteTone;
  readonly availability = chargingSiteAvailability;
  readonly distance = formatSiteDistance;
  readonly key = chargingSiteKey;

  configured = false;
  loading = false;
  result: TeslaNearbyCharging | null = null;
  loadError: string | null = null;
  sendingKey: string | null = null;
  sent: string | null = null;
  sendError: string | null = null;
  selectedKey: string | null = null;

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;
  private map?: L.Map;
  private layer?: L.LayerGroup;

  ngOnInit(): void {
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => this.configured = status.configured);
    this.destroyRef.onDestroy(() => this.map?.remove());
  }

  get selectedSite(): TeslaChargingSite | null {
    return this.result?.sites.find(site => chargingSiteKey(site) === this.selectedKey) ?? null;
  }

  select(site: TeslaChargingSite): void {
    const key = chargingSiteKey(site);
    this.selectedKey = this.selectedKey === key ? null : key;
    setTimeout(() => this.renderMap());
  }

  get fetchedLabel(): string {
    return this.result ? formatFetchedAt(this.result.fetchedAt) : '';
  }

  search(): void {
    if (this.loading) {
      return;
    }
    this.loading = true;
    this.loadError = null;
    this.service.findNearbyCharging()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.loading = false;
          this.result = result;
          if (this.selectedKey !== null && !this.selectedSite) {
            this.selectedKey = null;
          }
          setTimeout(() => this.renderMap());
        },
        error: (error: Error) => {
          this.loading = false;
          this.loadError = error.message;
        }
      });
  }

  navigate(site: TeslaChargingSite): void {
    if (this.sendingKey !== null) {
      return;
    }
    this.sendingKey = chargingSiteKey(site);
    this.sent = null;
    this.sendError = null;
    this.service.sendDestination({ latitude: site.latitude, longitude: site.longitude, name: site.name })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.sendingKey = null;
          this.sent = site.name;
        },
        error: (error: Error) => {
          this.sendingKey = null;
          this.sendError = error.message;
        }
      });
  }

  private renderMap(): void {
    const container = this.mapContainer?.nativeElement;
    const site = this.selectedSite;
    if (!container || !site) {
      return;
    }
    if (!this.map) {
      this.map = L.map(container, { zoomControl: false });
      addDarkMapTiles(this.map);
      this.layer = L.layerGroup().addTo(this.map);
    }
    this.map.invalidateSize();
    this.layer!.clearLayers();
    const icon = L.divIcon({
      className: 'tesla-nearby-marker',
      html: `<span class="material-symbols-outlined">${site.kind === 'SUPERCHARGER' ? 'bolt' : 'ev_charger'}</span>`,
      iconSize: [30, 30],
      iconAnchor: [15, 15]
    });
    const position = L.latLng(site.latitude, site.longitude);
    L.marker(position, { icon, keyboard: false }).addTo(this.layer!);
    this.map.setView(position, 16);
  }
}
