import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaCostSettings } from '../../models/tesla-cost.model';

/**
 * Admin section for the electricity prices of the Tesla cost forecast and the combustion car the charging costs
 * are compared with (Admin → Tesla). Empty field = not set.
 */
@Component({
  selector: 'app-tesla-cost-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-cost-settings.component.html',
  styleUrl: '../tesla-tire-settings/tesla-tire-settings.component.scss'
})
export class TeslaCostSettingsComponent implements OnInit {
  private readonly service = inject(TeslaCostService);

  settings: TeslaCostSettings | null = null;
  homePrice: number | null = null;
  superchargerPrice: number | null = null;
  otherPrice: number | null = null;
  acLoss: number | null = null;
  dcLoss: number | null = null;
  fuelPrice: number | null = null;
  fuelConsumption: number | null = null;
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
    return !!s && !this.busy()
      && [this.homePrice, this.superchargerPrice, this.otherPrice].every(p => inRange(p, s.minPrice, s.maxPrice))
      && inRange(this.acLoss, s.minLossPercent, s.maxLossPercent)
      && inRange(this.dcLoss, s.minLossPercent, s.maxLossPercent)
      && inRange(this.fuelPrice, s.minFuelPrice, s.maxFuelPrice)
      && inRange(this.fuelConsumption, s.minFuelConsumption, s.maxFuelConsumption);
  }

  save(): void {
    if (!this.canSave) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.service.saveSettings({
      homePricePerKwh: normalize(this.homePrice),
      superchargerPricePerKwh: normalize(this.superchargerPrice),
      otherPricePerKwh: normalize(this.otherPrice),
      acLossPercent: normalize(this.acLoss),
      dcLossPercent: normalize(this.dcLoss),
      fuelPricePerLiter: normalize(this.fuelPrice),
      fuelConsumptionLPer100Km: normalize(this.fuelConsumption)
    }).subscribe({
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

  private apply(settings: TeslaCostSettings): void {
    this.settings = settings;
    this.homePrice = settings.homePricePerKwh ?? null;
    this.superchargerPrice = settings.superchargerPricePerKwh ?? null;
    this.otherPrice = settings.otherPricePerKwh ?? null;
    this.acLoss = settings.acLossPercent;
    this.dcLoss = settings.dcLossPercent;
    this.fuelPrice = settings.fuelPricePerLiter ?? null;
    this.fuelConsumption = settings.fuelConsumptionLPer100Km ?? null;
  }

  private show(message: string, isError: boolean): void {
    this.message = message;
    this.messageIsError = isError;
  }
}

/** An empty number input binds null (or ''), which means "not set". */
function normalize(value: number | null | string): number | null {
  return value === null || value === '' ? null : Number(value);
}

function inRange(value: number | null | string, min: number, max: number): boolean {
  const v = normalize(value);
  return v === null || (Number.isFinite(v) && v >= min && v <= max);
}
