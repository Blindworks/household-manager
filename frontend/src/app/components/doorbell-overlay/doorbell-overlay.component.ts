import { Component, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { EMPTY, exhaustMap, switchMap, timer } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { DoorbellRing } from '../../models/doorbell.model';
import { DoorbellService } from '../../services/doorbell.service';
import { ViewModeService } from '../../services/view-mode.service';
import { DoorbellVideoComponent } from '../doorbell-video/doorbell-video.component';

/** Somebody is waiting at the door, so the tablet asks often; the backend answers from memory. */
export const RING_POLL_MS = 2_000;

/**
 * Somebody rang: live video of the doorbell on top of whatever the wall tablet shows.
 * Sits in the app root, therefore independent of the current view.
 */
@Component({
  selector: 'app-doorbell-overlay',
  standalone: true,
  imports: [DoorbellVideoComponent],
  templateUrl: './doorbell-overlay.component.html',
  styleUrl: './doorbell-overlay.component.scss'
})
export class DoorbellOverlayComponent {
  private readonly api = inject(DoorbellService);
  private readonly viewMode = inject(ViewModeService);

  readonly ring = signal<DoorbellRing | null>(null);

  /** A ring closed by hand stays closed, a new press opens the dialog again. */
  private dismissedRingId: string | null = null;

  constructor() {
    toObservable(this.viewMode.showWallTabletOverlays).pipe(
      switchMap(active => active
        ? timer(0, RING_POLL_MS).pipe(exhaustMap(() => this.api.getRing().pipe(catchError(() => EMPTY))))
        : EMPTY),
      takeUntilDestroyed()
    ).subscribe(ring => this.apply(ring));

    effect(onCleanup => {
      if (!this.viewMode.showWallTabletOverlays()) {
        this.ring.set(null);
        return;
      }
      // Closes the dialog on time even when the backend stops answering.
      const seconds = this.ring()?.remainingSeconds;
      if (seconds != null) {
        const timeout = setTimeout(() => this.ring.set(null), seconds * 1000);
        onCleanup(() => clearTimeout(timeout));
      }
    });
  }

  close(): void {
    this.dismissedRingId = this.ring()?.ringId ?? null;
    this.ring.set(null);
  }

  private apply(ring: DoorbellRing): void {
    if (!ring.active || !ring.cameraId || ring.ringId === this.dismissedRingId) {
      this.ring.set(null);
    } else if (ring.ringId !== this.ring()?.ringId) {
      this.ring.set(ring);
    }
  }
}
