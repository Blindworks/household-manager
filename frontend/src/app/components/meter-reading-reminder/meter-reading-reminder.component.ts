import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { EMPTY, catchError, concatMap, from, interval, last, startWith, switchMap } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { MeterReadingService } from '../../services/meter-reading.service';
import { MeterReadingScheduleService } from '../../services/meter-reading-schedule.service';
import { MeterReadingReminder } from '../../models/meter-reading-schedule.model';
import { MeterType } from '../../models/meter-reading.model';
import { toLocalDateString, toLocalDateTimeString } from '../../shared/local-date.util';
import { isReminderSnoozed, snoozeReminder } from '../../shared/meter-reading-reminder.util';

const NUMBER_FORMAT = new Intl.NumberFormat('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const LABELS: Record<MeterType, { label: string; unit: string }> = {
  [MeterType.ELECTRICITY]: { label: 'Strom', unit: 'kWh' },
  [MeterType.GAS]: { label: 'Gas', unit: 'm³' },
  [MeterType.WATER]: { label: 'Wasser', unit: 'm³' }
};

/**
 * Global dialog of the weekly meter reading: once the routine is due, asks for the readings
 * still missing (normally gas and water; electricity is recorded from its sensor). Only for
 * users who may write readings (MEMBER and up). "Später" snoozes it for an hour on this device.
 */
@Component({
  selector: 'app-meter-reading-reminder',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './meter-reading-reminder.component.html',
  styleUrls: ['./meter-reading-reminder.component.scss']
})
export class MeterReadingReminderComponent implements OnInit {
  static readonly REFRESH_MS = 5 * 60_000;

  private readonly auth = inject(AuthService);
  private readonly readings = inject(MeterReadingService);
  private readonly schedule = inject(MeterReadingScheduleService);
  private readonly destroyRef = inject(DestroyRef);

  reminder: MeterReadingReminder | null = null;
  values: Partial<Record<MeterType, number | null>> = {};
  busy = false;
  error: string | null = null;

  readonly labels = LABELS;

  get visible(): boolean {
    const reminder = this.reminder;
    return !!reminder && reminder.due && this.auth.isMember() && !isReminderSnoozed(reminder.dueAt, Date.now());
  }

  get canSave(): boolean {
    return !this.busy && (this.reminder?.missing ?? []).some(type => this.hasValue(type));
  }

  /** "Zuletzt: 1.234,50" hint of a meter, null without an earlier reading. */
  lastValueText(type: MeterType): string | null {
    const value = this.reminder?.lastValues[type];
    return value === undefined || value === null ? null : NUMBER_FORMAT.format(value);
  }

  ngOnInit(): void {
    interval(MeterReadingReminderComponent.REFRESH_MS)
      .pipe(
        startWith(0),
        switchMap(() => (this.auth.isMember()
          ? this.schedule.getReminder().pipe(catchError(() => EMPTY))
          : EMPTY)),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(reminder => this.adopt(reminder));
  }

  later(): void {
    if (this.reminder) {
      snoozeReminder(this.reminder.dueAt, Date.now());
    }
  }

  /** Saves every filled field, one after another; the rest stays open in the dialog. */
  save(): void {
    const reminder = this.reminder;
    if (!reminder || !this.canSave) {
      return;
    }
    const now = new Date();
    const readingDate = toLocalDateTimeString(toLocalDateString(now), now);
    const types = reminder.missing.filter(type => this.hasValue(type));
    this.busy = true;
    this.error = null;
    from(types).pipe(
      concatMap(type => this.readings.createReading({
        meterType: type,
        readingValue: Number(this.values[type]),
        readingDate
      })),
      last()
    ).subscribe({
      next: () => this.reload(),
      error: (error: unknown) => {
        this.error = error instanceof Error ? error.message : 'Speichern fehlgeschlagen.';
        this.busy = false;
        this.reload();
      }
    });
  }

  private hasValue(type: MeterType): boolean {
    const value = this.values[type];
    return value !== null && value !== undefined && Number(value) > 0;
  }

  private reload(): void {
    this.schedule.getReminder().subscribe({
      next: reminder => {
        this.busy = false;
        this.adopt(reminder);
      },
      error: () => (this.busy = false)
    });
  }

  private adopt(reminder: MeterReadingReminder): void {
    const keep: Partial<Record<MeterType, number | null>> = {};
    for (const type of reminder.missing) {
      keep[type] = this.values[type] ?? null;
    }
    this.values = keep;
    this.reminder = reminder;
  }
}
