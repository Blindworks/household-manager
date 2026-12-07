import { Component, DestroyRef, ElementRef, Input, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaCharge, TeslaChargeStation, TeslaCharges } from '../../models/tesla-charges.model';
import {
  chargeCostLabel, chargeDayLabel, chargeFacts, chargePlaceLabel, chargePriceSourceLabel, chargeSocLabel,
  chargeStationLabel, chargeTimeLabel, formatKwh
} from '../../shared/tesla-charges.util';
import { kindLabel } from '../../shared/tesla-cost.util';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';

/**
 * Recorded charging sessions of the Tesla (own history, never a Tesla request): period 7/30/90
 * days, totals, one row per session; tapping a row shows the place on a map. Reloads every
 * 5 minutes; a failed reload keeps the last list. The map container is always in the DOM.
 * The selected session shows its charging station; a price stored there (charging favorite) prices every
 * session at that station.
 */
@Component({
  selector: 'app-tesla-charges',
  standalone: true,
  templateUrl: './tesla-charges.component.html',
  styleUrls: ['./tesla-charges.component.scss']
})
export class TeslaChargesComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  readonly rangeOptions = [7, 30, 90];

  private readonly service = inject(TeslaChargesService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;
  private map?: L.Map;
  private layer?: L.LayerGroup;

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  /** Inside the combined charging card: no own frame and title. */
  @Input() embedded = false;

  days = 30;
  data: TeslaCharges | null = null;
  error: string | null = null;
  loading = false;
  selectedId: number | null = null;

  readonly formatKwh = formatKwh;
  readonly dayLabel = chargeDayLabel;
  readonly timeLabel = chargeTimeLabel;
  readonly placeLabel = chargePlaceLabel;
  readonly socLabel = chargeSocLabel;
  readonly facts = chargeFacts;
  readonly costLabel = chargeCostLabel;
  readonly priceSourceLabel = chargePriceSourceLabel;
  readonly stationLabel = chargeStationLabel;
  readonly kindLabel = kindLabel;

  station: TeslaChargeStation | null = null;
  stationLoading = false;
  stationError: string | null = null;
  saving = false;
  priceInput = '';
  noteInput = '';
  nameInput = '';
  private stationRequest: Subscription | null = null;

  get charges(): TeslaCharge[] {
    return this.data?.charges ?? [];
  }

  get selected(): TeslaCharge | undefined {
    return this.charges.find(c => c.id === this.selectedId);
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaChargesComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
      this.stationRequest?.unsubscribe();
      this.map?.remove();
    });
  }

  setDays(days: number): void {
    if (days === this.days) {
      return;
    }
    this.days = days;
    this.data = null;
    this.select(null);
    this.load();
  }

  toggle(charge: TeslaCharge): void {
    this.select(this.selectedId === charge.id ? null : charge.id);
  }

  savePrice(event: Event): void {
    event.preventDefault();
    if (!String(this.priceInput).trim() && this.nameInput.trim() && this.station?.pricePerKwh == null) {
      this.storePrice(null, null);
      return;
    }
    const price = Number(String(this.priceInput).replace(',', '.'));
    if (!this.priceInput || !Number.isFinite(price) || price <= 0 || price > 2) {
      this.stationError = 'Bitte einen Preis zwischen 0 und 2 €/kWh eingeben.';
      return;
    }
    this.storePrice(price, this.noteInput.trim() || null);
  }

  removePrice(): void {
    this.storePrice(null, null);
  }

  private storePrice(price: number | null, note: string | null): void {
    const id = this.selectedId;
    if (id === null || this.saving) {
      return;
    }
    this.saving = true;
    this.service.setPrice(id, price, note, this.nameInput.trim() || null).subscribe({
      next: station => {
        this.saving = false;
        this.stationError = null;
        this.applyStation(station);
        this.load();
      },
      error: (error: Error) => {
        this.saving = false;
        this.stationError = error.message;
      }
    });
  }

  private select(id: number | null): void {
    this.selectedId = id;
    this.loadStation(id);
    setTimeout(() => this.renderPlace());
  }

  private loadStation(id: number | null): void {
    this.stationRequest?.unsubscribe();
    this.station = null;
    this.stationError = null;
    this.stationLoading = id !== null;
    if (id === null) {
      return;
    }
    this.stationRequest = this.service.getStation(id).subscribe({
      next: station => {
        this.stationLoading = false;
        this.applyStation(station);
      },
      error: (error: Error) => {
        this.stationLoading = false;
        this.stationError = error.message;
      }
    });
  }

  private applyStation(station: TeslaChargeStation): void {
    this.station = station;
    this.priceInput = station.pricePerKwh != null ? String(station.pricePerKwh) : '';
    this.noteInput = station.priceNote ?? '';
    this.nameInput = station.favorite ? station.name ?? '' : '';
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getCharges(this.days).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
        if (this.selectedId !== null && !this.selected) {
          this.select(null);
        }
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }

  private renderPlace(): void {
    const charge = this.selected;
    const container = this.mapContainer?.nativeElement;
    if (!charge || !container || charge.latitude == null || charge.longitude == null) {
      return;
    }
    if (!this.map) {
      // Same look as the location map: dark Esri tiles, no zoom buttons (pinch/scroll zoom stays).
      this.map = L.map(container, { zoomControl: false });
      addDarkMapTiles(this.map);
      this.layer = L.layerGroup().addTo(this.map);
    }
    this.map.invalidateSize();
    this.layer!.clearLayers();
    const point = L.latLng(charge.latitude, charge.longitude);
    // Red Tesla marker of the location map.
    const icon = L.divIcon({ className: 'tesla-marker', html: teslaMarkerHtml(null), iconSize: [28, 28], iconAnchor: [14, 14] });
    L.marker(point, { icon, keyboard: false }).addTo(this.layer!);
    this.map.setView(point, 16);
  }
}
