import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TeslaService } from '../../services/tesla.service';
import { TeslaChargingSite, TeslaNearbyCharging } from '../../models/tesla.model';
import {
  chargingSiteAvailability,
  chargingSiteKey,
  chargingSiteTone,
  formatFetchedAt,
  formatSiteDistance
} from '../../shared/tesla-nearby-charging.util';

/**
 * Superchargers and destination chargers near the car, straight from Tesla. Never polls: the list
 * is fetched only when the user taps „Suchen“ (one billed request, may wake the car). Tapping a
 * site sends it as navigation destination (one command). Shows itself once the Tesla card
 * reported a configured car ({@link TeslaService.statusUpdates$}). Colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-nearby-charging',
  standalone: true,
  templateUrl: './tesla-nearby-charging.component.html',
  styleUrls: ['./tesla-nearby-charging.component.scss']
})
export class TeslaNearbyChargingComponent implements OnInit {
  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  readonly tone = chargingSiteTone;
  readonly availability = chargingSiteAvailability;
  readonly distance = formatSiteDistance;
  readonly key = chargingSiteKey;

  configured = false;
  loading = false;
  result: TeslaNearbyCharging | null = null;
  loadError: string | null = null;
  sendingKey: string | null = null;
  sent: string | null = null;
  sendError: string | null = null;

  ngOnInit(): void {
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => this.configured = status.configured);
  }

  get fetchedLabel(): string {
    return this.result ? formatFetchedAt(this.result.fetchedAt) : '';
  }

  search(): void {
    if (this.loading) {
      return;
    }
    this.loading = true;
    this.loadError = null;
    this.service.findNearbyCharging()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: result => {
          this.loading = false;
          this.result = result;
        },
        error: (error: Error) => {
          this.loading = false;
          this.loadError = error.message;
        }
      });
  }

  navigate(site: TeslaChargingSite): void {
    if (this.sendingKey !== null) {
      return;
    }
    this.sendingKey = chargingSiteKey(site);
    this.sent = null;
    this.sendError = null;
    this.service.sendDestination({ latitude: site.latitude, longitude: site.longitude, name: site.name })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.sendingKey = null;
          this.sent = site.name;
        },
        error: (error: Error) => {
          this.sendingKey = null;
          this.sendError = error.message;
        }
      });
  }
}
