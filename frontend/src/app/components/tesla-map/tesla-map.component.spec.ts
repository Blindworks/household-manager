import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaMapComponent } from './tesla-map.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';

describe('TeslaMapComponent', () => {
  let fixture: ComponentFixture<TeslaMapComponent>;
  let tesla: jasmine.SpyObj<TeslaService>;

  function create(status: TeslaStatus): void {
    tesla = jasmine.createSpyObj<TeslaService>('TeslaService', ['getStatus']);
    tesla.getStatus.and.returnValue(of(status));
    TestBed.configureTestingModule({
      imports: [TeslaMapComponent],
      providers: [{ provide: TeslaService, useValue: tesla }]
    });
    fixture = TestBed.createComponent(TeslaMapComponent);
    fixture.detectChanges();
  }

  afterEach(() => fixture.destroy());

  it('shows the marker and parking time for a parked car', fakeAsync(() => {
    create({
      configured: true,
      vehicle: { vin: 'VIN', latitude: 50.18, longitude: 8.73, heading: 90, parkedSince: '2026-11-29T00:05:00' }
    });
    tick();
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    expect(host.hidden).toBeFalse();
    expect(host.querySelector('.tesla-map__parking')?.textContent).toContain('Geparkt seit');
    expect(host.querySelector('.tesla-marker__arrow')).not.toBeNull();
    fixture.destroy();
    tick(TeslaMapComponent.REFRESH_MS);
  }));

  it('shows a hint instead of a marker without a position', fakeAsync(() => {
    create({ configured: true, vehicle: { vin: 'VIN' } });
    tick();
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.tesla-map__empty')?.textContent).toContain('Keine Position');
    expect(host.querySelector('.tesla-marker')).toBeNull();
    fixture.destroy();
    tick(TeslaMapComponent.REFRESH_MS);
  }));
});
