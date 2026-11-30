import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { BehaviorSubject, EMPTY, catchError, combineLatest, interval, startWith, switchMap } from 'rxjs';
import { TeslaRealRangeService } from '../../services/tesla-real-range.service';
import { TeslaRealRange } from '../../models/tesla-real-range.model';
import {
  REAL_RANGE_BASES, RealRangeBasis, consumptionNote, efficiencyTone, formatKm, formatPercent, realRangeHint
} from '../../shared/tesla-real-range.util';

/**
 * Real-world range of the Tesla (page /tesla): rated range against the range the car really drives,
 * derived by the backend from recorded drives. Basis selectable (all drives or the last N km), not
 * stored. Reloads every 10 min, a failed reload keeps the last values. Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-real-range',
  standalone: true,
  templateUrl: './tesla-real-range.component.html',
  styleUrls: ['./tesla-real-range.component.scss']
})
export class TeslaRealRangeComponent implements OnInit {
  static readonly REFRESH_MS = 600_000;

  private readonly service = inject(TeslaRealRangeService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly basis$ = new BehaviorSubject<RealRangeBasis>(REAL_RANGE_BASES[0]);

  readonly bases = REAL_RANGE_BASES;
  readonly km = formatKm;
  readonly percent = formatPercent;

  range: TeslaRealRange | null = null;
  error: string | null = null;

  get basis(): RealRangeBasis {
    return this.basis$.value;
  }

  get tone(): string {
    return efficiencyTone(this.range?.efficiencyPercent);
  }

  get hint(): string | null {
    return this.range ? realRangeHint(this.range) : null;
  }

  get note(): string | null {
    return this.range ? consumptionNote(this.range) : null;
  }

  ngOnInit(): void {
    combineLatest([this.basis$, interval(TeslaRealRangeComponent.REFRESH_MS).pipe(startWith(0))])
      .pipe(
        switchMap(([basis]) => this.service.getRealRange(basis.km).pipe(catchError((err: Error) => {
          if (!this.range) {
            this.error = err.message;
          }
          return EMPTY;
        }))),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(range => {
        this.range = range;
        this.error = null;
      });
  }

  selectBasis(basis: RealRangeBasis): void {
    if (basis !== this.basis$.value) {
      this.basis$.next(basis);
    }
  }
}
