import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TeslaBatteryService } from '../../services/tesla-battery.service';
import { TeslaBatterySettings } from '../../models/tesla-battery.model';

/** Admin section for the original battery values of the Tesla (Admin → Tesla). Empty field = not set. */
@Component({
  selector: 'app-tesla-battery-settings',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './tesla-battery-settings.component.html',
  styleUrl: '../tesla-tire-settings/tesla-tire-settings.component.scss'
})
export class TeslaBatterySettingsComponent implements OnInit {
  private readonly service = inject(TeslaBatteryService);

  settings: TeslaBatterySettings | null = null;
  capacity: number | null = null;
  maxRange: number | null = null;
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
      && inRange(this.capacity, s.minCapacityKwh, s.maxCapacityKwh)
      && inRange(this.maxRange, s.minMaxRangeKm, s.maxMaxRangeKm);
  }

  save(): void {
    if (!this.canSave) {
      return;
    }
    this.busy.set(true);
    this.message = null;
    this.service.saveSettings(normalize(this.capacity), normalize(this.maxRange)).subscribe({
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

  private apply(settings: TeslaBatterySettings): void {
    this.settings = settings;
    this.capacity = settings.originalCapacityKwh ?? null;
    this.maxRange = settings.originalMaxRangeKm ?? null;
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
