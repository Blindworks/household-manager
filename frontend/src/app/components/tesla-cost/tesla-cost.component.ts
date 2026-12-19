import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, catchError, combineLatest, interval, startWith, switchMap } from 'rxjs';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaCostForecast } from '../../models/tesla-cost.model';
import {
  BucketShare, COMPARISON_PERIODS, COST_RANGES, ComparisonBars, ComparisonPeriod, CostRange, basisNote, bucketPrice,
  bucketShares, comparisonBars, consumptionLine, drivenLine, costHint, formatEuro, formatKm, formatKwh, formatPercent,
  fuelPriceLine, missingPriceNote
} from '../../shared/tesla-cost.util';

/**
 * Charging cost forecast of the Tesla (page /tesla): cost of the recorded charges of the last 30 or 90
 * days, split into home / Supercharger / on the road, scaled to a month, a year and five years. Reloads
 * every 10 min, a failed reload keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-cost',
  standalone: true,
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
  readonly km = formatKm;
  readonly percent = formatPercent;
  readonly periods = COMPARISON_PERIODS;
  readonly price = bucketPrice;
  readonly consumption = consumptionLine;
  readonly fuelPrice = fuelPriceLine;

  forecast: TeslaCostForecast | null = null;
  error: string | null = null;
  /** Period of the comparison bars, a view filter only. */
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

  /** Kilometres driven in the window, the basis of the "Gefahren" comparison. */
  get driven(): string | null {
    return this.forecast ? drivenLine(this.forecast) : null;
  }

  get shares(): BucketShare[] {
    return this.forecast ? bucketShares(this.forecast) : [];
  }

  get stackLabel(): string {
    return this.shares.map(s => `${s.label} ${formatPercent(s.percent)}`).join(', ');
  }

  get notes(): string[] {
    if (!this.forecast) {
      return [];
    }
    return [basisNote(this.forecast), missingPriceNote(this.forecast)].filter((n): n is string => !!n);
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
