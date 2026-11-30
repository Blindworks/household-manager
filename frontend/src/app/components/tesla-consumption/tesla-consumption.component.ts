import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, catchError, combineLatest, interval, startWith, switchMap } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { BarChart, LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaConsumptionService } from '../../services/tesla-consumption.service';
import { TeslaConsumption } from '../../models/tesla-consumption.model';
import {
  CONSUMPTION_RANGES, ConsumptionRange, bandLabel, bandWidth, basisNote, consumptionChart, consumptionHint, formatValue
} from '../../shared/tesla-consumption.util';

echarts.use([BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * Consumption of the Tesla (page /tesla): Wh/km and km per day, week or month and by outside
 * temperature, derived by the backend from recorded drives. Range selectable, not stored. Reloads
 * every 10 min, a failed reload keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-consumption',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-consumption.component.html',
  styleUrls: ['./tesla-consumption.component.scss']
})
export class TeslaConsumptionComponent implements OnInit {
  static readonly REFRESH_MS = 600_000;

  private readonly service = inject(TeslaConsumptionService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly range$ = new BehaviorSubject<ConsumptionRange>(CONSUMPTION_RANGES[0]);

  readonly ranges = CONSUMPTION_RANGES;
  readonly value = formatValue;
  readonly band = bandLabel;
  readonly width = bandWidth;

  consumption: TeslaConsumption | null = null;
  error: string | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  get range(): ConsumptionRange {
    return this.range$.value;
  }

  get hint(): string | null {
    return this.consumption ? consumptionHint(this.consumption) : null;
  }

  get note(): string | null {
    return this.consumption?.energyBasis ? basisNote(this.consumption) : null;
  }

  ngOnInit(): void {
    combineLatest([this.range$, interval(TeslaConsumptionComponent.REFRESH_MS).pipe(startWith(0))])
      .pipe(
        switchMap(([range]) => this.service.getConsumption(range.days, range.group).pipe(catchError((err: Error) => {
          if (!this.consumption) {
            this.error = err.message;
          }
          return EMPTY;
        }))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(consumption => {
        this.consumption = consumption;
        this.error = null;
        this.chartOptions = consumption.periods.length
          ? consumptionChart(consumption, this.textColor()) as EChartsCoreOption
          : null;
      });
  }

  selectRange(range: ConsumptionRange): void {
    if (range !== this.range$.value) {
      this.range$.next(range);
    }
  }

  private textColor(): string {
    const host = document.querySelector('.tesla-page') ?? document.querySelector('.lumina');
    const value = host ? getComputedStyle(host).getPropertyValue('--on-surface-variant').trim() : '';
    return value || '#c0c6d6';
  }
}
