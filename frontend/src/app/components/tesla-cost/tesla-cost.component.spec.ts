import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaCostComponent } from './tesla-cost.component';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaCostForecast } from '../../models/tesla-cost.model';

describe('TeslaCostComponent', () => {
  let fixture: ComponentFixture<TeslaCostComponent>;
  let service: jasmine.SpyObj<TeslaCostService>;

  function create(result: TeslaCostForecast | Error): void {
    service = jasmine.createSpyObj<TeslaCostService>('TeslaCostService', ['getForecast']);
    service.getForecast.and.returnValue(result instanceof Error ? throwError(() => result) : of(result));
    TestBed.configureTestingModule({
      imports: [TeslaCostComponent],
      providers: [{ provide: TeslaCostService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaCostComponent);
    fixture.detectChanges();
  }

  const full: TeslaCostForecast = {
    days: 30, basisDays: 12, dataSince: '2026-11-18T10:00:00', sessions: 3, energyAddedKwh: 150, gridKwh: 160,
    cost: 33, priceMissing: true, perMonth: 83.65, perYear: 1004, perFiveYears: 5019, distanceKm: 900,
    homePricePerKwh: 0.3, homePriceSource: 'UTILITY', acLossPercent: 10, dcLossPercent: 12,
    buckets: [
      { kind: 'HOME', sessions: 2, energyAddedKwh: 100, gridKwh: 110, cost: 33, priceMissing: false },
      { kind: 'SUPERCHARGER', sessions: 1, energyAddedKwh: 50, gridKwh: 50, priceMissing: true }
    ]
  };

  it('shows the forecast, buckets and notes', () => {
    create(full);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('83,65');
    expect(text).toContain('1.004');
    expect(text).toContain('Zuhause');
    expect(text).toContain('69 %');
    expect(fixture.nativeElement.querySelectorAll('.tesla-cost__segment').length).toBe(2);
    expect(text).toContain('(Strompreis)');
    expect(text).toContain('kein Preis');
    expect(text).toContain('erst 12 Tagen');
    expect(text).toContain('Ohne Preis nicht mitgerechnet: Supercharger');
  });

  it('compares with the combustion car', () => {
    create({ ...full, comparison: {
      car: 'Mercedes A-Klasse', litersPer100Km: 6.5, consumptionDefault: false, fuelPricePerLiter: 1.739,
      fuelPriceSource: 'E10_LIVE', fuelPriceAt: '2026-12-18T08:30:00', fuelStations: 12, combustionCost: 101.7,
      perMonth: 254.25, perYear: 3051, perFiveYears: 15255, savingsPerMonth: 170.6, savingsPerYear: 2047,
      savingsPerFiveYears: 10236 } });
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Tesla gegen Mercedes A-Klasse mit E10');
    expect(text).toContain('900 km in 12 Tagen gefahren · Mercedes A-Klasse hätte ca. 59 l E10 gebraucht');
    expect(text).toContain('101,70');
    expect(text).toContain('68,70');
    expect(text).toContain('gespart auf den gefahrenen Kilometern');
    const periods = fixture.nativeElement.querySelectorAll('.tesla-cost__period') as NodeListOf<HTMLButtonElement>;
    periods[2].click();
    fixture.detectChanges();
    const yearText = fixture.nativeElement.textContent as string;
    expect(yearText).toContain('3.051');
    expect(yearText).toContain('2.047');
    expect(yearText).toContain('gespart pro Jahr');
    expect(yearText).toContain('67 % günstiger');
    expect(yearText).not.toContain('Tagen gefahren ·');
    periods[1].click();
    fixture.detectChanges();
    const monthText = fixture.nativeElement.textContent as string;
    expect(monthText).toContain('254,25');
    expect(monthText).toContain('170,60');
    expect(monthText).toContain('gespart pro Monat');
    expect(text).toContain('Mercedes A-Klasse: 6,5 l/100 km.');
    expect(text).toContain('E10 aktuell 1,739 €/l');
  });

  it('reloads with the chosen range', () => {
    create(full);
    expect(service.getForecast).toHaveBeenCalledWith(30);
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-consumption__range') as NodeListOf<HTMLButtonElement>;
    buttons[1].click();
    expect(service.getForecast).toHaveBeenCalledWith(90);
  });

  it('shows a hint without charges', () => {
    create({ ...full, sessions: 0, buckets: [], dataSince: undefined, perMonth: undefined });
    expect(fixture.nativeElement.textContent).toContain('Noch keine Ladungen aufgezeichnet');
  });

  it('shows the error of the first load', () => {
    create(new Error('kaputt'));
    expect(fixture.nativeElement.textContent).toContain('kaputt');
  });
});
