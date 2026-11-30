import { Component, DestroyRef, ElementRef, OnInit, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaStatesService } from '../../services/tesla-states.service';
import { TeslaStates, TeslaStateSegment } from '../../models/tesla-states.model';
import { formatDuration } from '../../shared/tesla-charges.util';
import { ACTIVITY_RANGES, activityTimeLabel } from '../../shared/tesla-activity.util';
import {
  STATE_ICONS, STATE_LABELS, STATE_METRICS, StateMetric, currentState, hasMetric, stateMetricChart,
  stateSegmentFacts, stateSegmentTitle, stateSegmentWidth
} from '../../shared/tesla-states.util';

echarts.use([LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * State history of the Tesla (Tessie "historical states"), own history only (never a Tesla
 * request): a bar of driving, charging, awake, asleep and "no data" from the stored reads, time
 * per state, and a chart of one key value (battery, range, temperatures, power, speed, odometer).
 * Reloads every 5 minutes; a failed reload keeps the last state.
 */
@Component({
  selector: 'app-tesla-states',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-states.component.html',
  styleUrls: ['./tesla-states.component.scss']
})
export class TeslaStatesComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  readonly ranges = ACTIVITY_RANGES;
  readonly labels = STATE_LABELS;
  readonly icons = STATE_ICONS;
  readonly formatDuration = formatDuration;
  readonly timeLabel = activityTimeLabel;

  private readonly service = inject(TeslaStatesService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject(ElementRef<HTMLElement>);
  private request: Subscription | null = null;

  hours = 24;
  metric: StateMetric = 'battery';
  data: TeslaStates | null = null;
  error: string | null = null;
  loading = false;
  selectedIndex: number | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;
  metrics: { key: StateMetric; label: string }[] = [];

  get selected(): TeslaStateSegment | null {
    return this.selectedIndex === null ? null : this.data?.segments[this.selectedIndex] ?? null;
  }

  get current(): TeslaStateSegment | null {
    return this.data ? currentState(this.data) : null;
  }

  get empty(): boolean {
    return !!this.data && this.data.segments.every(segment => segment.kind === 'UNKNOWN');
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaStatesComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
    });
  }

  setHours(hours: number): void {
    if (hours === this.hours) {
      return;
    }
    this.hours = hours;
    this.data = null;
    this.chartOptions = null;
    this.selectedIndex = null;
    this.load();
  }

  setMetric(metric: StateMetric): void {
    this.metric = metric;
    this.buildChart();
  }

  width(segment: TeslaStateSegment): number {
    return this.data ? stateSegmentWidth(segment, this.data) : 0;
  }

  title(segment: TeslaStateSegment): string {
    return this.data ? stateSegmentTitle(segment, this.data) : '';
  }

  facts(segment: TeslaStateSegment): string[] {
    return this.data ? stateSegmentFacts(segment, this.data) : [];
  }

  select(index: number): void {
    this.selectedIndex = this.selectedIndex === index ? null : index;
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getStates(this.hours).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
        // The bar is rebuilt on every reload; an index would point at another piece.
        this.selectedIndex = null;
        this.metrics = STATE_METRICS.filter(m => hasMetric(data, m.key));
        if (this.metrics.length && !this.metrics.some(m => m.key === this.metric)) {
          this.metric = this.metrics[0].key;
        }
        this.buildChart();
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }

  private buildChart(): void {
    this.chartOptions = this.data && hasMetric(this.data, this.metric)
      ? stateMetricChart(this.data, this.metric, this.textColor()) as EChartsCoreOption
      : null;
  }

  private textColor(): string {
    const value = getComputedStyle(this.host.nativeElement).getPropertyValue('--on-surface-variant').trim();
    return value || '#c0c6d6';
  }
}
