import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaChargesComponent } from './tesla-charges.component';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaCharges } from '../../models/tesla-charges.model';

describe('TeslaChargesComponent', () => {
  let fixture: ComponentFixture<TeslaChargesComponent>;
  let service: jasmine.SpyObj<TeslaChargesService>;

  function create(data: TeslaCharges): void {
    service = jasmine.createSpyObj<TeslaChargesService>('TeslaChargesService', ['getCharges', 'getStation', 'setPrice', 'getDetail']);
    service.getCharges.and.returnValue(of(data));
    service.getStation.and.returnValue(of({ chargeId: 0, found: false, favorite: false, kind: 'HOME' }));
    service.getDetail.and.callFake(id => of({ chargeId: id, samples: [] }));
    TestBed.configureTestingModule({
      imports: [TeslaChargesComponent],
      providers: [{ provide: TeslaChargesService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaChargesComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows a hint without sessions', () => {
    create({ days: 30, count: 0, totalEnergyKwh: 0, charges: [] });
    expect(service.getCharges).toHaveBeenCalledWith(30);
    expect(fixture.nativeElement.querySelector('.tesla-charges__empty')?.textContent).toContain('Noch keine Ladevorgänge');
  });

  it('lists sessions with totals, energy and SOC', () => {
    create({
      days: 30, count: 1, totalEnergyKwh: 28.4, charges: [{
        id: 3, startedAt: '2026-11-30T18:00:00', endedAt: '2026-11-30T20:00:00', durationMinutes: 120,
        atHome: true, startBattery: 42, endBattery: 80, energyAddedKwh: 28.4, fastCharger: false, polls: 8
      }]
    });
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.tesla-charges__total')?.textContent).toContain('1 Ladevorgang');
    const row = host.querySelector('[data-charge="3"]')?.textContent ?? '';
    expect(row).toContain('28,4 kWh');
    expect(row).toContain('42 % → 80 %');
    expect(row).toContain('Zuhause · AC');
  });

  it('reloads with the chosen period', () => {
    create({ days: 30, count: 0, totalEnergyKwh: 0, charges: [] });
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-charges__range');
    (buttons[0] as HTMLButtonElement).click();
    expect(service.getCharges).toHaveBeenCalledWith(7);
  });

  it('shows station and cost of a session', () => {
    create({
      days: 30, count: 1, totalEnergyKwh: 28.28, charges: [{
        id: 2, startedAt: '2026-12-06T17:31:30', endedAt: '2026-12-06T17:56:34', durationMinutes: 25,
        atHome: false, energyAddedKwh: 28.28, fastCharger: true, polls: 5, station: 'Electra Butzbach',
        stationId: '3378031', priceSource: 'STATION', pricePerKwh: 0.59, cost: 16.69
      }]
    });
    const row = fixture.nativeElement.querySelector('[data-charge="2"]')?.textContent ?? '';
    expect(row).toContain('Electra Butzbach · DC');
    expect(row).toContain('16,69');
    expect(row).toContain('0,59 €/kWh');
  });

  it('shows the billed energy with the energy that reached the battery', () => {
    create({
      days: 30, count: 1, totalEnergyKwh: 23.9, totalGridKwh: 26.8, charges: [{
        id: 3, startedAt: '2026-12-14T18:01:00', endedAt: '2026-12-14T18:41:00', durationMinutes: 40,
        atHome: false, energyAddedKwh: 23.9, gridKwh: 26.8, fastCharger: true, polls: 9, priceSource: 'OTHER'
      }]
    });
    const row = fixture.nativeElement.querySelector('[data-charge="3"]')?.textContent ?? '';
    expect(row).toContain('26,8 kWh');
    expect(row).toContain('23,9 kWh im Akku');
  });

  it('stores a price at the station of the selected session', () => {
    create({
      days: 30, count: 1, totalEnergyKwh: 28.28, charges: [{
        id: 2, startedAt: '2026-12-06T17:31:30', endedAt: '2026-12-06T17:56:34', durationMinutes: 25,
        latitude: 50.43, longitude: 8.68, atHome: false, energyAddedKwh: 28.28, fastCharger: true, polls: 5,
        priceSource: 'OTHER'
      }]
    });
    service.getStation.and.returnValue(of({
      chargeId: 2, found: true, stationId: '3378031', name: 'In der Alböhn 9', operator: 'ELECTRA SAS',
      address: 'In der Alböhn 9, 35510 Butzbach', distanceMeters: 8, favorite: false, kind: 'OTHER'
    }));
    service.setPrice.and.returnValue(of({
      chargeId: 2, found: true, stationId: '3378031', name: 'In der Alböhn 9', favorite: true, pricePerKwh: 0.59,
      kind: 'OTHER'
    }));
    const host = fixture.nativeElement as HTMLElement;
    (host.querySelector('[data-charge="2"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('.tesla-charges__station')?.textContent).toContain('In der Alböhn 9 · ELECTRA SAS · 8 m');

    expect(host.querySelector('[data-address]')?.textContent).toContain('35510 Butzbach');
    expect(fixture.componentInstance.operatorInput).toBe('ELECTRA SAS');

    fixture.componentInstance.priceInput = '0,59';
    fixture.componentInstance.operatorInput = ' Electra ';
    (host.querySelector('.tesla-charges__price-form button[type="submit"]') as HTMLButtonElement).click();
    expect(service.setPrice).toHaveBeenCalledWith(2, 0.59, null, 'Electra');
    expect(service.getCharges).toHaveBeenCalledTimes(2);
  });

  it('points to Admin → Tesla when no station is known', () => {
    create({
      days: 30, count: 1, totalEnergyKwh: 10, charges: [{
        id: 4, startedAt: '2026-12-06T17:31:30', endedAt: '2026-12-06T17:56:34', durationMinutes: 25,
        atHome: false, energyAddedKwh: 10, fastCharger: true, polls: 5
      }]
    });
    service.getStation.and.returnValue(of({ chargeId: 4, found: false, favorite: false, kind: 'SUPERCHARGER' }));
    const host = fixture.nativeElement as HTMLElement;
    (host.querySelector('[data-charge="4"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(host.querySelector('.tesla-charges__price')?.textContent).toContain('Admin → Tesla');
  });

  it('shows the details of a tapped session', fakeAsync(() => {
    create({
      days: 30, count: 1, totalEnergyKwh: 20, charges: [{
        id: 4, startedAt: '2026-12-18T18:00:00', endedAt: '2026-12-18T20:00:00', durationMinutes: 120,
        atHome: true, startBattery: 40, endBattery: 70, energyAddedKwh: 20, fastCharger: false, polls: 9
      }]
    });
    service.getDetail.and.returnValue(of({
      chargeId: 4, averagePowerKw: 10, efficiencyPercent: 91, measuredInputKwh: 22.08, averageVoltage: 230,
      averageCurrent: 16, phases: 3, samples: [
        { at: '2026-12-18T18:00:00', batteryLevel: 40, powerKw: 11 },
        { at: '2026-12-18T20:00:00', batteryLevel: 70, powerKw: 11 }
      ]
    }));
    (fixture.nativeElement.querySelector('[data-charge="4"]') as HTMLButtonElement).click();
    fixture.detectChanges();
    tick();
    const detail = fixture.nativeElement.querySelector('.tesla-charges__detail')?.textContent ?? '';
    expect(service.getDetail).toHaveBeenCalledWith(4);
    expect(detail).toContain('ca. 91 %');
    expect(detail).toContain('3 × 16 A · 230 V');
    expect(detail).toContain('10,0 kW');
    expect(fixture.componentInstance.chartOptions).not.toBeNull();
  }));

  it('shows the running session first and loads its details without station', fakeAsync(() => {
    create({
      days: 30, count: 0, totalEnergyKwh: 0, charges: [],
      current: {
        id: 0, startedAt: '2026-12-19T08:00:00', endedAt: '2026-12-19T08:30:00', durationMinutes: 30,
        atHome: true, startBattery: 50, endBattery: 58, energyAddedKwh: 5.2, fastCharger: false, polls: 6
      }
    });
    const host = fixture.nativeElement as HTMLElement;
    const row = host.querySelector('[data-charge="0"]') as HTMLButtonElement;
    expect(row.textContent).toContain('Lädt gerade');
    expect(row.textContent).toContain('seit 08:00');
    row.click();
    fixture.detectChanges();
    tick();
    expect(service.getDetail).toHaveBeenCalledWith(0);
    expect(service.getStation).not.toHaveBeenCalled();
    expect(host.querySelector('.tesla-charges__price')).toBeNull();
  }));
});
