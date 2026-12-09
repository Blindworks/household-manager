import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaDrivesComponent } from './tesla-drives.component';
import { TeslaDrivesService } from '../../services/tesla-drives.service';
import { TeslaDrives } from '../../models/tesla-drives.model';

describe('TeslaDrivesComponent', () => {
  let fixture: ComponentFixture<TeslaDrivesComponent>;
  let service: jasmine.SpyObj<TeslaDrivesService>;

  function create(data: TeslaDrives): void {
    service = jasmine.createSpyObj<TeslaDrivesService>('TeslaDrivesService', ['getDrives', 'getDrive', 'getDriveAddresses']);
    service.getDrives.and.returnValue(of(data));
    TestBed.configureTestingModule({
      imports: [TeslaDrivesComponent],
      providers: [{ provide: TeslaDrivesService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaDrivesComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows a hint without drives', () => {
    create({ days: 30, count: 0, totalDistanceKm: 0, drives: [] });
    expect(service.getDrives).toHaveBeenCalledWith(30);
    expect(fixture.nativeElement.querySelector('.tesla-drives__empty')?.textContent).toContain('Noch keine Fahrten');
  });

  it('lists drives with totals and marks unobserved ones', () => {
    create({
      days: 30, count: 1, totalDistanceKm: 12.5, drives: [{
        id: 3, startedAt: '2026-11-30T08:00:00', endedAt: '2026-11-30T08:15:00', distanceKm: 12.5,
        odometerKm: 22700, startAtHome: true, endAtHome: false, observed: false, route: [[50.1, 8.7], [50.2, 8.8]]
      }]
    });
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.tesla-drives__total')?.textContent).toContain('1 Fahrt');
    expect(host.querySelector('[data-drive="3"]')?.textContent).toContain('12,5 km');
    expect(host.querySelector('.tesla-drives__hint')).not.toBeNull();
  });

  it('reloads with the chosen period', () => {
    create({ days: 30, count: 0, totalDistanceKm: 0, drives: [] });
    const buttons = fixture.nativeElement.querySelectorAll('.tesla-drives__range');
    (buttons[0] as HTMLButtonElement).click();
    expect(service.getDrives).toHaveBeenCalledWith(7);
  });

  it('shows the details of a tapped drive', () => {
    const drive = {
      id: 3, startedAt: '2026-11-30T08:00:00', endedAt: '2026-11-30T09:18:00', distanceKm: 110.2,
      odometerKm: 22700, startAtHome: true, endAtHome: false, observed: true, route: [] as [number, number][]
    };
    create({ days: 30, count: 1, totalDistanceKm: 110.2, drives: [drive] });
    service.getDrive.and.returnValue(of({
      drive, durationMinutes: 78, averageSpeedKmh: 85, energyKwh: 20.5, whPerKm: 186, samples: []
    }));
    service.getDriveAddresses.and.returnValue(of({ startAddress: 'Hauptstraße 1, 61118 Bad Vilbel' }));

    (fixture.nativeElement.querySelector('[data-drive="3"]') as HTMLButtonElement).click();
    fixture.detectChanges();

    const detail = fixture.nativeElement.querySelector('.tesla-drives__detail') as HTMLElement;
    expect(service.getDrive).toHaveBeenCalledWith(3);
    expect(service.getDriveAddresses).toHaveBeenCalledWith(3);
    expect(detail.textContent).toContain('Hauptstraße 1, 61118 Bad Vilbel');
    expect(detail.textContent).toContain('186 Wh/km');
    expect(detail.textContent).toContain('1 h 18 min');
  });
});
