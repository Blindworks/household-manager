import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaIdlesComponent } from './tesla-idles.component';
import { TeslaIdlesService } from '../../services/tesla-idles.service';
import { TeslaIdle, TeslaIdles } from '../../models/tesla-idles.model';

const finished: TeslaIdle = {
  id: 3, ongoing: false, startedAt: '2026-11-29T18:00:00', endedAt: '2026-11-30T07:30:00',
  measuredUntil: '2026-11-30T07:30:00', durationMinutes: 810, atHome: true, startBattery: 80, endBattery: 77,
  batteryLost: 3, lossPerDay: 5.3, asleepPercent: 70, pluggedIn: false, sentryUsed: true, climateUsed: false,
  polls: 12
};

describe('TeslaIdlesComponent', () => {
  let fixture: ComponentFixture<TeslaIdlesComponent>;
  let service: jasmine.SpyObj<TeslaIdlesService>;

  function create(data: TeslaIdles): void {
    service = jasmine.createSpyObj<TeslaIdlesService>('TeslaIdlesService', ['getIdles']);
    service.getIdles.and.returnValue(of(data));
    TestBed.configureTestingModule({
      imports: [TeslaIdlesComponent],
      providers: [{ provide: TeslaIdlesService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaIdlesComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows a hint without periods', () => {
    create({ days: 30, count: 0, totalMinutes: 0, totalBatteryLost: 0, totalRangeLostKm: 0, idles: [] });
    expect(service.getIdles).toHaveBeenCalledWith(30);
    expect(fixture.nativeElement.querySelector('.tesla-idles__empty')?.textContent).toContain('Noch keine Parkvorgänge');
  });

  it('lists periods with loss, SOC and facts', () => {
    create({ days: 30, count: 1, totalMinutes: 810, totalBatteryLost: 3, totalRangeLostKm: 12, idles: [finished] });
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.tesla-idles__total')?.textContent).toContain('1 Parkvorgang');
    const row = host.querySelector('[data-idle="3"]')?.textContent ?? '';
    expect(row).toContain('−3 %');
    expect(row).toContain('80 % → 77 %');
    expect(row).toContain('Wächter an');
  });

  it('shows the running period first', () => {
    create({
      days: 30, count: 1, totalMinutes: 810, totalBatteryLost: 3, totalRangeLostKm: 12, idles: [finished],
      current: { ...finished, id: undefined, ongoing: true, batteryLost: 1 }
    });
    const rows = fixture.nativeElement.querySelectorAll('.tesla-idles__row');
    expect(rows.length).toBe(2);
    expect(rows[0].getAttribute('data-idle')).toBe('current');
    expect(rows[0].textContent).toContain('Jetzt');
  });

  it('reloads with the chosen period', () => {
    create({ days: 30, count: 0, totalMinutes: 0, totalBatteryLost: 0, totalRangeLostKm: 0, idles: [] });
    (fixture.nativeElement.querySelectorAll('.tesla-idles__range')[0] as HTMLButtonElement).click();
    expect(service.getIdles).toHaveBeenCalledWith(7);
  });
});
