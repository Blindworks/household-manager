import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, catchError, combineLatest, interval, startWith, switchMap } from 'rxjs';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaCostForecast } from '../../models/tesla-cost.model';
import {
  BucketShare, COMPARISON_PERIODS, COST_RANGES, ComparisonBars, ComparisonPeriod, CostRange, bucketPrice, bucketShares,
  comparisonBars, costCaption, costFacts, costHint, formatEuro, formatKwh, formatPercent, missingPriceNote, periodCost
} from '../../shared/tesla-cost.util';

/**
 * Charging cost forecast of the Tesla (page /tesla): cost of the recorded charges of the last 30 or 90
 * days, scaled to a month, a year and five years. Only the cost, the savings and two comparison bars are
 * visible; where the car was charged and how it is calculated sit behind "Details". Reloads every 10 min, a failed reload keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-cost',
  standalone: true,
  imports: [NgTemplateOutlet],
  templateUrl: './tesla-cost.component.html',
  styleUrls: ['../tesla-consumption/tesla-consumption.component.scss', './tesla-cost.component.scss']
})
export class TeslaCostComponent implements OnInit {
  static readonly REFRESH_MS = 600_000;

  private readonly service = inject(TeslaCostService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly range$ = new BehaviorSubject<CostRange>(COST_RANGES[0]);

  readonly ranges = COST_RANGES;
  readonly euro = formatEuro;
  readonly kwh = formatKwh;
  readonly percent = formatPercent;
  readonly periods = COMPARISON_PERIODS;
  readonly price = bucketPrice;

  forecast: TeslaCostForecast | null = null;
  error: string | null = null;
  /** Period of all visible figures, a view filter only. */
  period: ComparisonPeriod = COMPARISON_PERIODS[0];

  get range(): CostRange {
    return this.range$.value;
  }

  get hint(): string | null {
    return this.forecast ? costHint(this.forecast) : null;
  }

  get bars(): ComparisonBars | null {
    return this.forecast ? comparisonBars(this.forecast, this.period) : null;
  }

  get cost(): number | undefined {
    return this.forecast ? periodCost(this.forecast, this.period) : undefined;
  }

  get caption(): string {
    return this.forecast ? costCaption(this.forecast, this.period) : '';
  }

  get missingPrice(): string | null {
    return this.forecast ? missingPriceNote(this.forecast) : null;
  }

  get shares(): BucketShare[] {
    return this.forecast ? bucketShares(this.forecast) : [];
  }

  get stackLabel(): string {
    return this.shares.map(s => `${s.label} ${formatPercent(s.percent)}`).join(', ');
  }

  get facts(): string[] {
    return this.forecast ? costFacts(this.forecast) : [];
  }

  ngOnInit(): void {
    combineLatest([this.range$, interval(TeslaCostComponent.REFRESH_MS).pipe(startWith(0))])
      .pipe(
        switchMap(([range]) => this.service.getForecast(range.days).pipe(catchError((err: Error) => {
          if (!this.forecast) {
            this.error = err.message;
          }
          return EMPTY;
        }))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(forecast => {
        this.forecast = forecast;
        this.error = null;
      });
  }

  selectRange(range: CostRange): void {
    if (range !== this.range$.value) {
      this.range$.next(range);
    }
  }
}
