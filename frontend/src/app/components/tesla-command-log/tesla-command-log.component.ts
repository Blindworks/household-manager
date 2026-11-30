import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { Subscription } from 'rxjs';
import { TeslaCommandLogService } from '../../services/tesla-command-log.service';
import { TeslaCommandLog } from '../../models/tesla-command-log.model';
import {
  COMMAND_LOG_RANGES, commandMeta, commandText, commandTimeLabel, originIcon
} from '../../shared/tesla-command-log.util';

/**
 * Log of every command sent to the Tesla (app, flows, Telegram …) with origin and result.
 * Reads only the backend's own log, never Tesla. Reloads every minute; a failed reload keeps the
 * last state.
 */
@Component({
  selector: 'app-tesla-command-log',
  standalone: true,
  templateUrl: './tesla-command-log.component.html',
  styleUrls: ['./tesla-command-log.component.scss']
})
export class TeslaCommandLogComponent implements OnInit {
  static readonly REFRESH_MS = 60_000;

  private readonly service = inject(TeslaCommandLogService);
  private readonly destroyRef = inject(DestroyRef);
  private request: Subscription | null = null;

  readonly ranges = COMMAND_LOG_RANGES;
  days = 30;
  onlyFailed = false;
  data: TeslaCommandLog | null = null;
  error: string | null = null;
  loading = false;

  readonly timeLabel = commandTimeLabel;
  readonly text = commandText;
  readonly icon = originIcon;
  readonly meta = commandMeta;

  ngOnInit(): void {
    this.load();
    const timer = setInterval(() => this.load(), TeslaCommandLogComponent.REFRESH_MS);
    this.destroyRef.onDestroy(() => {
      clearInterval(timer);
      this.request?.unsubscribe();
    });
  }

  setDays(days: number): void {
    if (days !== this.days) {
      this.days = days;
      this.data = null;
      this.load();
    }
  }

  toggleOnlyFailed(): void {
    this.onlyFailed = !this.onlyFailed;
    this.data = null;
    this.load();
  }

  private load(): void {
    this.request?.unsubscribe();
    this.loading = this.data === null;
    this.request = this.service.getLog(this.days, this.onlyFailed).subscribe({
      next: data => {
        this.loading = false;
        this.error = null;
        this.data = data;
      },
      error: (error: Error) => {
        this.loading = false;
        if (!this.data) {
          this.error = error.message;
        }
      }
    });
  }
}
