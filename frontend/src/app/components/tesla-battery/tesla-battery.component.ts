import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, interval, startWith, switchMap } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { ScatterChart } from 'echarts/charts';
import { GridComponent, LegendComponent, MarkLineComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaBatteryService } from '../../services/tesla-battery.service';
import { TeslaBattery } from '../../models/tesla-battery.model';
import { basisLabel, batteryChart, batteryHint, formatNumber, healthBarWidth, healthTone } from '../../shared/tesla-battery.util';

echarts.use([ScatterChart, GridComponent, LegendComponent, MarkLineComponent, TooltipComponent, CanvasRenderer]);

/**
 * Battery health of the Tesla (page /tesla): health and degradation against the original values
 * from Admin → Tesla, current capacity and max range, cycles and energy charged, chart per charge.
 * Derived by the backend from recorded charges; reloads every 10 min, a failed reload keeps the
 * last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-battery',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-battery.component.html',
  styleUrls: ['./tesla-battery.component.scss']
})
export class TeslaBatteryComponent implements OnInit {
  static readonly REFRESH_MS = 600_000;

  private readonly service = inject(TeslaBatteryService);
  private readonly destroyRef = inject(DestroyRef);

  battery: TeslaBattery | null = null;
  error: string | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  readonly format = formatNumber;

  get tone(): string {
    return healthTone(this.battery?.healthPercent);
  }

  get barWidth(): number {
    return healthBarWidth(this.battery?.healthPercent);
  }

  get hint(): string | null {
    return this.battery ? batteryHint(this.battery) : null;
  }

  get basis(): string | null {
    return this.battery ? basisLabel(this.battery) : null;
  }

  ngOnInit(): void {
    interval(TeslaBatteryComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => this.service.getBattery().pipe(catchError((err: Error) => {
          if (!this.battery) {
            this.error = err.message;
          }
          return EMPTY;
        }))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(battery => {
        this.battery = battery;
        this.error = null;
        this.chartOptions = battery.points.length
          ? batteryChart(battery, this.textColor()) as EChartsCoreOption
          : null;
      });
  }

  private textColor(): string {
    const host = document.querySelector('.tesla-page') ?? document.querySelector('.lumina');
    const value = host ? getComputedStyle(host).getPropertyValue('--on-surface-variant').trim() : '';
    return value || '#c0c6d6';
  }
}
