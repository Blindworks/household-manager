import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaCommandLogService } from '../../services/tesla-command-log.service';
import { TeslaCommandLogSettings } from '../../models/tesla-command-log.model';

/** Admin section for how long the Tesla command log is kept (Admin → Tesla). */
@Component({
  selector: 'app-tesla-command-log-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-command-log-settings.component.html',
  styleUrl: '../tesla-tire-settings/tesla-tire-settings.component.scss'
})
export class TeslaCommandLogSettingsComponent implements OnInit {
  private readonly service = inject(TeslaCommandLogService);

  settings: TeslaCommandLogSettings | null = null;
  retentionDays: number | null = null;
  readonly busy = signal(false);
  message: string | null = null;
  messageIsError = false;

  ngOnInit(): void {
    this.service.getSettings().subscribe({
      next: settings => this.apply(settings),
      error: (err: Error) => this.show(err.message, true)
    });
  }

  get canSave(): boolean {
    const s = this.settings;
    const value = this.retentionDays;
    return !!s && value !== null && Number.isInteger(value)
      && value >= s.minRetentionDays && value <= s.maxRetentionDays && !this.busy();
  }

  save(): void {
    if (!this.canSave || this.retentionDays === null) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.service.saveSettings(this.retentionDays).subscribe({
      next: settings => {
        this.apply(settings);
        this.busy.set(false);
        this.show('Gespeichert.', false);
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.show(err.message, true);
      }
    });
  }

  private apply(settings: TeslaCommandLogSettings): void {
    this.settings = settings;
    this.retentionDays = settings.retentionDays;
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}
