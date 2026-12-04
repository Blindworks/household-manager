import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { of } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { MeterReadingScheduleService } from '../../services/meter-reading-schedule.service';
import {
  ElectricityMeterValue,
  MeterReadingScheduleSettings,
  Weekday
} from '../../models/meter-reading-schedule.model';

/**
 * Admin page "Zählerstände": weekday and time of the weekly reading, the sensor the
 * electricity reading is taken from, and which meters the reminder dialog asks for.
 */
@Component({
  selector: 'app-admin-meter-readings',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-meter-readings.component.html',
  styleUrl: './admin-meter-readings.component.scss'
})
export class AdminMeterReadingsComponent implements OnInit {
  private readonly api = inject(MeterReadingScheduleService);

  readonly weekdays: { value: Weekday; label: string }[] = [
    { value: 'MONDAY', label: 'Montag' },
    { value: 'TUESDAY', label: 'Dienstag' },
    { value: 'WEDNESDAY', label: 'Mittwoch' },
    { value: 'THURSDAY', label: 'Donnerstag' },
    { value: 'FRIDAY', label: 'Freitag' },
    { value: 'SATURDAY', label: 'Samstag' },
    { value: 'SUNDAY', label: 'Sonntag' }
  ];

  readonly settings = signal<MeterReadingScheduleSettings | null>(null);
  readonly electricity = signal<ElectricityMeterValue | null>(null);
  readonly loadError = signal<string | null>(null);
  readonly saving = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageIsError = signal(false);

  ngOnInit(): void {
    this.api.getSettings().subscribe({
      next: settings => this.settings.set({ ...settings }),
      error: () => this.loadError.set('Die Einstellungen konnten nicht geladen werden.')
    });
    this.loadElectricity();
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
        this.loadElectricity();
      },
      error: (error: HttpErrorResponse) => {
        this.saving.set(false);
        this.messageIsError.set(true);
        this.message.set(error.error?.message ?? 'Speichern fehlgeschlagen.');
      }
    });
  }

  private loadElectricity(): void {
    this.api.getElectricity().pipe(catchError(() => of(null)))
      .subscribe(value => this.electricity.set(value));
  }
}
