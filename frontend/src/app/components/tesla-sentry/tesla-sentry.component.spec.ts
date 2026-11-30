import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaSentryComponent } from './tesla-sentry.component';
import { TeslaSentryService } from '../../services/tesla-sentry.service';
import { TeslaSentryHistory, TeslaSentrySession } from '../../models/tesla-sentry.model';

const finished: TeslaSentrySession = {
  id: 3, ongoing: false, startedAt: '2026-11-29T18:00:00', endedAt: '2026-11-29T22:15:00',
  lastOnAt: '2026-11-29T22:00:00', durationMinutes: 255, atHome: false, startBattery: 80, endBattery: 76,
  batteryUsed: 4, rangeUsedKm: 18, usePerHour: 1, polls: 17
};

const empty: TeslaSentryHistory = {
  days: 30, count: 0, totalMinutes: 0, homeMinutes: 0, awayMinutes: 0, totalBatteryUsed: 0, sessions: []
};

describe('TeslaSentryComponent', () => {
  let fixture: ComponentFixture<TeslaSentryComponent>;
  let service: jasmine.SpyObj<TeslaSentryService>;

  function create(response: ReturnType<TeslaSentryService['getSentry']>): void {
    service = jasmine.createSpyObj<TeslaSentryService>('TeslaSentryService', ['getSentry']);
    service.getSentry.and.returnValue(response);
    TestBed.configureTestingModule({
      imports: [TeslaSentryComponent],
      providers: [{ provide: TeslaSentryService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaSentryComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows a hint without periods', () => {
    create(of(empty));
    expect(service.getSentry).toHaveBeenCalledWith(30);
    expect(fixture.nativeElement.querySelector('.tesla-sentry__empty')?.textContent)
      .toContain('Noch keine Wächter-Phasen');
  });

  it('lists the running period first, then the finished ones with totals', () => {
    const current: TeslaSentrySession = {
      ongoing: true, startedAt: '2026-11-30T08:00:00', endedAt: '2026-11-30T09:00:00',
      lastOnAt: '2026-11-30T09:00:00', durationMinutes: 60, atHome: true, polls: 5
    };
    create(of({ ...empty, count: 1, totalMinutes: 255, awayMinutes: 255, totalBatteryUsed: 4, current,
      sessions: [finished] }));
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.tesla-sentry__total')?.textContent).toContain('Unterwegs 4 h 15 min');
    const rows = host.querySelectorAll('.tesla-sentry__row');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('Jetzt');
    expect(rows[0].textContent).toContain('aktiv');
    expect(rows[1].textContent).toContain('Unterwegs');
    expect(rows[1].textContent).toContain('−4 %');
    expect(rows[1].textContent).toContain('1,0 %/h');
  });

  it('switches the period', () => {
    create(of(empty));
    (fixture.nativeElement.querySelectorAll('.tesla-sentry__range')[0] as HTMLButtonElement).click();
    expect(service.getSentry).toHaveBeenCalledWith(7);
  });

  it('shows the error of the first load', () => {
    create(throwError(() => new Error('Wächter-Verlauf konnte nicht geladen werden.')));
    expect(fixture.nativeElement.querySelector('.tesla-sentry__empty')?.textContent)
      .toContain('konnte nicht geladen werden');
  });
});
