import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { TeslaClimateComponent } from './tesla-climate.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaClimateState, TeslaStatus } from '../../models/tesla.model';

function status(climate: Partial<TeslaClimateState>): TeslaStatus {
  return {
    configured: true,
    vehicle: {
      climate: {
        driverTemp: 21,
        passengerTemp: 21,
        minTemp: 15,
        maxTemp: 28,
        seatHeaterFrontLeft: 0,
        seatHeaterFrontRight: 0,
        steeringWheelHeater: false,
        climateKeeperMode: 'OFF',
        ...climate
      }
    }
  } as TeslaStatus;
}

describe('TeslaClimateComponent', () => {
  let fixture: ComponentFixture<TeslaClimateComponent>;
  let tesla: jasmine.SpyObj<TeslaService>;

  function create(initial: TeslaStatus): void {
    tesla.getStatus.and.returnValue(of(initial));
    fixture = TestBed.createComponent(TeslaClimateComponent);
    fixture.detectChanges();
  }

  function click(control: string): void {
    const button = fixture.nativeElement.querySelector(`[data-control="${control}"]`) as HTMLButtonElement;
    expect(button).withContext(control).not.toBeNull();
    button.click();
    fixture.detectChanges();
  }

  beforeEach(async () => {
    tesla = jasmine.createSpyObj<TeslaService>('TeslaService', ['getStatus', 'sendClimate', 'sendCommand']);
    await TestBed.configureTestingModule({
      imports: [TeslaClimateComponent],
      providers: [{ provide: TeslaService, useValue: tesla }]
    }).compileComponents();
  });

  it('renders nothing without climate data', () => {
    create({ configured: true, vehicle: {} } as TeslaStatus);
    expect(fixture.nativeElement.querySelector('.tesla-climate')).toBeNull();
  });

  it('collects temperature taps and sends one command', fakeAsync(() => {
    create(status({}));
    tesla.sendClimate.and.returnValue(of(status({ driverTemp: 22 })));

    click('temp-up');
    click('temp-up');
    expect(tesla.sendClimate).not.toHaveBeenCalled();
    tick(TeslaClimateComponent.TEMPERATURE_DEBOUNCE_MS);

    expect(tesla.sendClimate).toHaveBeenCalledOnceWith({ action: 'SET_TEMPERATURE', driverTemp: 22, passengerTemp: 22 });
    fixture.destroy();
  }));

  it('cycles a seat heater to the next level', () => {
    create(status({ seatHeaterFrontLeft: 3 }));
    tesla.sendClimate.and.returnValue(of(status({})));

    click('heater-FRONT_LEFT');

    expect(tesla.sendClimate).toHaveBeenCalledOnceWith({ action: 'SEAT_HEATER', seat: 'FRONT_LEFT', level: 0 });
  });

  it('asks before leaving dog mode and re-reads the state', () => {
    create(status({ climateKeeperMode: 'DOG' }));
    tesla.sendClimate.and.returnValue(of(status({ climateKeeperMode: 'OFF' })));

    click('keeper-OFF');
    expect(tesla.sendClimate).not.toHaveBeenCalled();
    (fixture.nativeElement.querySelector('.tesla-climate__btn--danger') as HTMLButtonElement).click();

    expect(tesla.getStatus).toHaveBeenCalledTimes(2);
    expect(tesla.sendClimate).toHaveBeenCalledOnceWith({ action: 'CLIMATE_KEEPER', mode: 'OFF' });
  });

  it('sends nothing when dog mode is already off on confirm', () => {
    create(status({ climateKeeperMode: 'DOG' }));
    click('keeper-OFF');
    tesla.getStatus.and.returnValue(of(status({ climateKeeperMode: 'OFF' })));

    (fixture.nativeElement.querySelector('.tesla-climate__btn--danger') as HTMLButtonElement).click();

    expect(tesla.sendClimate).not.toHaveBeenCalled();
  });

  it('shows the error of a failed command', () => {
    create(status({}));
    tesla.sendClimate.and.returnValue(throwError(() => new Error('Auto nicht erreichbar')));

    click('wheel');

    expect(fixture.nativeElement.querySelector('.tesla-climate__error').textContent).toContain('Auto nicht erreichbar');
  });

  describe('climate', () => {
    function withClimate(on: boolean): TeslaStatus {
      const base = status({});
      return { ...base, vehicle: { ...base.vehicle!, climateOn: on } } as TeslaStatus;
    }

    it('switches the climate on when it is off', () => {
      create(withClimate(false));
      tesla.sendCommand.and.returnValue(of(withClimate(true)));

      click('climate');

      expect(tesla.sendCommand).toHaveBeenCalledOnceWith('START_CLIMATE');
      expect(fixture.nativeElement.querySelector('[data-control="climate"]').classList)
        .toContain('tesla-climate__btn--active');
    });

    it('switches the climate off when it is on', () => {
      create(withClimate(true));
      tesla.sendCommand.and.returnValue(of(withClimate(false)));

      click('climate');

      expect(tesla.sendCommand).toHaveBeenCalledOnceWith('STOP_CLIMATE');
    });
  });

  describe('defrost', () => {
    function withDefrost(on: boolean): TeslaStatus {
      const base = status({});
      return { ...base, vehicle: { ...base.vehicle!, defrostOn: on } } as TeslaStatus;
    }

    it('starts defrosting when it is off', () => {
      create(withDefrost(false));
      tesla.sendCommand.and.returnValue(of(withDefrost(true)));

      click('defrost');

      expect(tesla.sendCommand).toHaveBeenCalledOnceWith('START_DEFROST');
      expect(fixture.nativeElement.querySelector('[data-control="defrost"]').classList)
        .toContain('tesla-climate__btn--active');
    });

    it('stops defrosting when it is on', () => {
      create(withDefrost(true));
      tesla.sendCommand.and.returnValue(of(withDefrost(false)));

      click('defrost');

      expect(tesla.sendCommand).toHaveBeenCalledOnceWith('STOP_DEFROST');
    });
  });

  describe('Model 3 top view', () => {
    function model3(climate: Partial<TeslaClimateState>): TeslaStatus {
      const base = status(climate);
      return { ...base, vehicle: { ...base.vehicle!, carType: 'model3', insideTemp: 11, outsideTemp: 4 } } as TeslaStatus;
    }

    it('places heat icons on the seats and the wheel, lit when on', () => {
      create(model3({ seatHeaterFrontLeft: 2, steeringWheelHeater: true, seatHeaterRearCenter: 0 }));
      const el: HTMLElement = fixture.nativeElement;

      expect(el.querySelector('.tesla-climate__car-image')).not.toBeNull();
      expect(el.querySelector('[data-control="heater-FRONT_LEFT"]')!.classList).toContain('tesla-climate__spot--on');
      expect(el.querySelector('[data-control="heater-FRONT_RIGHT"]')!.classList).not.toContain('tesla-climate__spot--on');
      expect(el.querySelector('[data-control="heater-REAR_CENTER"]')).not.toBeNull();
      expect(el.querySelector('[data-control="wheel"]')!.classList).toContain('tesla-climate__spot--on');
      expect(el.querySelector('.tesla-climate__seat')).toBeNull();
      expect(el.querySelector('.tesla-climate__temps')!.textContent).toContain('Innenraum 11,0 °C');
      expect(el.querySelector('.tesla-climate__temps')!.textContent).toContain('Außen 4,0 °C');
    });

    it('cycles a seat heater when its icon is tapped', () => {
      create(model3({ seatHeaterFrontRight: 1 }));
      tesla.sendClimate.and.returnValue(of(model3({ seatHeaterFrontRight: 2 })));

      click('heater-FRONT_RIGHT');

      expect(tesla.sendClimate).toHaveBeenCalledOnceWith({ action: 'SEAT_HEATER', seat: 'FRONT_RIGHT', level: 2 });
    });

    it('falls back to the button grid when the image fails to load', () => {
      create(model3({}));
      fixture.nativeElement.querySelector('.tesla-climate__car-image').dispatchEvent(new Event('error'));
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelector('.tesla-climate__car')).toBeNull();
      expect(fixture.nativeElement.querySelector('.tesla-climate__seat')).not.toBeNull();
    });
  });
});
