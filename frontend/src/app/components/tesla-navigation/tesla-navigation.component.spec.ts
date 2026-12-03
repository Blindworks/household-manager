import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ReplaySubject, of, throwError } from 'rxjs';
import { TeslaNavigationComponent } from './tesla-navigation.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';

describe('TeslaNavigationComponent', () => {
  let fixture: ComponentFixture<TeslaNavigationComponent>;
  let service: jasmine.SpyObj<TeslaService>;
  let updates: ReplaySubject<TeslaStatus>;
  const suggestion = { label: 'Frankfurter Straße 5, 61118 Bad Vilbel', latitude: 50.19, longitude: 8.74 };

  beforeEach(() => {
    updates = new ReplaySubject<TeslaStatus>(1);
    service = jasmine.createSpyObj<TeslaService>('TeslaService', ['getDestinationPlaces', 'sendDestination', 'searchAddresses'],
      { statusUpdates$: updates.asObservable() });
    service.getDestinationPlaces.and.returnValue(of([{ id: 7, name: 'Büro' }]));
    service.sendDestination.and.returnValue(of({ configured: true } as TeslaStatus));
    service.searchAddresses.and.returnValue(of([suggestion]));
    TestBed.configureTestingModule({
      imports: [TeslaNavigationComponent],
      providers: [{ provide: TeslaService, useValue: service }]
    });
    fixture = TestBed.createComponent(TeslaNavigationComponent);
    fixture.detectChanges();
  });

  afterEach(() => fixture.destroy());

  function el(selector: string): HTMLElement | null {
    return fixture.nativeElement.querySelector(selector);
  }

  it('stays hidden until a configured car is known', () => {
    expect(el('.tesla-navigation')).toBeNull();
    updates.next({ configured: false } as TeslaStatus);
    fixture.detectChanges();
    expect(el('.tesla-navigation')).toBeNull();
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
    expect(el('.tesla-navigation')).not.toBeNull();
  });

  it('sends a saved place by id', () => {
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
    (el('.tesla-navigation__place') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(service.sendDestination).toHaveBeenCalledOnceWith({ placeId: 7 });
    expect(el('.tesla-navigation__status')?.textContent).toContain('„Büro“ an das Auto gesendet');
  });

  it('sends a trimmed address and shows errors', () => {
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.address = '   ';
    expect(component.canSendAddress).toBeFalse();
    component.address = ' Hauptstraße 1, Bad Vilbel ';
    component.sendAddress();
    expect(service.sendDestination).toHaveBeenCalledOnceWith({ address: 'Hauptstraße 1, Bad Vilbel' });

    service.sendDestination.and.returnValue(throwError(() => new Error('Das Auto hat das Ziel nicht übernommen.')));
    component.sendAddress();
    fixture.detectChanges();
    expect(el('.tesla-navigation__error')?.textContent).toContain('nicht übernommen');
  });

  it('suggests addresses after a pause and only from three characters', fakeAsync(() => {
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.onAddressChange('Fr');
    tick(400);
    expect(service.searchAddresses).not.toHaveBeenCalled();

    component.onAddressChange('Frank');
    component.onAddressChange('Frankfurter');
    tick(400);
    fixture.detectChanges();
    expect(service.searchAddresses).toHaveBeenCalledOnceWith('Frankfurter');
    expect(el('.tesla-navigation__suggestion')?.textContent).toContain('Frankfurter Straße 5');
  }));

  it('shows the picked address on a map and sends it as coordinates', fakeAsync(() => {
    updates.next({ configured: true, vehicle: { latitude: 50.2, longitude: 8.7 } } as TeslaStatus);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.onAddressChange('Frankfurter');
    tick(400);
    fixture.detectChanges();
    (el('.tesla-navigation__suggestion') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el('.tesla-navigation__suggestions')).toBeNull();
    expect(el('.tesla-navigation__map')).not.toBeNull();

    component.sendAddress();
    expect(service.sendDestination).toHaveBeenCalledOnceWith(
      { latitude: 50.19, longitude: 8.74, name: 'Frankfurter Straße 5, 61118 Bad Vilbel' });

    component.onAddressChange('Frankfurter Straße 7');
    fixture.detectChanges();
    expect(el('.tesla-navigation__map')).toBeNull();
    tick(400);
  }));

  it('hints when suggestions are unavailable', fakeAsync(() => {
    updates.next({ configured: true } as TeslaStatus);
    fixture.detectChanges();
    service.searchAddresses.and.returnValue(throwError(() => new Error('down')));
    fixture.componentInstance.onAddressChange('Berlin');
    tick(400);
    fixture.detectChanges();
    expect(el('.tesla-navigation__hint')?.textContent).toContain('nicht verfügbar');
  }));
});
