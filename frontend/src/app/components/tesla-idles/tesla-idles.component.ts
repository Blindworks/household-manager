import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';
import { TeslaIdlesService } from '../../services/tesla-idles.service';
import { TeslaIdle, TeslaIdles } from '../../models/tesla-idles.model';
import { formatDuration } from '../../shared/tesla-charges.util';
import {
  formatBatteryLost, idleDayLabel, idleFacts, idleMeasuredNote, idlePlaceLabel, idleSocLabel, idleTimeLabel
} from '../../shared/tesla-idles.util';

/**
 * Recorded parking periods (phantom drain) of the Tesla, own history only (never a Tesla request):
 * the running period first, then period 7/30/90 days with totals; tapping a row shows the place on
 * a map. Reloads every 5 minutes; a failed reload keeps the last list. The map container is always
 * in the DOM.
 */
@Component({
  selector: 'app-tesla-idles',
  standalone: true,
  templateUrl: './tesla-idles.component.html',
  styleUrls: ['./tesla-idles.component.scss']
})
export class TeslaIdlesComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  static readonly CURRENT_KEY = 'current';
  readonly rangeOptions = [7, 30, 90];

  private readonly service = inject(TeslaIdlesService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;
  private map?: L.Map;
  private layer?: L.LayerGroup;

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  days = 30;
  data: TeslaIdles | null = null;
  error: string | null = null;
  loading = false;
  selectedKey: string | null = null;

  readonly formatDuration = formatDuration;
  readonly formatBatteryLost = formatBatteryLost;
  readonly dayLabel = idleDayLabel;
  readonly timeLabel = idleTimeLabel;
  readonly placeLabel = idlePlaceLabel;
  readonly socLabel = idleSocLabel;
  readonly facts = idleFacts;
  readonly measuredNote = idleMeasuredNote;

  /** The running period first, then the finished ones. */
  get rows(): TeslaIdle[] {
    if (!this.data) {
      return [];
    }
    return this.data.current ? [this.data.current, ...this.data.idles] : this.data.idles;
  }

  get selected(): TeslaIdle | undefined {
    return this.rows.find(idle => this.keyOf(idle) === this.selectedKey);
  }

  keyOf(idle: TeslaIdle): string {
    return idle.id == null ? TeslaIdlesComponent.CURRENT_KEY : String(idle.id);
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaIdlesComponent.REFRESH_MS);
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

  toggle(idle: TeslaIdle): void {
    const key = this.keyOf(idle);
    this.select(this.selectedKey === key ? null : key);
  }

  private select(key: string | null): void {
    this.selectedKey = key;
    setTimeout(() => this.renderPlace());
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getIdles(this.days).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
        if (this.selectedKey !== null && !this.selected) {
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
    const idle = this.selected;
    const container = this.mapContainer?.nativeElement;
    if (!idle || !container || idle.latitude == null || idle.longitude == null) {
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
    const point = L.latLng(idle.latitude, idle.longitude);
    // Red Tesla marker of the location map.
    const icon = L.divIcon({ className: 'tesla-marker', html: teslaMarkerHtml(null), iconSize: [28, 28], iconAnchor: [14, 14] });
    L.marker(point, { icon, keyboard: false }).addTo(this.layer!);
    this.map.setView(point, 16);
  }
}
