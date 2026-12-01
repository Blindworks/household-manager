import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaCharge, TeslaCharges } from '../../models/tesla-charges.model';
import {
  chargeDayLabel, chargeFacts, chargePlaceLabel, chargeSocLabel, chargeTimeLabel, formatKwh
} from '../../shared/tesla-charges.util';

/**
 * Recorded charging sessions of the Tesla (own history, never a Tesla request): period 7/30/90
 * days, totals, one row per session; tapping a row shows the place on a map. Reloads every
 * 5 minutes; a failed reload keeps the last list. The map container is always in the DOM.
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

  private select(id: number | null): void {
    this.selectedId = id;
    setTimeout(() => this.renderPlace());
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
      // Same look as the location map: dark tiles (SCSS), no zoom buttons (pinch/scroll zoom stays).
      this.map = L.map(container, { zoomControl: false });
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap',
        maxZoom: 19
      }).addTo(this.map);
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
