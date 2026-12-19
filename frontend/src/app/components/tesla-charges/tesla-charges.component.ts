import { Component, DestroyRef, ElementRef, Input, OnInit, ViewChild, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import * as L from 'leaflet';
import { teslaMarkerHtml } from '../../shared/tesla-map.util';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { CURRENT_CHARGE_ID, TeslaCharge, TeslaChargeDetail, TeslaChargeStation, TeslaCharges } from '../../models/tesla-charges.model';
import {
  ChargeDetailFact, chargeCostLabel, chargeDayLabel, chargeDetailChart, chargeDetailFacts, chargeFacts, chargePlaceLabel, chargePriceSourceLabel, chargeSocLabel,
  chargeStationLabel, chargeTimeLabel, formatKwh, hasChargeChart
} from '../../shared/tesla-charges.util';
import { kindLabel } from '../../shared/tesla-cost.util';
import { addDarkMapTiles } from '../../shared/dark-map-tiles.util';

echarts.use([LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * Recorded charging sessions of the Tesla (own history, never a Tesla request): period 7/30/90
 * days, totals, one row per session; tapping a row shows the place on a map. Reloads every
 * 5 minutes; a failed reload keeps the last list. The map container is always in the DOM.
 * The selected session shows its charging station; a price stored there (charging favorite) prices every
 * session at that station, and the session's details (charging curve, average power, AC efficiency).
 */
@Component({
  selector: 'app-tesla-charges',
  standalone: true,
  templateUrl: './tesla-charges.component.html',
  styleUrls: ['./tesla-charges.component.scss'],
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })]
})
export class TeslaChargesComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  /** While the car charges the list (and an open detail of the running session) refreshes every minute. */
  static readonly CHARGING_REFRESH_MS = 60_000;
  readonly rangeOptions = [7, 30, 90];

  private readonly service = inject(TeslaChargesService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject(ElementRef<HTMLElement>);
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
  operatorInput = '';
  private stationRequest: Subscription | null = null;

  detail: TeslaChargeDetail | null = null;
  detailFacts: ChargeDetailFact[] = [];
  detailLoading = false;
  detailError: string | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;
  private detailRequest: Subscription | null = null;

  /** Running session first (if any), then the recorded ones. */
  get charges(): TeslaCharge[] {
    const recorded = this.data?.charges ?? [];
    return this.data?.current ? [this.data.current, ...recorded] : recorded;
  }

  readonly currentId = CURRENT_CHARGE_ID;

  get selected(): TeslaCharge | undefined {
    return this.charges.find(c => c.id === this.selectedId);
  }

  ngOnInit(): void {
    this.load();
    let lastLoad = Date.now();
    const timer = setInterval(() => {
      const interval = this.data?.current ? TeslaChargesComponent.CHARGING_REFRESH_MS : TeslaChargesComponent.REFRESH_MS;
      if (Date.now() - lastLoad >= interval - 1000) {
        lastLoad = Date.now();
        this.load();
      }
    }, TeslaChargesComponent.CHARGING_REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
      this.stationRequest?.unsubscribe();
      this.detailRequest?.unsubscribe();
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
    const price = Number(String(this.priceInput).replace(',', '.'));
    if (!this.priceInput || !Number.isFinite(price) || price <= 0 || price > 2) {
      this.stationError = 'Bitte einen Preis zwischen 0 und 2 €/kWh eingeben.';
      return;
    }
    this.storePrice(price, this.noteInput.trim() || null, this.operatorInput.trim() || null);
  }

  removePrice(): void {
    this.storePrice(null, null, null);
  }

  private storePrice(price: number | null, note: string | null, operator: string | null): void {
    const id = this.selectedId;
    if (id === null || this.saving) {
      return;
    }
    this.saving = true;
    this.service.setPrice(id, price, note, operator).subscribe({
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
    this.loadDetail(id);
    setTimeout(() => this.renderPlace());
  }

  private loadStation(id: number | null): void {
    this.stationRequest?.unsubscribe();
    this.station = null;
    this.stationError = null;
    // The running session has no stored row yet: no station or price until it has ended.
    this.stationLoading = id !== null && id !== CURRENT_CHARGE_ID;
    if (id === null || id === CURRENT_CHARGE_ID) {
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

  private loadDetail(id: number | null, keepShown = false): void {
    this.detailRequest?.unsubscribe();
    if (!keepShown) {
      this.detail = null;
      this.detailFacts = [];
      this.chartOptions = null;
    }
    this.detailError = null;
    this.detailLoading = id !== null && !keepShown;
    if (id === null) {
      return;
    }
    this.detailRequest = this.service.getDetail(id).subscribe({
      next: detail => {
        this.detailLoading = false;
        this.applyDetail(detail);
      },
      error: (error: Error) => {
        this.detailLoading = false;
        if (!keepShown) {
          this.detailError = error.message;
        }
      }
    });
  }

  private applyDetail(detail: TeslaChargeDetail): void {
    const charge = this.charges.find(c => c.id === detail.chargeId);
    if (!charge || detail.chargeId !== this.selectedId) {
      return;
    }
    this.detail = detail;
    this.detailFacts = chargeDetailFacts(charge, detail);
    this.chartOptions = hasChargeChart(detail)
      ? chargeDetailChart(charge, detail, this.textColor()) as EChartsCoreOption : null;
  }

  private textColor(): string {
    const value = getComputedStyle(this.host.nativeElement).getPropertyValue('--on-surface-variant').trim();
    return value || '#6b7280';
  }

  private applyStation(station: TeslaChargeStation): void {
    this.station = station;
    this.priceInput = station.pricePerKwh != null ? String(station.pricePerKwh) : '';
    this.noteInput = station.priceNote ?? '';
    this.operatorInput = station.operator ?? '';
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
        } else if (this.selectedId === CURRENT_CHARGE_ID) {
          // The running session grows with every poll; a failed refresh keeps the shown details.
          this.loadDetail(CURRENT_CHARGE_ID, true);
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
