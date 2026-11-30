import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { EMPTY, of } from 'rxjs';
import { TeslaComponent } from './tesla.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaTiresService } from '../../services/tesla-tires.service';
import { TeslaStatus } from '../../models/tesla.model';
import { WeatherService } from '../../services/weather.service';
import { AppearanceService } from '../../services/appearance.service';

describe('TeslaComponent', () => {
  let fixture: ComponentFixture<TeslaComponent>;
  let tesla: jasmine.SpyObj<TeslaService>;

  beforeEach(async () => {
    tesla = jasmine.createSpyObj<TeslaService>('TeslaService', ['getStatus', 'imageUrl', 'getDestinationPlaces'], { statusUpdates$: EMPTY });
    tesla.getStatus.and.returnValue(of({ configured: false } as TeslaStatus));
    tesla.getDestinationPlaces.and.returnValue(of([]));
    await TestBed.configureTestingModule({
      imports: [TeslaComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: TeslaService, useValue: tesla },
        {
          provide: TeslaTiresService,
          useValue: jasmine.createSpyObj('TeslaTiresService', {
            getTires: of({ configured: false, lowPressureBar: 2.6, lowTires: [] })
          })
        },
        { provide: WeatherService, useValue: jasmine.createSpyObj('WeatherService', { getOverview: of(null) }) },
        { provide: AppearanceService, useValue: { isLight$: of(false) } }
      ]
    }).compileComponents();
    fixture = TestBed.createComponent(TeslaComponent);
    fixture.detectChanges();
  });

  it('shows the setup hint when no Tesla is configured', () => {
    const hint = fixture.nativeElement.querySelector('.tesla-card__hint');
    expect(hint?.textContent).toContain('Kein Tesla eingerichtet');
  });

  it('shows all Tesla feature cards', () => {
    for (const tag of ['app-tesla-map', 'app-tesla-charging-panel', 'app-tesla-climate', 'app-tesla-openings',
      'app-tesla-tires', 'app-tesla-battery', 'app-tesla-drives', 'app-tesla-charges', 'app-tesla-idles']) {
      expect(fixture.nativeElement.querySelector(tag)).withContext(tag).not.toBeNull();
    }
  });

  it('hides the map when no Tesla is configured', () => {
    const map = fixture.nativeElement.querySelector('app-tesla-map') as HTMLElement;
    expect(map.hidden).toBeTrue();
  });
});
