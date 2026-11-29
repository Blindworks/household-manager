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
    tesla = jasmine.createSpyObj<TeslaService>('TeslaService', ['getStatus', 'sendClimate']);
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
});
