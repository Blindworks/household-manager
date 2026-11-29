import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReplaySubject, of, throwError } from 'rxjs';
import { TeslaChargingPanelComponent } from './tesla-charging-panel.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';

describe('TeslaChargingPanelComponent', () => {
  let fixture: ComponentFixture<TeslaChargingPanelComponent>;
  let service: jasmine.SpyObj<TeslaService>;
  let updates: ReplaySubject<TeslaStatus>;

  const plugged: TeslaStatus = {
    configured: true,
    vehicle: {
      vin: 'V1', pluggedIn: true, charging: false, chargingState: 'Stopped', chargeLimit: 80,
      charge: { chargeCurrentRequest: 16, chargeCurrentRequestMax: 16, scheduledChargingMode: 'Off', scheduledChargingMinutes: 120 }
    }
  };

  function create(status: TeslaStatus): void {
    updates.next(status);
    fixture = TestBed.createComponent(TeslaChargingPanelComponent);
    fixture.detectChanges();
  }

  function el<T extends HTMLElement>(selector: string): T {
    return fixture.nativeElement.querySelector(selector);
  }

  beforeEach(() => {
    updates = new ReplaySubject<TeslaStatus>(1);
    service = jasmine.createSpyObj<TeslaService>('TeslaService', ['sendCommand'], { statusUpdates$: updates });
    TestBed.configureTestingModule({
      imports: [TeslaChargingPanelComponent],
      providers: [{ provide: TeslaService, useValue: service }]
    });
  });

  it('stays hidden without a vehicle', () => {
    create({ configured: false });
    expect(el('.tesla-charging')).toBeNull();
  });

  it('starts charging when plugged in', () => {
    service.sendCommand.and.returnValue(of(plugged));
    create(plugged);

    el<HTMLButtonElement>('[data-action="start"]').click();

    expect(service.sendCommand).toHaveBeenCalledWith('START_CHARGING', undefined);
  });

  it('offers stop while charging and no start when unplugged', () => {
    create({ ...plugged, vehicle: { ...plugged.vehicle!, charging: true, chargingState: 'Charging' } });
    expect(el('[data-action="stop"]')).not.toBeNull();
    expect(el('[data-action="start"]')).toBeNull();

    updates.next({ ...plugged, vehicle: { ...plugged.vehicle!, pluggedIn: false, chargingState: 'Disconnected' } });
    fixture.detectChanges();
    expect(el('[data-action="start"]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Nicht eingesteckt');
  });

  it('sends the charge limit on release and keeps showing it until the car reports it', () => {
    service.sendCommand.and.returnValue(of(plugged));
    create(plugged);
    const slider = el<HTMLInputElement>('[data-control="limit"]');

    slider.value = '90';
    slider.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(service.sendCommand).toHaveBeenCalledWith('SET_CHARGE_LIMIT', 90);
    expect(fixture.componentInstance.limit).toBe(90);
  });

  it('drops a rejected amps value and shows the error', () => {
    service.sendCommand.and.returnValue(throwError(() => new Error('erlaubt ist 1 bis 16')));
    create(plugged);
    const slider = el<HTMLInputElement>('[data-control="amps"]');

    slider.value = '10';
    slider.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(fixture.componentInstance.amps).toBe(16);
    expect(el('.tesla-charging__error').textContent).toContain('1 bis 16');
  });

  it('plans scheduled charging with the time from the car', () => {
    service.sendCommand.and.returnValue(of(plugged));
    create(plugged);

    el<HTMLButtonElement>('[data-action="schedule"]').click();

    expect(service.sendCommand).toHaveBeenCalledWith('SET_SCHEDULED_CHARGING', 120);
  });
});
