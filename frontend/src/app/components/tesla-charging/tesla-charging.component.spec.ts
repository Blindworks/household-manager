import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaChargingComponent } from './tesla-charging.component';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaCostService } from '../../services/tesla-cost.service';

describe('TeslaChargingComponent', () => {
  let fixture: ComponentFixture<TeslaChargingComponent>;

  beforeEach(() => {
    const charges = jasmine.createSpyObj<TeslaChargesService>('TeslaChargesService', ['getCharges']);
    charges.getCharges.and.returnValue(of({ days: 30, count: 0, totalEnergyKwh: 0, charges: [] }));
    const costs = jasmine.createSpyObj<TeslaCostService>('TeslaCostService', ['getChargingCosts']);
    costs.getChargingCosts.and.returnValue(of({
      group: 'MONTH', from: '2026-01-01', comparisonCar: 'Mercedes A-Klasse', consumptionDefault: true,
      fuelPriceSource: 'MANUAL', acLossPercent: 10, dcLossPercent: 12,
      total: { sessions: 0, energyAddedKwh: 0, gridKwh: 0, cost: 0, priceMissing: false, distanceKm: 0 },
      periods: [], places: []
    }));
    TestBed.configureTestingModule({
      imports: [TeslaChargingComponent],
      providers: [
        { provide: TeslaChargesService, useValue: charges },
        { provide: TeslaCostService, useValue: costs }
      ]
    });
    fixture = TestBed.createComponent(TeslaChargingComponent);
    fixture.detectChanges();
  });

  afterEach(() => fixture.destroy());

  it('starts on the sessions tab without an own frame for the child', () => {
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('app-tesla-charges .tesla-charges--embedded')).not.toBeNull();
    expect(host.querySelector('app-tesla-charging-costs')).toBeNull();
  });

  it('switches to the costs tab', () => {
    const host = fixture.nativeElement as HTMLElement;
    const tabs = host.querySelectorAll('.tesla-charging__tab');
    (tabs[1] as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('app-tesla-charges')).toBeNull();
    expect(host.querySelector('app-tesla-charging-costs .tesla-charging-costs--embedded')).not.toBeNull();
  });
});
