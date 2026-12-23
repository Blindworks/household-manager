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
    expect(text).toContain('Laden für 900 km');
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
    const hero = () => fixture.nativeElement.querySelector('.tesla-cost__hero').textContent as string;
    const bars = () => fixture.nativeElement.querySelector('.tesla-cost__bars').textContent as string;
    const details = fixture.nativeElement.querySelector('.tesla-cost__details') as HTMLDetailsElement;
    expect(hero()).toMatch(/33\s€.*Laden für 900 km.*69\s€.*gespart/);
    expect(bars()).toMatch(/Tesla.*33\s€.*Mercedes A-Klasse.*102\s€/);
    expect(details.open).toBeFalse();
    expect(details.textContent).toContain('900 km in 12 Tagen gefahren · Mercedes A-Klasse hätte ca. 59 l E10 gebraucht');
    expect(details.textContent).toContain('Mercedes A-Klasse: 6,5 l/100 km.');
    expect(details.textContent).toContain('E10 aktuell 1,739 €/l');
    const periods = fixture.nativeElement.querySelectorAll('.tesla-cost__period') as NodeListOf<HTMLButtonElement>;
    periods[2].click();
    fixture.detectChanges();
    expect(hero()).toMatch(/1\.004\s€.*Laden pro Jahr.*2\.047\s€.*gespart/);
    expect(bars()).toMatch(/3\.051\s€/);
    periods[1].click();
    fixture.detectChanges();
    expect(hero()).toMatch(/84\s€.*Laden pro Monat.*171\s€.*gespart/);
  });

  it('keeps a missing price visible outside the details', () => {
    create(full);
    expect(fixture.nativeElement.querySelector('.tesla-cost__warning').textContent).toContain('Supercharger');
  });

  it('says when the Tesla is dearer', () => {
    create({ ...full, comparison: { car: 'A-Klasse', consumptionDefault: false, fuelPriceSource: 'E10_LIVE',
      combustionCost: 20 } });
    const savings = fixture.nativeElement.querySelector('.tesla-cost__savings') as HTMLElement;
    expect(savings.textContent).toMatch(/13\s€.*teurer/);
    expect(savings.classList).toContain('tesla-cost__savings--loss');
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
