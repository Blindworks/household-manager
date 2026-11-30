import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { TeslaService } from '../../services/tesla.service';
import { TeslaDestinationPlace, TeslaNavigationRequest } from '../../models/tesla.model';

/** Longest address the backend accepts (TeslaDestination.MAX_ADDRESS_LENGTH). */
export const TESLA_MAX_ADDRESS_LENGTH = 300;

/**
 * Sends a navigation destination to the car: a saved place (Admin → Tesla „Orte“) or a free-text
 * address. Never polls: it shows itself once the Tesla card reported a configured car
 * ({@link TeslaService.statusUpdates$}) and loads the place names once. Each send is one command
 * and wakes the car. Own styles, colours only via lumina tokens.
 */
@Component({
  selector: 'app-tesla-navigation',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-navigation.component.html',
  styleUrls: ['./tesla-navigation.component.scss']
})
export class TeslaNavigationComponent implements OnInit {
  readonly maxLength = TESLA_MAX_ADDRESS_LENGTH;

  private readonly service = inject(TeslaService);
  private readonly destroyRef = inject(DestroyRef);

  configured = false;
  places: TeslaDestinationPlace[] = [];
  address = '';
  busy = false;
  sent: string | null = null;
  error: string | null = null;

  ngOnInit(): void {
    this.service.statusUpdates$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(status => this.configured = status.configured);
    this.service.getDestinationPlaces()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: places => this.places = places, error: () => this.places = [] });
  }

  get canSendAddress(): boolean {
    const trimmed = this.address.trim();
    return !this.busy && trimmed.length > 0 && trimmed.length <= this.maxLength;
  }

  sendPlace(place: TeslaDestinationPlace): void {
    this.send({ placeId: place.id }, place.name);
  }

  sendAddress(): void {
    if (!this.canSendAddress) {
      return;
    }
    const address = this.address.trim();
    this.send({ address }, address);
  }

  private send(request: TeslaNavigationRequest, label: string): void {
    if (this.busy) {
      return;
    }
    this.busy = true;
    this.sent = null;
    this.error = null;
    this.service.sendDestination(request)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.busy = false;
          this.sent = label;
        },
        error: (error: Error) => {
          this.busy = false;
          this.error = error.message;
        }
      });
  }
}
