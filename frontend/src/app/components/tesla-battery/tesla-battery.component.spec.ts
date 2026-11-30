import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaBatteryComponent } from './tesla-battery.component';
import { TeslaBatteryService } from '../../services/tesla-battery.service';
import { TeslaBattery } from '../../models/tesla-battery.model';

describe('TeslaBatteryComponent', () => {
  let fixture: ComponentFixture<TeslaBatteryComponent>;
  let service: jasmine.SpyObj<TeslaBatteryService>;

  function create(battery: TeslaBattery | Error): void {
    service = jasmine.createSpyObj<TeslaBatteryService>('TeslaBatteryService', ['getBattery']);
    service.getBattery.and.returnValue(battery instanceof Error ? throwError(() => battery) : of(battery));
    TestBed.configureTestingModule({
      imports: [TeslaBatteryComponent],
      providers: [{ provide: TeslaBatteryService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaBatteryComponent);
    fixture.detectChanges();
  }

  it('shows health and degradation', () => {
    create({
      sessions: 4, samples: 2, energyChargedKwh: 86.4, capacityKwh: 72, originalCapacityKwh: 75,
      maxRangeKm: 475, originalMaxRangeKm: 500, healthPercent: 95, degradationPercent: 5, basis: 'RANGE',
      cycles: 1.2, points: [{ at: '2026-11-01T02:00:00', maxRangeKm: 475, capacityKwh: 72 }]
    });
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('95,0 %');
    expect(text).toContain('Degradation 5,0 %');
    expect(text).toContain('72,0 kWh');
    expect(text).toContain('neu 500 km');
  });

  it('asks for the original values when they are missing', () => {
    create({ sessions: 1, samples: 1, energyChargedKwh: 36, capacityKwh: 72, cycles: 0.5, points: [] });
    expect(fixture.nativeElement.querySelector('.tesla-battery__health')).toBeNull();
    expect(fixture.nativeElement.querySelector('.tesla-battery__hint').textContent).toContain('Admin → Tesla');
  });

  it('shows the error of the first load', () => {
    create(new Error('Batteriezustand-Anfrage fehlgeschlagen.'));
    expect(fixture.nativeElement.querySelector('.tesla-battery__error').textContent)
      .toContain('fehlgeschlagen');
  });
});
