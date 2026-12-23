import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { EMPTY, of } from 'rxjs';
import { COLLAPSE_MS, TeslaComponent, TESLA_PAGE_SECTIONS } from './tesla.component';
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

  function header(key: string): HTMLButtonElement {
    return fixture.nativeElement.querySelector(`[data-section="${key}"] .tesla-page__toggle`);
  }

  it('starts with every feature card collapsed', () => {
    const toggles = fixture.nativeElement.querySelectorAll('.tesla-page__toggle') as NodeListOf<HTMLElement>;
    expect(toggles.length).toBe(TESLA_PAGE_SECTIONS.length);
    toggles.forEach(t => expect(t.getAttribute('aria-expanded')).toBe('false'));
    expect(fixture.nativeElement.querySelector('app-tesla-map')).toBeNull();
    expect(fixture.nativeElement.querySelector('app-tesla-drives')).toBeNull();
  });

  it('opens a card on tap and removes its content after the collapse animation', fakeAsync(() => {
    header('drives').click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-tesla-drives')).not.toBeNull();
    expect(header('drives').getAttribute('aria-expanded')).toBe('true');

    header('drives').click();
    fixture.detectChanges();
    expect(header('drives').getAttribute('aria-expanded')).toBe('false');
    expect(fixture.nativeElement.querySelector('app-tesla-drives')).withContext('still collapsing').not.toBeNull();

    tick(COLLAPSE_MS);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-tesla-drives')).toBeNull();
  }));

  it('keeps the content when a closing card is opened again', fakeAsync(() => {
    header('drives').click();
    header('drives').click();
    header('drives').click();
    tick(COLLAPSE_MS);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-tesla-drives')).not.toBeNull();
  }));

  it('shows one title per card', () => {
    header('cost').click();
    fixture.detectChanges();
    const title = fixture.nativeElement.querySelector('[data-section="cost"] .tesla-consumption__title') as HTMLElement | null;
    if (title) {
      expect(getComputedStyle(title).display).toBe('none');
    }
  });

  it('shows all Tesla feature cards once opened', () => {
    TESLA_PAGE_SECTIONS.forEach(section => header(section.key).click());
    fixture.detectChanges();
    for (const tag of ['app-tesla-map', 'app-tesla-charging-panel', 'app-tesla-climate', 'app-tesla-openings',
      'app-tesla-tires', 'app-tesla-battery', 'app-tesla-drives', 'app-tesla-charges', 'app-tesla-idles']) {
      expect(fixture.nativeElement.querySelector(tag)).withContext(tag).not.toBeNull();
    }
  });

  it('hides the map when no Tesla is configured', () => {
    header('map').click();
    fixture.detectChanges();
    const map = fixture.nativeElement.querySelector('app-tesla-map') as HTMLElement;
    expect(map.hidden).toBeTrue();
  });

  function headPosition(key: string, cardWidth: number): string {
    const card = fixture.nativeElement.querySelector(`[data-section="${key}"]`) as HTMLElement;
    card.style.width = `${cardWidth}px`;
    const head = card.querySelector('.tesla-page__body-inner > * > :first-child > [class$="__head"]') as HTMLElement;
    return getComputedStyle(head).position;
  }

  it('moves header controls into the title row only when the card is wide enough for them', () => {
    header('battery').click();
    header('vehicle-views').click();
    fixture.detectChanges();

    expect(headPosition('battery', 526)).toBe('static');
    expect(headPosition('battery', 632)).toBe('absolute');
    expect(headPosition('vehicle-views', 632)).withContext('half-width card').toBe('static');
    expect(headPosition('vehicle-views', 1000)).toBe('absolute');
  });
});
