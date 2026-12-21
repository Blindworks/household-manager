import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Subject, of } from 'rxjs';
import { TeslaChargingTileComponent } from './tesla-charging-tile.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaStatus } from '../../models/tesla.model';
import { TeslaChargeDetail } from '../../models/tesla-charges.model';

describe('TeslaChargingTileComponent', () => {
  let fixture: ComponentFixture<TeslaChargingTileComponent>;
  let updates: Subject<TeslaStatus>;
  let charges: jasmine.SpyObj<TeslaChargesService>;

  beforeEach(async () => {
    updates = new Subject<TeslaStatus>();
    charges = jasmine.createSpyObj<TeslaChargesService>('TeslaChargesService', ['getDetail']);
    charges.getDetail.and.returnValue(of({
      chargeId: 0,
      samples: [
        { at: '2026-12-21T08:00:00', batteryLevel: 30, powerKw: 11 },
        { at: '2026-12-21T09:00:00', batteryLevel: 45, powerKw: 11 }
      ]
    } as TeslaChargeDetail));
    await TestBed.configureTestingModule({
      imports: [TeslaChargingTileComponent],
      providers: [
        { provide: TeslaService, useValue: { statusUpdates$: updates.asObservable() } },
        { provide: TeslaChargesService, useValue: charges }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(TeslaChargingTileComponent);
    fixture.detectChanges();
  });

  function emit(status: TeslaStatus): HTMLElement {
    updates.next(status);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows nothing until the car charges', () => {
    const el = emit({ configured: true, vehicle: { vin: 'V', chargingState: 'Disconnected' } });
    expect(el.querySelector('.charge-tile')).toBeNull();
    expect(charges.getDetail).not.toHaveBeenCalled();
  });

  it('shows ring, power, stats and curve while charging', () => {
    const el = emit({
      configured: true,
      vehicle: {
        vin: 'V', charging: true, chargingState: 'Charging', batteryLevel: 54, chargeLimit: 80,
        chargerPowerKw: 11, charge: { energyAddedKwh: 12.4, rangeAddedKm: 70 }
      }
    });
    expect(el.querySelector('.charge-tile__percent')?.textContent).toContain('54');
    expect(el.querySelector('.charge-tile__target')?.textContent).toContain('Ziel 80 %');
    expect(el.querySelector('.charge-tile__power-value')?.textContent).toContain('11');
    expect(el.querySelector('.charge-tile__added')).not.toBeNull();
    expect(el.querySelector('.charge-tile__limit')).not.toBeNull();
    expect(el.querySelector('.charge-tile__curve-line')).not.toBeNull();
    expect(el.textContent).toContain('+12,4 kWh');
    expect(el.textContent).toContain('+70 km');
  });

  it('shows the tile before the curve arrived', () => {
    charges.getDetail.and.returnValue(new Subject<TeslaChargeDetail>().asObservable());
    const el = emit({ configured: true, vehicle: { vin: 'V', charging: true, batteryLevel: 54 } });
    expect(el.querySelector('.charge-tile')).not.toBeNull();
    expect(el.querySelector('.charge-tile__curve')).toBeNull();
  });

  it('shows the finished state without power gauge and without loading a curve', () => {
    const el = emit({
      configured: true,
      vehicle: { vin: 'V', chargingState: 'Complete', pluggedIn: true, batteryLevel: 80, chargeLimit: 80 }
    });
    expect(el.querySelector('.charge-tile--complete')).not.toBeNull();
    expect(el.querySelector('.charge-tile__power')).toBeNull();
    expect(el.textContent).toContain('Bereit');
    expect(charges.getDetail).not.toHaveBeenCalled();
  });
});
