import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaChargingCostsComponent } from './tesla-charging-costs.component';
import { TeslaCostService } from '../../services/tesla-cost.service';
import { TeslaChargingCosts } from '../../models/tesla-cost.model';

describe('TeslaChargingCostsComponent', () => {
  let fixture: ComponentFixture<TeslaChargingCostsComponent>;
  let service: jasmine.SpyObj<TeslaCostService>;

  function create(result: TeslaChargingCosts | Error): void {
    service = jasmine.createSpyObj<TeslaCostService>('TeslaCostService', ['getChargingCosts']);
    service.getChargingCosts.and.returnValue(result instanceof Error ? throwError(() => result) : of(result));
    TestBed.configureTestingModule({
      imports: [TeslaChargingCostsComponent],
      providers: [{ provide: TeslaCostService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaChargingCostsComponent);
    fixture.detectChanges();
  }

  const sum = {
    sessions: 3, energyAddedKwh: 90, gridKwh: 95, cost: 36.5, priceMissing: true, distanceKm: 500,
    combustionCost: 63, savings: 26.5, pricePerKwh: 0.384
  };
  const full: TeslaChargingCosts = {
    group: 'MONTH', from: '2025-12-01', dataSince: '2026-11-02T10:00:00',
    comparisonCar: 'Mercedes A-Klasse', fuelPricePerLiter: 1.739, fuelConsumptionLPer100Km: 7,
    consumptionDefault: false, fuelPriceSource: 'E10_LIVE', fuelPriceAt: '2026-12-18T08:30:00', fuelStations: 12,
    acLossPercent: 10, dcLossPercent: 12, total: sum,
    periods: [{ start: '2026-11-01', sum: { ...sum, sessions: 0, cost: 0, gridKwh: 0, distanceKm: 0 } },
      { start: '2026-12-01', sum: { ...sum, cost: 12.34 } }],
    places: [
      { key: 'station:1', stationId: '1', name: 'Garage', kind: 'HOME', chargerPowerKw: 11, sessions: 2, gridKwh: 55,
        cost: 16.5, priceMissing: false, pricePerKwh: 0.3, sharePercent: 85.7 },
      { key: 'OTHER', name: 'Unterwegs (ohne Ort)', kind: 'OTHER', sessions: 1, gridKwh: 10, priceMissing: true,
        sharePercent: 14.3 }
    ]
  };

  it('shows totals, savings and places with power', () => {
    create(full);
    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Dieser Monat');
    expect(text).toContain('12,34');
    expect(text).toContain('26,50');
    expect(text).toContain('Garage');
    expect(text).toContain('11 kW');
    expect(text).toContain('86 %');
    expect(text).toContain('Ohne Preis nicht mitgerechnet: Unterwegs (ohne Ort)');
    expect(text).toContain('Aufgezeichnet erst seit 02.11.2026');
    expect(text).toContain('Mercedes A-Klasse 63,00');
    expect(text).toContain('E10 aktuell 1,739 €/l (Tankerkönig, 18.12. 08:30, 12 Tankstellen)');
  });

  it('reloads with the chosen grouping', () => {
    create(full);
    expect(service.getChargingCosts).toHaveBeenCalledWith('MONTH');
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-consumption__range') as NodeListOf<HTMLButtonElement>;
    buttons[2].click();
    expect(service.getChargingCosts).toHaveBeenCalledWith('YEAR');
  });

  it('asks for a fuel price without a comparison', () => {
    create({ ...full, fuelPricePerLiter: undefined, fuelPriceSource: 'MANUAL',
      total: { ...sum, combustionCost: undefined, savings: undefined } });
    expect(fixture.nativeElement.textContent).toContain('Tankerkönig-Schlüssel oder Spritpreis unter Admin → Tesla');
  });

  it('marks an assumed consumption', () => {
    create({ ...full, fuelConsumptionLPer100Km: 6.5, consumptionDefault: true });
    expect(fixture.nativeElement.textContent).toContain('6,5 l/100 km (Annahme');
  });

  it('shows a hint without data', () => {
    create({ ...full, dataSince: undefined, total: { ...sum, sessions: 0, distanceKm: 0 }, places: [] });
    expect(fixture.nativeElement.textContent).toContain('Noch keine Ladungen aufgezeichnet');
  });

  it('shows the error of the first load', () => {
    create(new Error('kaputt'));
    expect(fixture.nativeElement.textContent).toContain('kaputt');
  });
});
