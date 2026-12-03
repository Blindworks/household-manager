import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReplaySubject, of, throwError } from 'rxjs';
import { TeslaNearbyChargingComponent } from './tesla-nearby-charging.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaNearbyCharging, TeslaStatus } from '../../models/tesla.model';

describe('TeslaNearbyChargingComponent', () => {
  let fixture: ComponentFixture<TeslaNearbyChargingComponent>;
  let service: jasmine.SpyObj<TeslaService>;
  let updates: ReplaySubject<TeslaStatus>;

  const result: TeslaNearbyCharging = {
    fetchedAt: '2026-11-30T18:04:12',
    cached: false,
    sites: [
      { kind: 'SUPERCHARGER', name: 'Bad Vilbel', latitude: 50.21, longitude: 8.70, distanceKm: 4.8,
        availableStalls: 7, totalStalls: 12, closed: false },
      { kind: 'DESTINATION', name: 'Hotel', latitude: 50.18, longitude: 8.73, distanceKm: 1.9,
        availableStalls: null, totalStalls: null, closed: false }
    ]
  };

  beforeEach(() => {
    updates = new ReplaySubject<TeslaStatus>(1);
    service = jasmine.createSpyObj<TeslaService>('TeslaService', ['findNearbyCharging', 'sendDestination'],
      { statusUpdates$: updates.asObservable() });
    service.findNearbyCharging.and.returnValue(of(result));
    service.sendDestination.and.returnValue(of({ configured: true } as TeslaStatus));
    TestBed.configureTestingModule({
      imports: [TeslaNearbyChargingComponent],
      providers: [{ provide: TeslaService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaNearbyChargingComponent);
    fixture.detectChanges();
  });

  afterEach(() => fixture.destroy());

  function el(selector: string): HTMLElement | null {
    return fixture.nativeElement.querySelector(selector);
  }

  function showCard(): void {
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
  }

  it('stays hidden until a configured car is known and never asks Tesla on its own', () => {
    expect(el('.tesla-nearby')).toBeNull();
    showCard();
    expect(el('.tesla-nearby')).not.toBeNull();
    expect(service.findNearbyCharging).not.toHaveBeenCalled();
  });

  it('lists the sites with availability after tapping search', () => {
    showCard();
    (el('.tesla-nearby__search') as HTMLButtonElement).click();
    fixture.detectChanges();

    const rows = fixture.nativeElement.querySelectorAll('.tesla-nearby__site');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('7 von 12 frei');
    expect(rows[0].textContent).toContain('4,8 km');
    expect(rows[1].textContent).toContain('Ziel-Lader');
    expect(el('.tesla-nearby__stamp')?.textContent).toContain('Stand 18:04');
  });

  it('shows a tapped site on the map without sending it to the car', () => {
    showCard();
    (el('.tesla-nearby__search') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect((el('.tesla-nearby__map-area') as HTMLElement).hidden).toBeTrue();

    (el('.tesla-nearby__site') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(service.sendDestination).not.toHaveBeenCalled();
    expect(fixture.componentInstance.selectedSite?.name).toBe('Bad Vilbel');
    expect((el('.tesla-nearby__map-area') as HTMLElement).hidden).toBeFalse();

    (el('.tesla-nearby__site') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect((el('.tesla-nearby__map-area') as HTMLElement).hidden).toBeTrue();
  });

  it('sends a site as destination by coordinates only via the arrow button', () => {
    showCard();
    (el('.tesla-nearby__search') as HTMLButtonElement).click();
    fixture.detectChanges();
    (el('.tesla-nearby__send') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(service.sendDestination).toHaveBeenCalledOnceWith({ latitude: 50.21, longitude: 8.70, name: 'Bad Vilbel' });
    expect(fixture.nativeElement.textContent).toContain('„Bad Vilbel“ an das Auto gesendet');
  });

  it('shows errors of the search', () => {
    service.findNearbyCharging.and.returnValue(throwError(() => new Error('Das Auto schläft.')));
    showCard();
    (el('.tesla-nearby__search') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(el('.tesla-nearby__error')?.textContent).toContain('Das Auto schläft.');
  });
});
