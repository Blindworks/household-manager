import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { TeslaOpeningsComponent } from './tesla-openings.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaStatus } from '../../models/tesla.model';

describe('TeslaOpeningsComponent', () => {
  let fixture: ComponentFixture<TeslaOpeningsComponent>;
  let service: jasmine.SpyObj<TeslaService>;

  const closed: TeslaStatus = {
    configured: true,
    vehicle: {
      vin: 'V1', locked: true,
      openings: { driverFrontDoor: false, frunk: false, trunk: false, driverFrontWindow: false }
    }
  };

  function create(status: TeslaStatus): void {
    service.getStatus.and.returnValue(of(status));
    fixture = TestBed.createComponent(TeslaOpeningsComponent);
    fixture.detectChanges();
  }

  function button(command: string): HTMLButtonElement {
    return fixture.nativeElement.querySelector(`[data-command="${command}"]`);
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<TeslaService>('TeslaService', ['getStatus', 'sendCommand', 'sideImageUrl']);
    service.sideImageUrl.and.callFake((v: string) => `/side?v=${v}`);
    TestBed.configureTestingModule({
      imports: [TeslaOpeningsComponent],
      providers: [{ provide: TeslaService, useValue: service }]
    });
  });

  it('stays hidden without a vehicle', () => {
    create({ configured: false });
    expect(fixture.nativeElement.querySelector('.tesla-openings')).toBeNull();
  });

  it('shows everything closed and the lock state', () => {
    create(closed);
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Türen, Klappen und Fenster zu');
    expect(text).toContain('Verriegelt');
  });

  it('shows the side photo with markers on the open parts', () => {
    create({
      configured: true,
      sideImageVersion: 'abc',
      vehicle: { vin: 'V1', openings: { passengerFrontDoor: true, driverFrontDoor: true, trunk: true, frunk: false } }
    });
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.tesla-openings__image')?.getAttribute('src')).toBe('/side?v=abc');
    expect(el.querySelector('svg.tesla-openings__car')).toBeNull();
    expect(el.querySelector('[data-spot="frontDoor"]')?.getAttribute('title')).toBe('Fahrertür, Beifahrertür');
    expect(el.querySelector('[data-spot="trunk"]')).toBeTruthy();
    expect(el.querySelector('[data-spot="frunk"]')).toBeNull();
  });

  it('shows the Model 3 top view with one marker per open part', () => {
    create({
      configured: true,
      sideImageVersion: 'abc',
      vehicle: {
        vin: 'V1', carType: 'model3',
        openings: { passengerFrontDoor: true, driverRearWindow: true, frunk: false }
      }
    });
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.tesla-openings__top .tesla-openings__image')?.getAttribute('src'))
      .toBe('assets/tesla/model3-top.png');
    expect(el.querySelector('[data-spot]')).toBeNull();
    expect(el.querySelector('[data-part="passengerFrontDoor"]')?.getAttribute('title')).toBe('Beifahrertür');
    expect(el.querySelector('[data-part="driverRearWindow"]')?.classList)
      .toContain('tesla-openings__marker--window');
    expect(el.querySelector('[data-part="driverFrontDoor"]')).toBeNull();
    expect(el.querySelector('[data-part="frunk"]')).toBeNull();
  });

  it('falls back to the side photo when the top view fails to load', () => {
    create({ ...closed, sideImageVersion: 'abc', vehicle: { ...closed.vehicle!, carType: 'model3' } });
    const img: HTMLImageElement = fixture.nativeElement.querySelector('.tesla-openings__top img');
    img.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.tesla-openings__image')?.getAttribute('src')).toBe('/side?v=abc');
  });

  it('falls back to the drawing when the side photo fails to load', () => {
    create({ ...closed, sideImageVersion: 'abc' });
    const img: HTMLImageElement = fixture.nativeElement.querySelector('.tesla-openings__image');
    img.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.tesla-openings__image')).toBeNull();
    expect(fixture.nativeElement.querySelector('svg.tesla-openings__car')).toBeTruthy();
  });

  it('highlights open parts on the top view', () => {
    create({
      configured: true,
      vehicle: { vin: 'V1', openings: { passengerFrontDoor: true, trunk: true, driverRearWindow: true } }
    });
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('[data-part="passengerFrontDoor"]')?.classList)
      .toContain('tesla-openings__part--open');
    expect(el.querySelector('[data-part="driverFrontDoor"]')?.classList)
      .not.toContain('tesla-openings__part--open');
    expect(el.textContent).toContain('Beifahrertür, Kofferraum, Fenster hinten links offen');
    expect(button('CLOSE_WINDOWS')).toBeTruthy();
    expect(button('VENT_WINDOWS')).toBeNull();
  });

  it('asks before opening the frunk and sends after the fresh read', () => {
    create(closed);
    service.sendCommand.and.returnValue(of(closed));

    button('OPEN_FRUNK').click();
    fixture.detectChanges();
    expect(service.sendCommand).not.toHaveBeenCalled();

    (fixture.nativeElement.querySelector('.tesla-openings__btn--strong') as HTMLButtonElement).click();
    expect(service.sendCommand).toHaveBeenCalledWith('OPEN_FRUNK');
  });

  it('does not toggle the trunk shut when it was opened elsewhere meanwhile', () => {
    create(closed);
    button('TOGGLE_TRUNK').click();
    fixture.detectChanges();

    service.getStatus.and.returnValue(of({
      configured: true,
      vehicle: { vin: 'V1', openings: { trunk: true } }
    }));
    (fixture.nativeElement.querySelector('.tesla-openings__btn--strong') as HTMLButtonElement).click();

    expect(service.sendCommand).not.toHaveBeenCalled();
  });

  it('closes windows without asking', () => {
    const vented: TeslaStatus = { configured: true, vehicle: { vin: 'V1', openings: { driverFrontWindow: true } } };
    create(vented);
    service.sendCommand.and.returnValue(of(closed));

    button('CLOSE_WINDOWS').click();

    expect(service.sendCommand).toHaveBeenCalledWith('CLOSE_WINDOWS');
  });

  it('disables the buttons while driving', () => {
    create({ configured: true, vehicle: { vin: 'V1', shiftState: 'D', openings: { frunk: false } } });
    expect(button('OPEN_FRUNK').disabled).toBeTrue();
    expect(fixture.nativeElement.textContent).toContain('Während der Fahrt');
  });
});
