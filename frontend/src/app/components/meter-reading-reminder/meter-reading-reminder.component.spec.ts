import { ComponentFixture, TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { of } from 'rxjs';
import { MeterReadingReminderComponent } from './meter-reading-reminder.component';
import { MeterReadingScheduleService } from '../../services/meter-reading-schedule.service';
import { MeterReadingService } from '../../services/meter-reading.service';
import { AuthService } from '../../services/auth.service';
import { MeterReadingReminder } from '../../models/meter-reading-schedule.model';
import { MeterType } from '../../models/meter-reading.model';

const DUE: MeterReadingReminder = {
  due: true,
  dueAt: '2026-12-04T09:00:00',
  missing: [MeterType.GAS, MeterType.WATER],
  lastValues: { [MeterType.GAS]: 1234.5 }
};

describe('MeterReadingReminderComponent', () => {
  let schedule: jasmine.SpyObj<MeterReadingScheduleService>;
  let readings: jasmine.SpyObj<MeterReadingService>;
  let fixture: ComponentFixture<MeterReadingReminderComponent>;
  const member = signal(true);

  function create(reminder: MeterReadingReminder): HTMLElement {
    schedule.getReminder.and.returnValue(of(reminder));
    fixture = TestBed.createComponent(MeterReadingReminderComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  beforeEach(() => {
    localStorage.removeItem('meterReadingReminder.snooze');
    member.set(true);
    schedule = jasmine.createSpyObj('MeterReadingScheduleService', ['getReminder']);
    readings = jasmine.createSpyObj('MeterReadingService', ['createReading']);
    TestBed.configureTestingModule({
      imports: [MeterReadingReminderComponent],
      providers: [
        { provide: MeterReadingScheduleService, useValue: schedule },
        { provide: MeterReadingService, useValue: readings },
        { provide: AuthService, useValue: { isMember: member } }
      ]
    });
  });

  it('asks for the missing meters', () => {
    const root = create(DUE);
    const labels = Array.from(root.querySelectorAll('label span')).map(el => el.textContent!.trim());
    expect(labels).toEqual(['Gas (m³)', 'Wasser (m³)']);
    expect(root.textContent).toContain('Zuletzt: 1.234,50');
  });

  it('shows nothing when nothing is due', () => {
    const root = create({ ...DUE, due: false, missing: [] });
    expect(root.querySelector('[role="dialog"]')).toBeNull();
  });

  it('shows nothing for users who may not write readings', () => {
    member.set(false);
    schedule.getReminder.and.returnValue(of(DUE));
    fixture = TestBed.createComponent(MeterReadingReminderComponent);
    fixture.detectChanges();
    expect(schedule.getReminder).not.toHaveBeenCalled();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="dialog"]')).toBeNull();
  });

  it('later hides the dialog for this due time', () => {
    const root = create(DUE);
    fixture.componentInstance.later();
    fixture.detectChanges();
    expect(root.querySelector('[role="dialog"]')).toBeNull();
  });

  it('saves only filled values and reloads the reminder', () => {
    create(DUE);
    readings.createReading.and.returnValue(of({ reading: {} as never, autoCreatedReadings: [] }));
    schedule.getReminder.and.returnValue(of({ ...DUE, due: false, missing: [] }));
    fixture.componentInstance.values = { [MeterType.GAS]: 1240.25, [MeterType.WATER]: null };

    fixture.componentInstance.save();

    expect(readings.createReading).toHaveBeenCalledTimes(1);
    const request = readings.createReading.calls.mostRecent().args[0];
    expect(request.meterType).toBe(MeterType.GAS);
    expect(request.readingValue).toBe(1240.25);
    expect(fixture.componentInstance.visible).toBeFalse();
  });
});
