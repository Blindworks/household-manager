import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReplaySubject, of, throwError } from 'rxjs';
import { TeslaNavigationComponent } from './tesla-navigation.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';

describe('TeslaNavigationComponent', () => {
  let fixture: ComponentFixture<TeslaNavigationComponent>;
  let service: jasmine.SpyObj<TeslaService>;
  let updates: ReplaySubject<TeslaStatus>;

  beforeEach(() => {
    updates = new ReplaySubject<TeslaStatus>(1);
    service = jasmine.createSpyObj<TeslaService>('TeslaService', ['getDestinationPlaces', 'sendDestination'],
      { statusUpdates$: updates.asObservable() });
    service.getDestinationPlaces.and.returnValue(of([{ id: 7, name: 'Büro' }]));
    service.sendDestination.and.returnValue(of({ configured: true } as TeslaStatus));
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
});
