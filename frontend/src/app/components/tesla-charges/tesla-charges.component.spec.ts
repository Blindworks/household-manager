import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaChargesComponent } from './tesla-charges.component';
import { TeslaChargesService } from '../../services/tesla-charges.service';
import { TeslaCharges } from '../../models/tesla-charges.model';

describe('TeslaChargesComponent', () => {
  let fixture: ComponentFixture<TeslaChargesComponent>;
  let service: jasmine.SpyObj<TeslaChargesService>;

  function create(data: TeslaCharges): void {
    service = jasmine.createSpyObj<TeslaChargesService>('TeslaChargesService', ['getCharges']);
    service.getCharges.and.returnValue(of(data));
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
});
