import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaTiresService } from '../../services/tesla-tires.service';
import { TeslaTireSettings } from '../../models/tesla-tires.model';

/** Admin section for the tire pressure warning threshold (Admin → Tesla). */
@Component({
  selector: 'app-tesla-tire-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-tire-settings.component.html',
  styleUrl: './tesla-tire-settings.component.scss'
})
export class TeslaTireSettingsComponent implements OnInit {
  private readonly tiresService = inject(TeslaTiresService);

  settings: TeslaTireSettings | null = null;
  threshold: number | null = null;
  readonly busy = signal(false);
  message: string | null = null;
  messageIsError = false;

  ngOnInit(): void {
    this.tiresService.getSettings().subscribe({
      next: settings => this.apply(settings),
      error: (err: Error) => this.show(err.message, true)
    });
  }

  get canSave(): boolean {
    const s = this.settings;
    const value = this.threshold;
    return !!s && value !== null && Number.isFinite(value) && value >= s.minLowPressureBar && value <= s.maxLowPressureBar && !this.busy();
  }

  save(): void {
    if (!this.canSave || this.threshold === null) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.tiresService.saveSettings(this.threshold).subscribe({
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

  private apply(settings: TeslaTireSettings): void {
    this.settings = settings;
    this.threshold = settings.lowPressureBar;
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}
