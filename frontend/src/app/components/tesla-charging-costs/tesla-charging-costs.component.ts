import { Component, DestroyRef, Input, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, catchError, combineLatest, interval, startWith, switchMap } from 'rxjs';
import { NgxEchartsDirective, provideEchartsCore } from 'ngx-echarts';
import * as echarts from 'echarts/core';
import { BarChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import { CanvasRenderer } from 'echarts/renderers';
import type { EChartsCoreOption } from 'echarts/core';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaChargingCostPeriod, TeslaChargingCosts } from '../../models/tesla-cost.model';
import { formatEuro, formatKm, formatKwh, formatPrice } from '../../shared/tesla-cost.util';
import {
  CHARGING_COST_GROUPS, ChargingCostGroupOption, chargingCostChart, chargingCostHint, chargingCostNotes, currentLabel,
  currentPeriod, formatShare, placeMeta
} from '../../shared/tesla-charging-costs.util';

echarts.use([BarChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer]);

/**
 * Charging costs of the Tesla (page /tesla): cost per week, month or year of the recorded charges, the savings
 * against a combustion car and the places charged at most (price from the charging favorites or Admin → Tesla). Reloads every 10 min, a failed reload keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-charging-costs',
  standalone: true,
  imports: [NgxEchartsDirective],
  providers: [provideEchartsCore({ echarts })],
  templateUrl: './tesla-charging-costs.component.html',
  styleUrls: [
    '../tesla-consumption/tesla-consumption.component.scss',
    '../tesla-cost/tesla-cost.component.scss',
    './tesla-charging-costs.component.scss'
  ]
})
export class TeslaChargingCostsComponent implements OnInit {
  static readonly REFRESH_MS = 600_000;

  private readonly service = inject(TeslaCostService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly group$ = new BehaviorSubject<ChargingCostGroupOption>(CHARGING_COST_GROUPS[1]);

  /** Inside the combined charging card: no own frame and title. */
  @Input() embedded = false;

  readonly groups = CHARGING_COST_GROUPS;
  readonly euro = formatEuro;
  readonly kwh = formatKwh;
  readonly km = formatKm;
  readonly price = formatPrice;
  readonly meta = placeMeta;
  readonly share = formatShare;

  costs: TeslaChargingCosts | null = null;
  error: string | null = null;
  /** Field instead of a method call in the template, otherwise ngx-echarts redraws on every change detection. */
  chartOptions: EChartsCoreOption | null = null;

  get group(): ChargingCostGroupOption {
    return this.group$.value;
  }

  get current(): TeslaChargingCostPeriod | null {
    return this.costs ? currentPeriod(this.costs) : null;
  }

  get currentTitle(): string {
    return currentLabel(this.group.group);
  }

  get hint(): string | null {
    return this.costs ? chargingCostHint(this.costs) : null;
  }

  get notes(): string[] {
    return this.costs ? chargingCostNotes(this.costs) : [];
  }

  ngOnInit(): void {
    combineLatest([this.group$, interval(TeslaChargingCostsComponent.REFRESH_MS).pipe(startWith(0))])
      .pipe(
        switchMap(([option]) => this.service.getChargingCosts(option.group).pipe(catchError((err: Error) => {
          if (!this.costs) {
            this.error = err.message;
          }
          return EMPTY;
        }))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(costs => {
        this.costs = costs;
        this.error = null;
        this.chartOptions = costs.total.sessions > 0 || costs.total.distanceKm > 0
          ? chargingCostChart(costs, this.textColor()) as EChartsCoreOption
          : null;
      });
  }

  selectGroup(option: ChargingCostGroupOption): void {
    if (option !== this.group$.value) {
      this.group$.next(option);
    }
  }

  private textColor(): string {
    const host = document.querySelector('.tesla-page') ?? document.querySelector('.lumina');
    const value = host ? getComputedStyle(host).getPropertyValue('--on-surface-variant').trim() : '';
    return value || '#c0c6d6';
  }
}
