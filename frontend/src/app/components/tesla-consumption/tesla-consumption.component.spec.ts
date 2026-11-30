import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaConsumptionComponent } from './tesla-consumption.component';
import { TeslaConsumptionService } from '../../services/tesla-consumption.service';
import { TeslaConsumption } from '../../models/tesla-consumption.model';

describe('TeslaConsumptionComponent', () => {
  let fixture: ComponentFixture<TeslaConsumptionComponent>;
  let service: jasmine.SpyObj<TeslaConsumptionService>;

  function create(result: TeslaConsumption | Error): void {
    service = jasmine.createSpyObj<TeslaConsumptionService>('TeslaConsumptionService', ['getConsumption']);
    service.getConsumption.and.returnValue(result instanceof Error ? throwError(() => result) : of(result));
    TestBed.configureTestingModule({
      imports: [TeslaConsumptionComponent],
      providers: [{ provide: TeslaConsumptionService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaConsumptionComponent);
    fixture.detectChanges();
  }

  const full: TeslaConsumption = {
    days: 30, group: 'DAY', energyBasis: 'RATED_RANGE', capacityKwh: 75, capacitySource: 'ESTIMATED',
    drives: 5, drivesUsed: 4, distanceKm: 160, energyKwh: 28.4, whPerKm: 178,
    periods: [{ start: '2026-11-24', drives: 2, distanceKm: 60, energyKwh: 11, whPerKm: 183, outsideTemp: 3 }],
    temperatures: [
      { fromC: -5, toC: 0, drives: 1, distanceKm: 40, whPerKm: 210 },
      { fromC: 5, toC: 10, drives: 3, distanceKm: 100, whPerKm: 160 }
    ]
  };

  it('shows totals and temperature bands', () => {
    create(full);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('178 Wh/km');
    expect(text).toContain('28,4 kWh');
    expect(text).toContain('4 von 5 Fahrten');
    expect(text).toContain('−5 bis 0 °C');
    expect(text).toContain('210 Wh/km');
    const fills = fixture.nativeElement.querySelectorAll('.tesla-consumption__band-fill') as NodeListOf<HTMLElement>;
    expect(fills[0].style.width).toBe('100%');
  });

  it('reloads with the chosen range', () => {
    create(full);
    expect(service.getConsumption).toHaveBeenCalledWith(30, 'DAY');
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-consumption__range') as NodeListOf<HTMLButtonElement>;
    buttons[2].click();
    expect(service.getConsumption).toHaveBeenCalledWith(365, 'MONTH');
  });

  it('asks for the capacity when it is missing', () => {
    create({ ...full, capacityKwh: undefined, energyBasis: undefined, whPerKm: undefined, energyKwh: undefined });
    expect(fixture.nativeElement.querySelector('.tesla-consumption__hint').textContent).toContain('Kapazität');
  });

  it('shows the error of the first load', () => {
    create(new Error('Verbrauchs-Anfrage fehlgeschlagen.'));
    expect(fixture.nativeElement.querySelector('.tesla-consumption__error').textContent).toContain('fehlgeschlagen');
  });
});
