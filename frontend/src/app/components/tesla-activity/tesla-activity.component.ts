import { Component, DestroyRef, ElementRef, OnInit, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaActivityService } from '../../services/tesla-activity.service';
import { TeslaActivity, TeslaActivitySegment } from '../../models/tesla-activity.model';
import { formatDuration } from '../../shared/tesla-charges.util';
import {
  ACTIVITY_ICONS, ACTIVITY_LABELS, ACTIVITY_RANGES, activityBatteryChart, activitySummary, isEmptyActivity,
  segmentFacts, segmentTitle, segmentWidth
} from '../../shared/tesla-activity.util';

echarts.use([LineChart, GridComponent, TooltipComponent, CanvasRenderer]);

/**
 * Activity timeline of the Tesla (Tessie "Aktivität"), own history only (never a Tesla request):
 * a coloured bar of driving, charging, parked and "no data" over 24 h … 30 days, time per kind,
 * and the battery level at the recorded points. Tapping a piece of the bar shows its details.
 * Reloads every 5 minutes; a failed reload keeps the last state.
 */
@Component({
  selector: 'app-tesla-activity',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-activity.component.html',
  styleUrls: ['./tesla-activity.component.scss']
})
export class TeslaActivityComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;
  readonly ranges = ACTIVITY_RANGES;
  readonly labels = ACTIVITY_LABELS;
  readonly icons = ACTIVITY_ICONS;
  readonly formatDuration = formatDuration;
  readonly segmentTitle = segmentTitle;
  readonly segmentFacts = segmentFacts;

  private readonly service = inject(TeslaActivityService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject(ElementRef<HTMLElement>);
  private request: Subscription | null = null;

  hours = 24;
  data: TeslaActivity | null = null;
  error: string | null = null;
  loading = false;
  selectedIndex: number | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  get selected(): TeslaActivitySegment | null {
    return this.selectedIndex === null ? null : this.data?.segments[this.selectedIndex] ?? null;
  }

  get empty(): boolean {
    return !!this.data && isEmptyActivity(this.data);
  }

  get summary(): string {
    return this.data ? activitySummary(this.data) : '';
  }

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaActivityComponent.REFRESH_MS);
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

  width(segment: TeslaActivitySegment): number {
    return this.data ? segmentWidth(segment, this.data) : 0;
  }

  select(index: number): void {
    this.selectedIndex = this.selectedIndex === index ? null : index;
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getActivity(this.hours).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
        // The bar is rebuilt on every reload; an index would point at another piece.
        this.selectedIndex = null;
        this.chartOptions = data.battery.length > 1
          ? activityBatteryChart(data, this.textColor()) as EChartsCoreOption
          : null;
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }

  private textColor(): string {
    const value = getComputedStyle(this.host.nativeElement).getPropertyValue('--on-surface-variant').trim();
    return value || '#c0c6d6';
  }
}
