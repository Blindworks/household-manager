import { Component, DestroyRef, ElementRef, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';
import { TeslaDrivesService } from '../../services/tesla-drives.service';
import { TeslaDrive, TeslaDriveDetail, TeslaDrives } from '../../models/tesla-drives.model';
import {
  DriveDetailFact, driveDayLabel, driveDetailChart, driveDetailFacts, driveFacts, driveRouteLabel, driveTimeLabel,
  formatKm, hasDriveChart
} from '../../shared/tesla-drives.util';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';

echarts.use([LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * Recorded drives of the Tesla (own history, never a Tesla request): period 7/30/90 days, totals,
 * one row per drive; tapping a row shows its details (addresses, duration, energy, temperatures, speed and
 * battery during the drive) and its route on a map. Reloads every 5 minutes; a failed
 * reload keeps the last list. The map container is always in the DOM so Leaflet can measure it.
 */
@Component({
  selector: 'app-tesla-drives',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-drives.component.html',
  styleUrls: ['./tesla-drives.component.scss']
})
export class TeslaDrivesComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  readonly rangeOptions = [7, 30, 90];

  private readonly service = inject(TeslaDrivesService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject(ElementRef<HTMLElement>);
  private request: Subscription | null = null;
  private detailRequest: Subscription | null = null;
  private addressRequest: Subscription | null = null;
  private map?: L.Map;
  private layer?: L.LayerGroup;

  @ViewChild('mapContainer') private mapContainer?: ElementRef<HTMLDivElement>;

  days = 30;
  data: TeslaDrives | null = null;
  error: string | null = null;
  loading = false;
  selectedId: number | null = null;
  detail: TeslaDriveDetail | null = null;
  detailFacts: DriveDetailFact[] = [];
  detailError: string | null = null;
  detailLoading = false;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  readonly formatKm = formatKm;
  readonly dayLabel = driveDayLabel;
  readonly timeLabel = driveTimeLabel;
  readonly routeLabel = driveRouteLabel;
  readonly facts = driveFacts;

  get drives(): TeslaDrive[] {
    return this.data?.drives ?? [];
  }

  get selected(): TeslaDrive | undefined {
    return this.drives.find(d => d.id === this.selectedId);
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaDrivesComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
      this.detailRequest?.unsubscribe();
      this.addressRequest?.unsubscribe();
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

  toggle(drive: TeslaDrive): void {
    this.select(this.selectedId === drive.id ? null : drive.id);
  }

  private select(id: number | null): void {
    this.selectedId = id;
    this.loadDetail(id);
    setTimeout(() => this.renderRoute());
  }

  private loadDetail(id: number | null): void {
    this.detailRequest?.unsubscribe();
    this.detailRequest = null;
    this.addressRequest?.unsubscribe();
    this.addressRequest = null;
    this.detail = null;
    this.detailFacts = [];
    this.chartOptions = null;
    this.detailError = null;
    this.detailLoading = id !== null;
    if (id === null) {
      return;
    }
    this.detailRequest = this.service.getDrive(id).subscribe({
      next: detail => {
        this.detailLoading = false;
        this.detail = detail;
        this.detailFacts = driveDetailFacts(detail);
        this.chartOptions = hasDriveChart(detail)
          ? driveDetailChart(detail, this.textColor()) as EChartsCoreOption : null;
        this.loadAddresses(id);
      },
      error: (error: Error) => {
        this.detailLoading = false;
        this.detailError = error.message;
      }
    });
  }

  /** Addresses come after the details; a failure just leaves them out. */
  private loadAddresses(id: number): void {
    this.addressRequest = this.service.getDriveAddresses(id).subscribe({
      next: addresses => {
        if (this.detail && this.selectedId === id) {
          this.detail = { ...this.detail, ...addresses };
        }
      },
      error: () => undefined
    });
  }

  private textColor(): string {
    const value = getComputedStyle(this.host.nativeElement).getPropertyValue('--on-surface-variant').trim();
    return value || '#6b7280';
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getDrives(this.days).subscribe({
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

  private renderRoute(): void {
    const drive = this.selected;
    const container = this.mapContainer?.nativeElement;
    if (!drive || !container || drive.route.length === 0) {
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
    const points = drive.route.map(([lat, lon]) => L.latLng(lat, lon));
    L.polyline(points, { color: '#e82127', weight: 4, dashArray: drive.observed ? undefined : '6 8' })
      .addTo(this.layer!);
    L.circleMarker(points[0], { radius: 6, color: '#fff', fillColor: '#2e7d32', fillOpacity: 1, weight: 2 })
      .addTo(this.layer!);
    // End of the drive as the red Tesla marker of the location map.
    const endIcon = L.divIcon({ className: 'tesla-marker', html: teslaMarkerHtml(null), iconSize: [28, 28], iconAnchor: [14, 14] });
    L.marker(points[points.length - 1], { icon: endIcon, keyboard: false }).addTo(this.layer!);
    if (points.length === 1) {
      this.map.setView(points[0], 15);
    } else {
      this.map.fitBounds(L.latLngBounds(points), { padding: [24, 24], maxZoom: 16 });
    }
  }
}
