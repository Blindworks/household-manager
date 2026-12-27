import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { forkJoin, of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { WasherDryerService } from '../../services/washer-dryer.service';
import { PowerConsumerService } from '../../services/power-consumer.service';
import { PowerConsumer } from '../../models/power-consumer.model';
import { WasherDryerSettings, WasherDryerStatus } from '../../models/washer-dryer.model';
import { WashCounterSettingsComponent } from './wash-counter-settings/wash-counter-settings.component';
import { washerDryerModeLabel } from '../../shared/washer-dryer.util';

/**
 * Admin page "Waschmaschine/Trockner": thresholds that tell washer and dryer apart on their
 * shared plug, plus the current detection.
 */
@Component({
  selector: 'app-admin-washer-dryer',
  standalone: true,
  imports: [CommonModule, FormsModule, WashCounterSettingsComponent],
  templateUrl: './admin-washer-dryer.component.html',
  styleUrl: './admin-washer-dryer.component.scss'
})
export class AdminWasherDryerComponent implements OnInit {
  private readonly api = inject(WasherDryerService);
  private readonly powerApi = inject(PowerConsumerService);

  readonly settings = signal<WasherDryerSettings | null>(null);
  readonly status = signal<WasherDryerStatus | null>(null);
  readonly sensors = signal<PowerConsumer[]>([]);
  readonly loadError = signal<string | null>(null);
  readonly saving = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  readonly modeLabel = washerDryerModeLabel;

  ngOnInit(): void {
    forkJoin({
      settings: this.api.getSettings(),
      status: this.api.getStatus().pipe(catchError(() => of(null))),
      sensors: this.powerApi.getConsumers().pipe(catchError(() => of([] as PowerConsumer[])))
    }).subscribe({
      next: ({ settings, status, sensors }) => {
        this.settings.set({ ...settings });
        this.status.set(status);
        this.sensors.set(sensors);
      },
      error: () => this.loadError.set('Die Einstellungen konnten nicht geladen werden.')
    });
  }

  /** The configured sensor stays selectable even when it is not in the consumer list. */
  sensorOptions(): { entityId: string; label: string }[] {
    const options = this.sensors().map(sensor => ({ entityId: sensor.entityId, label: sensor.displayName }));
    const current = this.settings()?.powerEntityId;
    if (current && !options.some(option => option.entityId === current)) {
      options.unshift({ entityId: current, label: current });
    }
    return options;
  }

  save(): void {
    const current = this.settings();
    if (!current || this.saving()) {
      return;
    }
    this.saving.set(true);
    this.message.set(null);
    this.api.saveSettings(current).subscribe({
      next: saved => {
        this.settings.set({ ...saved });
        this.saving.set(false);
        this.messageIsError.set(false);
        this.message.set('Gespeichert.');
      },
      error: (error: HttpErrorResponse) => {
        this.saving.set(false);
        this.messageIsError.set(true);
        this.message.set(error.error?.message ?? 'Speichern fehlgeschlagen.');
      }
    });
  }
}
