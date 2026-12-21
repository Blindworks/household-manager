import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, catchError, map, of, startWith, switchMap } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaStatus } from '../../models/tesla.model';
import { CURRENT_CHARGE_ID, TeslaChargeSample } from '../../models/tesla-charges.model';
import {
  TESLA_RING_CIRCUMFERENCE,
  TESLA_RING_RADIUS,
  TeslaChargingTile,
  TeslaRingArc,
  buildChargingTile,
  formatKw,
  powerCurvePath,
  ringArc,
  ringMarker
} from '../../shared/tesla-charging-tile.util';

/**
 * Charging tile of the wall tablet view: battery ring with charge limit and the part added in this
 * session, power gauge, energy/range added, time to full and the power curve of the running session.
 *
 * Never asks Tesla itself: the state comes from the status card's reads ({@link TeslaService.statusUpdates$}),
 * the curve from the backend's own history (GET /v1/tesla/charges/current), loaded only while charging.
 * Hidden while the car neither charges nor waits plugged in after a finished charge.
 *
 * Own styles, colours only via lumina tokens (inherited from the tablet shell).
 */
@Component({
  selector: 'app-tesla-charging-tile',
  standalone: true,
  templateUrl: './tesla-charging-tile.component.html',
  styleUrls: ['./tesla-charging-tile.component.scss']
})
export class TeslaChargingTileComponent implements OnInit {
  private readonly tesla = inject(TeslaService);
  private readonly charges = inject(TeslaChargesService);
  private readonly destroyRef = inject(DestroyRef);

  readonly radius = TESLA_RING_RADIUS;
  readonly circumference = TESLA_RING_CIRCUMFERENCE;

  tile: TeslaChargingTile | null = null;
  batteryArc: TeslaRingArc | null = null;
  addedArc: TeslaRingArc | null = null;
  limitMarker: { x1: number; y1: number; x2: number; y2: number } | null = null;
  curve: { line: string; area: string } | null = null;
  /** Curve samples of the running session, kept until a fresh read replaces them. */
  private samples: TeslaChargeSample[] = [];

  ngOnInit(): void {
    this.tesla.statusUpdates$
      .pipe(
        // The tile follows the status at once; the curve follows when it arrived.
        switchMap(status => this.samplesFor(status).pipe(
          startWith(null),
          map(samples => ({ status, samples }))
        )),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(({ status, samples }) => this.adopt(status, samples));
  }

  kw(value: number): string {
    return formatKw(value);
  }

  km(value: number): string {
    return Math.round(value).toLocaleString('de-DE');
  }

  get powerScaleLabel(): string {
    return `${formatKw(this.tile?.powerScaleKw ?? 0)} kW`;
  }

  /** Curve of the running session; `null` keeps the last one, a failed read too. */
  private samplesFor(status: TeslaStatus): Observable<TeslaChargeSample[] | null> {
    const tile = buildChargingTile(status, new Date());
    if (!tile || tile.mode === 'complete') {
      return of([]);
    }
    return this.charges.getDetail(CURRENT_CHARGE_ID).pipe(
      map(detail => detail.samples ?? []),
      catchError(() => of(null))
    );
  }

  private adopt(status: TeslaStatus, fresh: TeslaChargeSample[] | null): void {
    if (fresh) {
      this.samples = fresh;
    }
    const samples = this.samples;
    const tile = buildChargingTile(status, new Date(), samples);
    this.tile = tile;
    this.curve = tile && tile.mode !== 'complete' ? powerCurvePath(samples) : null;
    const level = tile?.batteryLevel;
    if (level == null) {
      this.batteryArc = this.addedArc = null;
    } else {
      const start = tile?.startLevel;
      this.batteryArc = ringArc(0, start ?? level);
      this.addedArc = start != null && start < level ? ringArc(start, level) : null;
    }
    this.limitMarker = tile?.chargeLimit != null ? ringMarker(tile.chargeLimit) : null;
  }
}
