import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, catchError, exhaustMap, timer } from 'rxjs';
import { TabletNightStatus } from '../../models/tablet-night.model';
import { TabletNightService } from '../../services/tablet-night.service';

const REFRESH_MS = 30_000;

/** Lifts the wall tablet's night rest for tonight or restores it; only visible at night. */
@Component({
  selector: 'app-tablet-night-button',
  standalone: true,
  templateUrl: './tablet-night-button.component.html',
  styleUrl: './tablet-night-button.component.scss'
})
export class TabletNightButtonComponent {
  private readonly api = inject(TabletNightService);

  readonly status = signal<TabletNightStatus | null>(null);
  readonly busy = signal(false);
  readonly failed = signal(false);

  constructor() {
    timer(0, REFRESH_MS).pipe(
      exhaustMap(() => this.api.getStatus().pipe(catchError(() => EMPTY))),
      takeUntilDestroyed()
    ).subscribe(status => {
      // An answer from before the tap must not undo what the tap showed
      if (!this.busy()) {
        this.status.set(status);
      }
    });
  }

  toggle(): void {
    const current = this.status();
    if (!current || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failed.set(false);
    (current.paused ? this.api.resume() : this.api.pause()).subscribe({
      next: status => {
        this.status.set(status);
        this.busy.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.busy.set(false);
      }
    });
  }
}
