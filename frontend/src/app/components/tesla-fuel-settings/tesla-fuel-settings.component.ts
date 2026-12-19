import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaFuelSettings } from '../../models/tesla-cost.model';
import { fuelPriceLine } from '../../shared/tesla-cost.util';

/**
 * Admin section for the comparison car of the Tesla costs (Admin → Tesla): its name, the Tankerkönig key for the
 * live E10 price near home and the search radius. The key is never shown again: empty field = unchanged.
 */
@Component({
  selector: 'app-tesla-fuel-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-fuel-settings.component.html',
  styleUrl: '../tesla-tire-settings/tesla-tire-settings.component.scss'
})
export class TeslaFuelSettingsComponent implements OnInit {
  private readonly service = inject(TeslaCostService);

  settings: TeslaFuelSettings | null = null;
  carName = '';
  apiKey = '';
  radiusKm: number | null = null;
  readonly busy = signal(false);
  message: string | null = null;
  messageIsError = false;

  ngOnInit(): void {
    this.service.getFuelSettings().subscribe({
      next: settings => this.apply(settings),
      error: (err: Error) => this.show(err.message, true)
    });
  }

  get liveLine(): string | null {
    const s = this.settings;
    if (!s || s.livePricePerLiter === undefined) {
      return null;
    }
    return fuelPriceLine('E10_LIVE', s.livePricePerLiter, s.livePriceAt, s.liveStations);
  }

  get canSave(): boolean {
    const s = this.settings;
    const radius = this.radiusKm;
    return !!s && !this.busy()
      && this.carName.trim().length <= s.maxCarNameLength
      && (radius === null || (Number.isFinite(Number(radius)) && radius >= s.minRadiusKm && radius <= s.maxRadiusKm));
  }

  save(): void {
    this.submit(this.apiKey.trim() === '' ? null : this.apiKey.trim());
  }

  removeKey(): void {
    this.submit('');
  }

  private submit(apiKey: string | null): void {
    if (!this.canSave) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.service.saveFuelSettings({
      carName: this.carName.trim() === '' ? null : this.carName.trim(),
      tankerkoenigApiKey: apiKey,
      radiusKm: this.radiusKm === null || (this.radiusKm as unknown) === '' ? null : Number(this.radiusKm)
    }).subscribe({
      next: settings => {
        this.apply(settings);
        this.apiKey = '';
        this.busy.set(false);
        if (settings.refreshError) {
          this.show(`Gespeichert, aber: ${settings.refreshError}`, true);
        } else {
          this.show('Gespeichert.', false);
        }
      },
      error: (err: Error) => {
        this.busy.set(false);
        this.show(err.message, true);
      }
    });
  }

  private apply(settings: TeslaFuelSettings): void {
    this.settings = settings;
    this.carName = settings.carName;
    this.radiusKm = settings.radiusKm;
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}
