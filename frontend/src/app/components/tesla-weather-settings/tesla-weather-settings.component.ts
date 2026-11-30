import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaWeatherService } from '../../services/tesla-weather.service';
import { TeslaWeatherSettings } from '../../models/tesla-weather.model';

/** Admin section for the weather at the car (Admin → Tesla): on/off and frost threshold. */
@Component({
  selector: 'app-tesla-weather-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-weather-settings.component.html',
  styleUrl: './tesla-weather-settings.component.scss'
})
export class TeslaWeatherSettingsComponent implements OnInit {
  private readonly weatherService = inject(TeslaWeatherService);

  settings: TeslaWeatherSettings | null = null;
  enabled = true;
  threshold: number | null = null;
  readonly busy = signal(false);
  message: string | null = null;
  messageIsError = false;

  ngOnInit(): void {
    this.weatherService.getSettings().subscribe({
      next: settings => this.apply(settings),
      error: (err: Error) => this.show(err.message, true)
    });
  }

  get canSave(): boolean {
    const s = this.settings;
    const value = this.threshold;
    return !!s && value !== null && Number.isFinite(value) && value >= s.minFrostThresholdC
      && value <= s.maxFrostThresholdC && !this.busy();
  }

  save(): void {
    if (!this.canSave || this.threshold === null) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.weatherService.saveSettings(this.enabled, this.threshold).subscribe({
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

  private apply(settings: TeslaWeatherSettings): void {
    this.settings = settings;
    this.enabled = settings.enabled;
    this.threshold = settings.frostThresholdC;
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}
