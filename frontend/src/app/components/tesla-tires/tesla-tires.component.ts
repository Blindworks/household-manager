import { Component, DestroyRef, HostBinding, Input, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, Subscription, catchError, interval, startWith, switchMap } from 'rxjs';
import { TeslaPanelHeaderComponent } from '../tesla-panel-header/tesla-panel-header.component';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaTiresService } from '../../services/tesla-tires.service';
import { TeslaTireHistory, TeslaTires } from '../../models/tesla-tires.model';
import {
  TireView,
  formatBar,
  hasAnyPressure,
  recommendedLabel,
  tireHistoryChart,
  tireViews
} from '../../shared/tesla-tires.util';
import { TESLA_MODEL3_TOP_IMAGE } from '../../shared/tesla-openings.util';
import { teslaUpdatedLabel } from '../../shared/tesla-view.util';

echarts.use([LineChart, GridComponent, LegendComponent, MarkAreaComponent, MarkLineComponent, TooltipComponent,
  CanvasRenderer]);

/**
 * Tire pressures of the Tesla: four values around the Model 3 top view (front up, low ones red) and, on demand,
 * the history per tire with recommended pressure, warning threshold and tolerance band.
 * Reads the backend every 60 s (memory only, no Tesla request); hidden until a value exists.
 * A failed refresh keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-tires',
  standalone: true,
  imports: [NgxEchartsDirective, TeslaPanelHeaderComponent],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-tires.component.html',
  styleUrls: ['./tesla-tires.component.scss']
})
export class TeslaTiresComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;
  /** Inside the combined vehicle card: no own frame and header, the parent card shows them. */
  @Input() @HostBinding('class.tesla-embedded') embedded = false;
  readonly rangeOptions = [7, 30, 90];
  /** Same top view as the openings card, rotated in CSS so the front points up. */
  readonly topImage = TESLA_MODEL3_TOP_IMAGE;

  private readonly service = inject(TeslaTiresService);
  private readonly destroyRef = inject(DestroyRef);
  private historyRequest: Subscription | null = null;

  tires: TeslaTires | null = null;
  now = new Date();
  historyOpen = false;
  historyDays = 30;
  history: TeslaTireHistory | null = null;
  historyError: string | null = null;
  historyLoading = false;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  get visible(): boolean {
    return !!this.tires?.configured && hasAnyPressure(this.tires);
  }

  get views(): TireView[] {
    return this.tires ? tireViews(this.tires) : [];
  }

  get anyLow(): boolean {
    return (this.tires?.lowTires.length ?? 0) > 0;
  }

  get recommended(): string | null {
    return this.tires ? recommendedLabel(this.tires.recommendedFront, this.tires.recommendedRear) : null;
  }

  get thresholdLabel(): string {
    return `Warnung unter ${formatBar(this.tires?.lowPressureBar)}`;
  }

  get updatedLabel(): string | null {
    return teslaUpdatedLabel(this.tires?.measuredAt, this.now, 'Gemessen');
  }

  get hasHistoryPoints(): boolean {
    return (this.history?.points.length ?? 0) > 0;
  }

  view(position: string): TireView | undefined {
    return this.views.find(v => v.position === position);
  }

  ngOnInit(): void {
    interval(TeslaTiresComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getTires().pipe(catchError(() => EMPTY))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(tires => {
        this.tires = tires;
        this.now = new Date();
      });
    this.destroyRef.onDestroy(() => this.historyRequest?.unsubscribe());
  }

  toggleHistory(): void {
    this.historyOpen = !this.historyOpen;
    if (this.historyOpen) {
      this.loadHistory();
    }
  }

  setDays(days: number): void {
    if (days === this.historyDays) {
      return;
    }
    this.historyDays = days;
    this.loadHistory();
  }

  private loadHistory(): void {
    this.historyRequest?.unsubscribe();
    this.historyLoading = true;
    this.historyError = null;
    this.historyRequest = this.service.getHistory(this.historyDays).subscribe({
      next: history => {
        this.historyLoading = false;
        this.history = history;
        this.chartOptions = tireHistoryChart(history, this.textColor()) as EChartsCoreOption;
      },
      error: (error: Error) => {
        this.historyLoading = false;
        this.historyError = error.message;
      }
    });
  }

  private textColor(): string {
    const host = document.querySelector('.lumina');
    const value = host ? getComputedStyle(host).getPropertyValue('--on-surface-variant').trim() : '';
    return value || '#c0c6d6';
  }
}
