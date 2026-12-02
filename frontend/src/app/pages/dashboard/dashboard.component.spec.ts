import { ComponentFixture, TestBed, fakeAsync, tick, discardPeriodicTasks } from '@angular/core/testing';
import { registerLocaleData } from '@angular/common';
import localeDe from '@angular/common/locales/de';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { of, throwError } from 'rxjs';
import { delay } from 'rxjs/operators';
import { DashboardComponent } from './dashboard.component';
import { SwitchService } from '../../services/switch.service';
import { WeatherService } from '../../services/weather.service';
import { EnergyLiveService } from '../../services/energy-live.service';
import { AnkerSolixService } from '../../services/ankersolix.service';
import { TemperatureService } from '../../services/temperature.service';
import { WasteCollectionService } from '../../services/waste-collection.service';
import { ModeService } from '../../services/mode.service';
import { ModeQuickAccessService } from '../../services/mode-quick-access.service';
import { SystemService } from '../../services/system.service';
import { NukiService } from '../../services/nuki.service';
import { SwitchEntity } from '../../models/switch.model';
import { ModeEntity } from '../../models/mode.model';
import { NukiLock } from '../../models/nuki.model';
import { PowerConsumerService } from '../../services/power-consumer.service';
import { PowerConsumer } from '../../models/power-consumer.model';
import { CalendarService } from '../../services/calendar.service';
import { CalendarOccurrence } from '../../models/calendar-event.model';
import { CurrentTemperatureReading } from '../../models/temperature.model';
import { EntityStateService } from '../../services/entity-state.service';
import { EntityState } from '../../models/entity-state.model';
import { PresenceService } from '../../services/presence.service';
import { AgentService } from '../../services/agent.service';
import { AgentSummary } from '../../models/agent.model';
import { PresencePersonStatus, PresenceStatusResponse } from '../../models/presence.model';
import { PetSupplyService } from '../../services/pet-supply.service';
import { PetSupply } from '../../models/pet-supply.model';
import { LaundryService } from '../../services/laundry.service';
import { LaundryState } from '../../models/laundry.model';
import { GroceryService } from '../../services/grocery.service';
import { GroceryDeal, GrocerySummaryItem } from '../../models/grocery.model';

// `presenceLabel` formatiert die Abwesenheitszeit ueber `formatDate(..., 'de')`.
// Karma laedt `main.ts` nicht, das Locale muss hier also selbst registriert
// werden — sonst wirft genau dieser Zweig „Missing locale data for 'de'".
registerLocaleData(localeDe);

/**
 * Kontakte kommen aus zwei Abfragen (Zigbee und Dirigera); ein Stub per returnValue
 * lieferte dieselben Entitaeten doppelt. Antwortet deshalb nach Quelle.
 */
function contactsBySource(zigbee: EntityState[], dirigera: EntityState[] = []) {
  return (_domain?: string, source?: string) =>
    of(source === 'ZIGBEE' ? zigbee : source === 'DIRIGERA' ? dirigera : []);
}

describe('DashboardComponent (Schalter)', () => {
  let switchServiceSpy: jasmine.SpyObj<SwitchService>;

  const entity = (overrides: Partial<SwitchEntity> = {}): SwitchEntity => ({
    entityId: 'switch.kasa_abc',
    domain: 'SWITCH',
    source: 'KASA',
    displayName: 'Stehlampe',
    state: 'off',
    available: true,
    icon: 'toggle_on',
    confirmRequired: false,
    toggleCount: 3,
    lastToggledAt: null,
    ...overrides
  });

  beforeEach(async () => {
    switchServiceSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchServiceSpy.getSwitches.and.returnValue(of([entity()]));
    switchServiceSpy.toggle.and.returnValue(of(entity({ state: 'on' })));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        // Das Dashboard nutzt routerLink und braucht daher einen Router.
        provideRouter([]),
        // Das Dashboard zieht fuer die Hub-Meldung den WasteCollectionService, der
        // HttpClient injiziert. Hier gegen das Test-Backend gelegt statt gestubbt:
        // diese Specs pruefen die Schalter, nicht die Muellabfuhr.
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SwitchService, useValue: switchServiceSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('oeffnet den Wetterbericht ueber den DWD-Block und laedt frisch nach', fakeAsync(() => {
    const weatherService = TestBed.inject(WeatherService) as jasmine.SpyObj<WeatherService>;
    weatherService.getOverview.and.returnValue(of({
      stationId: '10637',
      current: {
        time: '2026-11-24T06:00:00', temperature: -3, precipitation: 0, windSpeed: 9.3,
        windDirection: 63, humidity: 90, pressure: 1020, icon: 2
      },
      hourlyForecast: [],
      dailyForecast: [],
      warnings: [],
      nextRain: null
    }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    weatherService.getOverview.calls.reset();
    const root = fixture.nativeElement as HTMLElement;

    root.querySelector<HTMLButtonElement>('.lumina__weather-report-button')!.click();
    fixture.detectChanges();

    expect(weatherService.getOverview).toHaveBeenCalledTimes(1);
    expect(root.querySelector('.lumina__dialog--weather')!.textContent).toContain('-3,0 °C');

    root.querySelector<HTMLButtonElement>('.lumina__dialog--weather .lumina__dialog-close')!.click();
    fixture.detectChanges();
    expect(root.querySelector('.lumina__dialog--weather')).toBeNull();

    discardPeriodicTasks();
  }));

  it('laedt die meistgenutzten Schalter fuer die Kachel', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(switchServiceSpy.getSwitches).toHaveBeenCalledWith(12, 'tile');
    expect(fixture.componentInstance.topSwitches.length).toBe(1);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Stehlampe');

    discardPeriodicTasks();
  }));

  it('schaltet optimistisch und uebernimmt den Zustand aus der Antwort', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleSwitch(entity({ state: 'off' }));
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.topSwitches[0].state).toBe('on');

    discardPeriodicTasks();
  }));

  it('setzt den Zustand bei einem Schaltfehler zurueck', fakeAsync(() => {
    switchServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleSwitch(entity({ state: 'off' }));
    tick();

    expect(fixture.componentInstance.topSwitches[0].state).toBe('off');
    expect(fixture.componentInstance.switchError).toContain('Stehlampe');

    discardPeriodicTasks();
  }));

  it('oeffnet den Dialog und laedt dafuer alle Schalter', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    switchServiceSpy.getSwitches.calls.reset();

    fixture.componentInstance.openSwitchDialog();
    tick();

    expect(fixture.componentInstance.switchDialogOpen).toBeTrue();
    expect(switchServiceSpy.getSwitches).toHaveBeenCalledWith();

    discardPeriodicTasks();
  }));

  it('laedt beim Schliessen des Dialogs die Kachel neu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openSwitchDialog();
    tick();
    switchServiceSpy.getSwitches.calls.reset();

    fixture.componentInstance.closeSwitchDialog();
    tick();

    expect(fixture.componentInstance.switchDialogOpen).toBeFalse();
    expect(switchServiceSpy.getSwitches).toHaveBeenCalledWith(12, 'tile');

    discardPeriodicTasks();
  }));

  it('loescht einen alten Fehler, sobald frische Daten ankommen', fakeAsync(() => {
    switchServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleSwitch(entity({ state: 'off' }));
    tick();
    expect(fixture.componentInstance.switchError).not.toBeNull();

    tick(30000);

    expect(fixture.componentInstance.switchError).toBeNull();

    discardPeriodicTasks();
  }));

  it('traegt einen Fehler aus dem Dialog nicht auf die Kachel', fakeAsync(() => {
    switchServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openSwitchDialog();
    tick();
    fixture.componentInstance.toggleSwitch(entity({ state: 'off' }));
    tick();
    expect(fixture.componentInstance.switchError).not.toBeNull();

    fixture.componentInstance.closeSwitchDialog();
    tick();

    expect(fixture.componentInstance.switchError).toBeNull();

    discardPeriodicTasks();
  }));

  it('oeffnet bei Bestaetigungspflicht den Dialog statt zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleSwitch(entity({ confirmRequired: true, state: 'on' }));
    tick();

    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.confirmSwitch?.entityId).toBe('switch.kasa_abc');

    discardPeriodicTasks();
  }));

  it('schaltet nach Bestaetigung im Dialog und schliesst ihn', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const guarded = entity({ confirmRequired: true, state: 'on' });
    // confirmToggle loest den Schalter ueber die entityId in topSwitches neu auf (Schutz
    // gegen einen zwischenzeitlichen Refresh) - die Kachel muss ihn deshalb hier schon
    // mit state 'on' enthalten, genau wie beim echten Klick aus der Liste.
    fixture.componentInstance.topSwitches = [guarded];
    fixture.componentInstance.toggleSwitch(guarded);

    fixture.componentInstance.confirmToggle(guarded);
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.confirmSwitch).toBeNull();
    // switchServiceSpy.toggle liefert im gesamten describe-Block immer eine feste
    // Antwort mit state: 'on' (siehe beforeEach) - unabhaengig davon, was gesendet
    // wurde. Der optimistische Zwischenzustand 'off' wird dadurch sofort wieder
    // ueberschrieben; der real erwartete Endzustand ist deshalb 'on', nicht 'off'.
    // Zugleich ist genau diese Zusicherung der einzige Nachweis in allen 67 Specs
    // dieser Datei, dass die Service-Antwort ueberhaupt angewandt wird - nicht
    // abschwaechen oder entfernen, ohne diese Abdeckung anderswo zu ersetzen.
    expect(fixture.componentInstance.topSwitches[0].state).toBe('on');

    discardPeriodicTasks();
  }));

  it('schaltet nicht ein, wenn ein Refresh den Schalter zwischenzeitlich als aus meldet', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const guarded = entity({ confirmRequired: true, state: 'on' });
    fixture.componentInstance.topSwitches = [guarded];
    fixture.componentInstance.toggleSwitch(guarded);

    // Hintergrund-Refresh ERSETZT das Array-Element - hier: schon aus.
    fixture.componentInstance.topSwitches = [{ ...guarded, state: 'off' }];
    fixture.componentInstance.confirmToggle(guarded);
    tick();

    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.confirmSwitch).toBeNull();

    discardPeriodicTasks();
  }));

  it('schaltet trotzdem, wenn der Schalter in beiden Listen nicht mehr auffindbar ist', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const guarded = entity({ confirmRequired: true, state: 'on' });
    fixture.componentInstance.topSwitches = [guarded];
    fixture.componentInstance.toggleSwitch(guarded);

    // Ein fehlgeschlagener 30s-Refresh leert topSwitches (catchError(() => of([])),
    // dashboard.component.ts:1511); allSwitches bleibt hier leer, weil der grosse
    // Dialog nicht offen ist. "Nicht gefunden" darf nicht als "ist aus" gelesen
    // werden - toggleSwitch oeffnet den Dialog nur bei state === 'on'.
    fixture.componentInstance.topSwitches = [];
    fixture.componentInstance.confirmToggle(guarded);
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.confirmSwitch).toBeNull();

    discardPeriodicTasks();
  }));

  it('abbrechen schliesst den Bestaetigungsdialog ohne zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleSwitch(entity({ confirmRequired: true, state: 'on' }));

    fixture.componentInstance.closeConfirmDialog();
    tick();

    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.confirmSwitch).toBeNull();

    discardPeriodicTasks();
  }));

  it('schalter ohne bestaetigungspflicht schalten weiterhin direkt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleSwitch(entity({ state: 'off' }));
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.confirmSwitch).toBeNull();

    discardPeriodicTasks();
  }));

  it('bestaetigungspflichtiger schalter im schalter-dialog oeffnet den bestaetigungsdialog darueber', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openSwitchDialog();
    tick();
    const guarded = entity({ confirmRequired: true, state: 'on' });
    // confirmToggle loest ueber die entityId in allSwitches neu auf (der Dialog laedt
    // ueber diese Liste, nicht ueber topSwitches) - siehe Kommentar oben.
    fixture.componentInstance.allSwitches = [guarded];

    fixture.componentInstance.toggleSwitch(guarded);
    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.switchDialogOpen).toBeTrue();
    expect(fixture.componentInstance.confirmSwitch?.entityId).toBe('switch.kasa_abc');

    fixture.componentInstance.confirmToggle(guarded);
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.confirmSwitch).toBeNull();
    expect(fixture.componentInstance.switchDialogOpen).toBeTrue();

    discardPeriodicTasks();
  }));

  it('einschalten eines geschuetzten schalters fragt nicht nach', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleSwitch(entity({ confirmRequired: true, state: 'off' }));
    tick();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('switch.kasa_abc');
    expect(fixture.componentInstance.confirmSwitch).toBeNull();

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Muellabfuhr-Meldung im Intelligence Hub)', () => {
  let wasteServiceSpy: jasmine.SpyObj<WasteCollectionService>;

  /** Der Hub rendert jede Meldung als .lumina__insight — inklusive der Muellabfuhr. */
  function insightTexts(fixture: ComponentFixture<DashboardComponent>): string[] {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight')
    ).map(element => (element.textContent ?? '').replace(/\s+/g, ' ').trim());
  }

  beforeEach(async () => {
    wasteServiceSpy = jasmine.createSpyObj('WasteCollectionService', ['getUpcoming']);
    wasteServiceSpy.getUpcoming.and.returnValue(of([
      { date: '2026-07-17', label: 'Hausmüll', daysUntil: 1 }
    ]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: WasteCollectionService, useValue: wasteServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigt die Termine als Meldung im Hub', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture)[0]).toContain('Müllabfuhr');
    expect(insightTexts(fixture)[0]).toContain('Morgen: Hausmüll');

    discardPeriodicTasks();
  }));

  it('ruft getUpcoming ohne days auf, damit das konfigurierte Fenster gilt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(wasteServiceSpy.getUpcoming).toHaveBeenCalledWith();

    discardPeriodicTasks();
  }));

  it('zeigt ohne anstehende Termine die Ruhemeldung', fakeAsync(() => {
    wasteServiceSpy.getUpcoming.and.returnValue(of([]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture).join(' ')).not.toContain('Müllabfuhr');
    expect(insightTexts(fixture)[0]).toContain('Alles ruhig');

    discardPeriodicTasks();
  }));

  it('verschweigt die Meldung bei einem API-Fehler, statt das Dashboard zu stoeren', fakeAsync(() => {
    wasteServiceSpy.getUpcoming.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture).join(' ')).not.toContain('Müllabfuhr');
    expect(insightTexts(fixture)[0]).toContain('Alles ruhig');

    discardPeriodicTasks();
  }));

  it('aktualisiert die Meldung kurz nach Mitternacht, damit "Morgen" nicht stehen bleibt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    wasteServiceSpy.getUpcoming.calls.reset();
    wasteServiceSpy.getUpcoming.and.returnValue(of([
      { date: '2026-07-17', label: 'Hausmüll', daysUntil: 0 }
    ]));

    // Bis kurz nach dem naechsten Mitternachtswechsel, aber vor dem stuendlichen Takt.
    const now = new Date();
    const midnight = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, 0, 0, 5);
    tick(midnight.getTime() - now.getTime());
    fixture.detectChanges();

    expect(wasteServiceSpy.getUpcoming).toHaveBeenCalled();
    expect(insightTexts(fixture)[0]).toContain('Heute: Hausmüll');

    discardPeriodicTasks();
  }));

  it('zeigt jeden Muelltermin als eigenen Eintrag', fakeAsync(() => {
    wasteServiceSpy.getUpcoming.and.returnValue(of([
      { date: '2026-07-17', label: 'Biotonne', daysUntil: 1 },
      { date: '2026-07-18', label: 'Gelbe Tonne', daysUntil: 2 }
    ]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const texts = insightTexts(fixture);
    expect(texts[0]).toContain('Morgen: Biotonne');
    expect(texts[0]).not.toContain('Gelbe Tonne');
    expect(texts[1]).toContain('Übermorgen: Gelbe Tonne');

    discardPeriodicTasks();
  }));

  it('blendet die heutige Abfuhr kurz nach 10 Uhr aus', fakeAsync(() => {
    wasteServiceSpy.getUpcoming.and.returnValue(of([
      { date: '2026-07-17', label: 'Hausmüll', daysUntil: 0 }
    ]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    wasteServiceSpy.getUpcoming.calls.reset();

    // Bis kurz nach dem naechsten 10-Uhr-Zeitpunkt (heute oder morgen).
    const now = new Date();
    const ten = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 10, 0, 6);
    if (ten.getTime() <= now.getTime()) {
      ten.setDate(ten.getDate() + 1);
    }
    tick(ten.getTime() - now.getTime());
    fixture.detectChanges();

    expect(wasteServiceSpy.getUpcoming).toHaveBeenCalled();
    expect(insightTexts(fixture).join(' ')).not.toContain('Hausmüll');

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Kalender-Termine im Intelligence Hub)', () => {
  let calendarServiceSpy: jasmine.SpyObj<CalendarService>;
  let wasteServiceSpy: jasmine.SpyObj<WasteCollectionService>;

  const occurrence = (overrides: Partial<CalendarOccurrence> = {}): CalendarOccurrence => ({
    eventId: 1,
    occurrenceDate: '2026-07-26',
    recurrenceDate: null,
    title: 'Zahnarzt',
    notes: null,
    category: { id: 3, key: 'health', name: 'Gesundheit', color: '#e57373', icon: null },
    persons: [],
    allDay: false,
    startTime: '09:00',
    endTime: '09:30',
    endDate: null,
    recurring: false,
    daysUntil: 1,
    ...overrides
  });

  /** Der Hub rendert jede Meldung als .lumina__insight — inklusive Muell und Terminen. */
  function insightTexts(fixture: ComponentFixture<DashboardComponent>): string[] {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight')
    ).map(element => (element.textContent ?? '').replace(/\s+/g, ' ').trim());
  }

  beforeEach(async () => {
    calendarServiceSpy = jasmine.createSpyObj('CalendarService', ['getUpcoming']);
    calendarServiceSpy.getUpcoming.and.returnValue(of([]));

    wasteServiceSpy = jasmine.createSpyObj('WasteCollectionService', ['getUpcoming']);
    wasteServiceSpy.getUpcoming.and.returnValue(of([]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: CalendarService, useValue: calendarServiceSpy },
        { provide: WasteCollectionService, useValue: wasteServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigt Kalendertermine als Meldungen im Hub', fakeAsync(() => {
    calendarServiceSpy.getUpcoming.and.returnValue(of([occurrence()]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture)[0]).toContain('Zahnarzt');
    expect(insightTexts(fixture)[0]).toContain('Morgen, 09:00 Uhr');

    discardPeriodicTasks();
  }));

  it('ordnet Muell vor Terminen ein', fakeAsync(() => {
    wasteServiceSpy.getUpcoming.and.returnValue(of([
      { date: '2026-07-26', label: 'Hausmüll', daysUntil: 1 }
    ]));
    calendarServiceSpy.getUpcoming.and.returnValue(of([occurrence()]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const texts = insightTexts(fixture);
    expect(texts[0]).toContain('Müllabfuhr');
    expect(texts[1]).toContain('Zahnarzt');
    expect(texts.length).toBe(2);

    discardPeriodicTasks();
  }));

  it('verschweigt Termine bei einem API-Fehler, statt das Dashboard zu stoeren', fakeAsync(() => {
    calendarServiceSpy.getUpcoming.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture).join(' ')).not.toContain('Zahnarzt');
    expect(insightTexts(fixture)[0]).toContain('Alles ruhig');

    discardPeriodicTasks();
  }));

  it('zeigt ohne anstehende Termine die Ruhemeldung', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture)[0]).toContain('Alles ruhig');
    expect(insightTexts(fixture).length).toBe(1);

    discardPeriodicTasks();
  }));

  describe('Neu-laden-Knopf im Hub-Kopf', () => {
    function reloadButton(fixture: ComponentFixture<DashboardComponent>): HTMLButtonElement {
      return (fixture.nativeElement as HTMLElement).querySelector('.lumina__hub-reload') as HTMLButtonElement;
    }

    /** Beantwortet die offenen Hub-Abrufe, die ueber echtes HTTP laufen (Tueren, Maschinen, Lueften, Tracker). */
    function flushHubRequests(): void {
      const httpMock = TestBed.inject(HttpTestingController);
      httpMock
        .match(req => /\/entities|ventilation|tractive/.test(req.url))
        .forEach(req => req.flush(req.request.url.includes('ventilation') ? null : []));
    }

    it('laedt die Hub-Quellen sofort neu, ohne auf den Takt zu warten', fakeAsync(() => {
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      expect(insightTexts(fixture)[0]).toContain('Alles ruhig');

      calendarServiceSpy.getUpcoming.calls.reset();
      wasteServiceSpy.getUpcoming.calls.reset();
      calendarServiceSpy.getUpcoming.and.returnValue(of([occurrence()]));

      reloadButton(fixture).click();
      fixture.detectChanges();

      expect(calendarServiceSpy.getUpcoming).toHaveBeenCalledTimes(1);
      expect(wasteServiceSpy.getUpcoming).toHaveBeenCalledTimes(1);
      expect(insightTexts(fixture)[0]).toContain('Zahnarzt');

      flushHubRequests();
      tick(DashboardComponent.HUB_RELOAD_MIN_INDICATOR_MS);
      discardPeriodicTasks();
    }));

    it('sperrt den Knopf, bis alle Quellen geantwortet haben', fakeAsync(() => {
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      flushHubRequests();

      reloadButton(fixture).click();
      fixture.detectChanges();
      expect(reloadButton(fixture).disabled).toBeTrue();

      calendarServiceSpy.getUpcoming.calls.reset();
      fixture.componentInstance.reloadHub();
      expect(calendarServiceSpy.getUpcoming).not.toHaveBeenCalled();

      flushHubRequests();
      fixture.detectChanges();
      expect(reloadButton(fixture).disabled).toBeTrue();

      tick(DashboardComponent.HUB_RELOAD_MIN_INDICATOR_MS);
      fixture.detectChanges();
      expect(reloadButton(fixture).disabled).toBeFalse();

      discardPeriodicTasks();
    }));

    it('zeigt die Ladeanzeige auch bei sofortiger Antwort fuer eine Mindestdauer', fakeAsync(() => {
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      flushHubRequests();
      const list = () => (fixture.nativeElement as HTMLElement).querySelector('.lumina__hub-list')!;
      const spinning = () => (fixture.nativeElement as HTMLElement)
        .querySelector('.lumina__hub-header-icon--spinning');

      reloadButton(fixture).click();
      flushHubRequests();
      fixture.detectChanges();
      expect(spinning()).not.toBeNull();
      expect(list().classList).toContain('lumina__hub-list--reloading');

      tick(DashboardComponent.HUB_RELOAD_MIN_INDICATOR_MS);
      fixture.detectChanges();
      expect(spinning()).toBeNull();
      expect(list().classList).not.toContain('lumina__hub-list--reloading');

      discardPeriodicTasks();
    }));
  });
});

describe('DashboardComponent (Tuer-offen-Hinweise im Intelligence Hub)', () => {
  let entityStateServiceSpy: jasmine.SpyObj<EntityStateService>;

  const doorContact = (entityId: string, state: string): EntityState => ({
    entityId,
    domain: 'BINARY_SENSOR',
    source: 'ZIGBEE',
    sourceRef: entityId,
    friendlyName: entityId,
    displayName: entityId,
    state,
    attributes: {},
    lastChanged: '2026-08-14T17:46:32',
    lastUpdated: '2026-08-14T17:46:32'
  });

  function insightTexts(fixture: ComponentFixture<DashboardComponent>): string[] {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight')
    ).map(element => (element.textContent ?? '').replace(/\s+/g, ' ').trim());
  }

  beforeEach(async () => {
    entityStateServiceSpy = jasmine.createSpyObj('EntityStateService', ['getEntities']);
    entityStateServiceSpy.getEntities.and.returnValue(of([]));

    const wasteSpy = jasmine.createSpyObj('WasteCollectionService', ['getUpcoming']);
    wasteSpy.getUpcoming.and.returnValue(of([]));

    const calendarSpy = jasmine.createSpyObj('CalendarService', ['getUpcoming']);
    calendarSpy.getUpcoming.and.returnValue(of([]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: EntityStateService, useValue: entityStateServiceSpy },
        { provide: WasteCollectionService, useValue: wasteSpy },
        { provide: CalendarService, useValue: calendarSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigt offene Tueren als erste Meldungen im Hub', fakeAsync(() => {
    entityStateServiceSpy.getEntities.and.callFake(contactsBySource([], [{
      ...doorContact('binary_sensor.dirigera_8902573d04ff4a2bafa66e0261015acb_1_contact', 'on'),
      source: 'DIRIGERA', displayName: 'Haustüre Kontakt'
    }, {
      ...doorContact('binary_sensor.dirigera_9defac3086c54acaabc8d1930d87e533_1_contact', 'on'),
      source: 'DIRIGERA', displayName: 'Terrassentür Kontakt'
    }]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(entityStateServiceSpy.getEntities).toHaveBeenCalledWith('BINARY_SENSOR', 'ZIGBEE');
    const texts = insightTexts(fixture);
    expect(texts[0]).toContain('Haustür offen');
    expect(texts[1]).toContain('Terrassentür offen');
    expect(texts.join(' ')).not.toContain('Haustüre offen');
    expect(texts.filter(text => text.includes('Terrassentür offen')).length).toBe(1);

    discardPeriodicTasks();
  }));

  it('zeigt einen offenen Dirigera-Fensterkontakt im Hub', fakeAsync(() => {
    entityStateServiceSpy.getEntities.and.callFake(contactsBySource([], [{
      ...doorContact('binary_sensor.dirigera_abc123_contact', 'on'),
      source: 'DIRIGERA', displayName: 'Badfenster Kontakt'
    }]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(entityStateServiceSpy.getEntities).toHaveBeenCalledWith('BINARY_SENSOR', 'DIRIGERA');
    expect(insightTexts(fixture).join(' ')).toContain('Badfenster offen');

    discardPeriodicTasks();
  }));

  it('zeigt bei geschlossenen Tueren keine Tuer-Meldung', fakeAsync(() => {
    entityStateServiceSpy.getEntities.and.returnValue(of([
      doorContact('binary_sensor.dirigera_8902573d04ff4a2bafa66e0261015acb_1_contact', 'off'),
      doorContact('binary_sensor.dirigera_9defac3086c54acaabc8d1930d87e533_1_contact', 'off')
    ]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture).join(' ')).not.toContain('offen');

    discardPeriodicTasks();
  }));

  it('zeigt das Regenradar in der Kopfzeile', fakeAsync(() => {
    const measuredAt = new Date(Date.now() - 60000);
    const local = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-`
      + `${String(d.getDate()).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:`
      + `${String(d.getMinutes()).padStart(2, '0')}:00`;
    entityStateServiceSpy.getEntities.and.callFake((domain?: string, source?: string) =>
      source === 'RAIN_RADAR'
        ? of([{
          ...doorContact('sensor.rain_radar_intensity', '1.2'),
          domain: 'SENSOR', source: 'RAIN_RADAR',
          attributes: { measuredAt: local(measuredAt), thresholdMmPerHour: 0.3 }
        } as EntityState])
        : of([]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const chip = (fixture.nativeElement as HTMLElement).querySelector('.lumina__rain');
    expect(entityStateServiceSpy.getEntities).toHaveBeenCalledWith('SENSOR', 'RAIN_RADAR');
    expect(chip?.classList).toContain('lumina__rain--raining');
    expect(chip?.textContent).toContain('1,2 mm/h');

    discardPeriodicTasks();
  }));

  it('oeffnet beim Antippen des Regenradars den Dialog mit Vorhersage', fakeAsync(() => {
    const local = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-`
      + `${String(d.getDate()).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:`
      + `${String(d.getMinutes()).padStart(2, '0')}:00`;
    const measuredAt = local(new Date(Date.now() - 60000));
    entityStateServiceSpy.getEntities.and.callFake((domain?: string, source?: string) =>
      source === 'RAIN_RADAR'
        ? of([{
          ...doorContact('sensor.rain_radar_intensity', '0'),
          domain: 'SENSOR', source: 'RAIN_RADAR',
          attributes: { measuredAt, thresholdMmPerHour: 0.3 }
        } as EntityState])
        : of([]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const element = fixture.nativeElement as HTMLElement;

    (element.querySelector('.lumina__rain') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(element.querySelector('.lumina__dialog--rain')?.textContent).toContain('Lade Radardaten');

    const httpMock = TestBed.inject(HttpTestingController);
    httpMock.expectOne('/api/v1/rain-radar/forecast').flush({
      measuredAt, mmPerHour: 0, raining: false, expectedRainAt: null, peakNextHourMmPerHour: 0,
      thresholdMmPerHour: 0.3, source: 'DWD-Radar via Bright Sky',
      frames: [{ time: measuredAt, mmPerHour: 0, forecast: false }]
    });
    fixture.detectChanges();

    const dialog = element.querySelector('.lumina__dialog--rain');
    expect(dialog?.textContent).toContain('Kein Regen in den nächsten zwei Stunden erwartet.');
    expect(dialog?.querySelectorAll('.lumina__sensor-metric').length).toBe(3);

    (dialog?.querySelector('.lumina__dialog-close') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(element.querySelector('.lumina__dialog--rain')).toBeNull();

    discardPeriodicTasks();
  }));

  it('leert die Tuer-Meldungen bei einem API-Fehler, statt das Dashboard zu stoeren', fakeAsync(() => {
    entityStateServiceSpy.getEntities.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture).join(' ')).not.toContain('Haustür');

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Modus-Leiste)', () => {
  let modeServiceSpy: jasmine.SpyObj<ModeService>;

  const mode = (overrides: Partial<ModeEntity> = {}): ModeEntity => ({
    entityId: 'input_boolean.manual_nachtmodus',
    displayName: 'Nachtmodus',
    icon: 'nights_stay',
    state: 'off',
    ...overrides
  });

  beforeEach(async () => {
    modeServiceSpy = jasmine.createSpyObj('ModeService', ['getModes', 'toggle']);
    modeServiceSpy.getModes.and.returnValue(of([mode()]));
    modeServiceSpy.toggle.and.returnValue(of(mode({ state: 'on' })));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ModeService, useValue: modeServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('laedt die Modi und rendert sie als Knoepfe', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(modeServiceSpy.getModes).toHaveBeenCalled();
    const button = (fixture.nativeElement as HTMLElement).querySelector('.lumina__mode');
    expect(button?.textContent).toContain('Nachtmodus');

    discardPeriodicTasks();
  }));

  it('markiert einen aktiven Modus', fakeAsync(() => {
    modeServiceSpy.getModes.and.returnValue(of([mode({ state: 'on' })]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const button = (fixture.nativeElement as HTMLElement).querySelector('.lumina__mode');
    expect(button?.classList).toContain('lumina__mode--active');

    discardPeriodicTasks();
  }));

  it('schaltet optimistisch und uebernimmt den Zustand aus der Antwort', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_nachtmodus');
    expect(fixture.componentInstance.modes[0].state).toBe('on');

    discardPeriodicTasks();
  }));

  it('laedt die Schalter-Kachel nach einem Moduswechsel nach, ohne auf den 30-s-Refresh zu warten', fakeAsync(() => {
    const switchSpy = TestBed.inject(SwitchService) as jasmine.SpyObj<SwitchService>;
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const flurlicht = {
      entityId: 'switch.kasa_flur', displayName: 'Flur', state: 'off', domain: 'SWITCH', source: 'KASA'
    } as unknown as SwitchEntity;
    switchSpy.getSwitches.calls.reset();
    switchSpy.getSwitches.and.returnValue(of([flurlicht]));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick(1500);

    expect(switchSpy.getSwitches).toHaveBeenCalledOnceWith(12, 'tile');
    expect(fixture.componentInstance.topSwitches).toEqual([flurlicht]);

    tick(3500);
    expect(switchSpy.getSwitches).toHaveBeenCalledTimes(2);

    discardPeriodicTasks();
  }));

  it('behaelt die Schalter-Kachel, wenn der Nachzug nach dem Moduswechsel scheitert', fakeAsync(() => {
    const switchSpy = TestBed.inject(SwitchService) as jasmine.SpyObj<SwitchService>;
    const bestand = { entityId: 'switch.kasa_flur', displayName: 'Flur', state: 'on' } as unknown as SwitchEntity;
    switchSpy.getSwitches.and.returnValue(of([bestand]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    switchSpy.getSwitches.and.returnValue(throwError(() => new Error('kaputt')));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick(5000);

    expect(fixture.componentInstance.topSwitches).toEqual([bestand]);

    discardPeriodicTasks();
  }));

  it('laedt die Schalter nicht nach, wenn der Moduswechsel scheitert', fakeAsync(() => {
    const switchSpy = TestBed.inject(SwitchService) as jasmine.SpyObj<SwitchService>;
    modeServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    switchSpy.getSwitches.calls.reset();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick(5000);

    expect(switchSpy.getSwitches).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('setzt den Zustand bei einem Schaltfehler zurueck und meldet ihn', fakeAsync(() => {
    modeServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modes[0].state).toBe('off');
    expect(fixture.componentInstance.modeError).toContain('Nachtmodus');

    discardPeriodicTasks();
  }));

  it('zeigt eingeklappt nur die Symbole der aktiven Modi', fakeAsync(() => {
    modeServiceSpy.getModes.and.returnValue(of([
      mode({ state: 'on' }),
      mode({ entityId: 'input_boolean.manual_abwesend', displayName: 'Abwesend', icon: 'logout', state: 'off' })
    ]));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.modesExpanded).toBeFalse();
    const card: HTMLElement = fixture.nativeElement.querySelector('.lumina__modes-card');
    const symbols = Array.from(card.querySelectorAll('.lumina__modes-icons .material-symbols-outlined'))
      .map(icon => icon.textContent?.trim());
    expect(symbols).toEqual(['nights_stay']);
    expect(card.classList).toContain('lumina__modes-card--active');
    expect(card.getAttribute('aria-label')).toContain('Nachtmodus');

    discardPeriodicTasks();
  }));

  it('zeigt eingeklappt ein neutrales Symbol, wenn kein Modus aktiv ist', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const card: HTMLElement = fixture.nativeElement.querySelector('.lumina__modes-card');
    expect(card.querySelector('.lumina__modes-icons')?.textContent).toContain('tune');
    expect(card.classList).not.toContain('lumina__modes-card--active');

    discardPeriodicTasks();
  }));

  it('klappt die Leiste auf und wieder zu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const card: HTMLElement = fixture.nativeElement.querySelector('.lumina__modes-card');
    // Eingeklappt sind die Knoepfe im DOM, aber aus der Tab-Reihenfolge genommen.
    expect(fixture.nativeElement.querySelector('.lumina__mode').getAttribute('tabindex')).toBe('-1');
    expect(card.getAttribute('aria-expanded')).toBe('false');

    card.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.modesExpanded).toBeTrue();
    expect(card.getAttribute('aria-expanded')).toBe('true');
    expect(card.classList).toContain('lumina__secured--expanded');
    expect(fixture.nativeElement.querySelector('.lumina__mode').getAttribute('tabindex')).toBeNull();
    expect(fixture.nativeElement.querySelector('.lumina__mode--reboot')).not.toBeNull();

    card.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.modesExpanded).toBeFalse();

    discardPeriodicTasks();
  }));

  it('klappt beim Schalten eines Modus nicht zu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.nativeElement.querySelector('.lumina__modes-card').click();
    fixture.detectChanges();

    fixture.nativeElement.querySelector('.lumina__mode').click();
    tick();
    fixture.detectChanges();

    expect(modeServiceSpy.toggle).toHaveBeenCalled();
    expect(fixture.componentInstance.modesExpanded).toBeTrue();

    discardPeriodicTasks();
  }));

  it('behaelt beim Ladefehler die zuletzt bekannten Modi', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.modes.length).toBe(1);
    modeServiceSpy.getModes.and.returnValue(throwError(() => new Error('kaputt')));

    tick(30000);

    expect(fixture.componentInstance.modes.length).toBe(1);

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Reboot-Button)', () => {
  let systemServiceSpy: jasmine.SpyObj<SystemService>;

  beforeEach(async () => {
    systemServiceSpy = jasmine.createSpyObj('SystemService', ['reboot', 'ping']);
    systemServiceSpy.reboot.and.returnValue(of(void 0));
    systemServiceSpy.ping.and.returnValue(of({}));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SystemService, useValue: systemServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('rendert den Reboot-Button am Ende der Modus-Leiste', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const button = (fixture.nativeElement as HTMLElement).querySelector('.lumina__mode--reboot');
    expect(button?.textContent).toContain('Reboot');

    discardPeriodicTasks();
  }));

  it('oeffnet beim Klick nur den Bestaetigungsdialog', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openRebootDialog();

    expect(fixture.componentInstance.rebootConfirm).toBeTrue();
    expect(systemServiceSpy.reboot).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('loest den Reboot erst nach Bestaetigung aus', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    spyOn(fixture.componentInstance, 'reloadPage');

    fixture.componentInstance.openRebootDialog();
    fixture.componentInstance.confirmReboot();
    tick();

    expect(systemServiceSpy.reboot).toHaveBeenCalled();
    expect(fixture.componentInstance.rebootConfirm).toBeFalse();
    expect(fixture.componentInstance.rebootInProgress).toBeTrue();

    discardPeriodicTasks();
  }));

  it('bricht ohne Service-Aufruf ab', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openRebootDialog();
    fixture.componentInstance.cancelReboot();

    expect(fixture.componentInstance.rebootConfirm).toBeFalse();
    expect(systemServiceSpy.reboot).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('meldet einen Fehler und beendet den Neustart-Zustand', fakeAsync(() => {
    systemServiceSpy.reboot.and.returnValue(throwError(() => new Error('Reboot ist nicht konfiguriert.')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openRebootDialog();
    fixture.componentInstance.confirmReboot();
    tick();

    expect(fixture.componentInstance.rebootInProgress).toBeFalse();
    expect(fixture.componentInstance.modeError).toContain('Reboot ist nicht konfiguriert.');

    discardPeriodicTasks();
  }));

  it('laedt die Seite neu, sobald das Backend wieder antwortet', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const reloadSpy = spyOn(fixture.componentInstance, 'reloadPage');

    fixture.componentInstance.openRebootDialog();
    fixture.componentInstance.confirmReboot();
    tick();
    expect(reloadSpy).not.toHaveBeenCalled();

    tick(20000);

    expect(systemServiceSpy.ping).toHaveBeenCalled();
    expect(reloadSpy).toHaveBeenCalled();

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Nuki-Tuerschloss)', () => {
  let nukiServiceSpy: jasmine.SpyObj<NukiService>;

  const lock = (overrides: Partial<NukiLock> = {}): NukiLock => ({
    smartlockId: 1,
    name: 'Haustür',
    state: 'locked',
    doorState: 'off',
    batteryCharge: 90,
    batteryCritical: false,
    ...overrides
  });

  beforeEach(async () => {
    nukiServiceSpy = jasmine.createSpyObj('NukiService', ['getLocks', 'sendAction']);
    nukiServiceSpy.getLocks.and.returnValue(of([lock()]));
    nukiServiceSpy.sendAction.and.returnValue(of(void 0));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: NukiService, useValue: nukiServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('LOCK schaltet sofort, ohne den Bestaetigungsdialog zu oeffnen', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();

    fixture.componentInstance.onNukiAction(target, 'LOCK');
    tick();

    expect(nukiServiceSpy.sendAction).toHaveBeenCalledWith(1, 'LOCK');
    expect(fixture.componentInstance.nukiConfirm).toBeNull();

    discardPeriodicTasks();
  }));

  it('UNLOCK oeffnet den Bestaetigungsdialog, statt sofort zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();

    fixture.componentInstance.onNukiAction(target, 'UNLOCK');

    expect(nukiServiceSpy.sendAction).not.toHaveBeenCalled();
    expect(fixture.componentInstance.nukiConfirm).toEqual({ lock: target, action: 'UNLOCK' });

    discardPeriodicTasks();
  }));

  it('UNLATCH oeffnet den Bestaetigungsdialog, statt sofort zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();

    fixture.componentInstance.onNukiAction(target, 'UNLATCH');

    expect(nukiServiceSpy.sendAction).not.toHaveBeenCalled();
    expect(fixture.componentInstance.nukiConfirm).toEqual({ lock: target, action: 'UNLATCH' });

    discardPeriodicTasks();
  }));

  it('confirmNukiAction fuehrt die gemerkte Aktion aus und schliesst den Dialog', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();
    fixture.componentInstance.onNukiAction(target, 'UNLOCK');

    fixture.componentInstance.confirmNukiAction();
    tick();

    expect(nukiServiceSpy.sendAction).toHaveBeenCalledWith(1, 'UNLOCK');
    expect(fixture.componentInstance.nukiConfirm).toBeNull();

    discardPeriodicTasks();
  }));

  it('cancelNukiAction schliesst den Dialog, ohne zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();
    fixture.componentInstance.onNukiAction(target, 'UNLOCK');

    fixture.componentInstance.cancelNukiAction();

    expect(nukiServiceSpy.sendAction).not.toHaveBeenCalled();
    expect(fixture.componentInstance.nukiConfirm).toBeNull();

    discardPeriodicTasks();
  }));

  it('ignoriert onNukiAction, solange fuer das Schloss schon eine Aktion laeuft', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const target = lock();
    fixture.componentInstance.pendingNukiIds.add(target.smartlockId);

    fixture.componentInstance.onNukiAction(target, 'LOCK');
    tick();

    expect(nukiServiceSpy.sendAction).not.toHaveBeenCalled();
    expect(fixture.componentInstance.nukiConfirm).toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt im Hub eine Akku-Karte, sobald der Schlossakku unter 30 Prozent faellt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.insights.some(i => i.title === 'Türschloss')).toBeFalse();

    nukiServiceSpy.getLocks.and.returnValue(of([lock({ batteryCharge: 25 })]));
    tick(30000);

    const card = fixture.componentInstance.insights.find(i => i.title === 'Türschloss');
    expect(card?.text).toBe('Akku von Haustür: 25 % – bald wechseln');

    discardPeriodicTasks();
  }));

  it('markiert veraltete Daten bei einem Pollfehler, statt sie stillschweigend stehen zu lassen', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.nukiLocks.length).toBe(1);

    nukiServiceSpy.getLocks.and.returnValue(throwError(() => new Error('kaputt')));
    tick(30000);

    expect(fixture.componentInstance.nukiLocks.length).toBe(1);
    expect(fixture.componentInstance.nukiError).toBe('Verbindung unterbrochen – Anzeige evtl. veraltet.');

    discardPeriodicTasks();
  }));

  it('startet zusammengeschrumpft und faehrt beim Klick auf die Kachel aus', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const card: HTMLElement = fixture.nativeElement.querySelector('.lumina__lock-card');

    expect(fixture.componentInstance.nukiExpanded).toBeFalse();
    expect(card.classList).not.toContain('lumina__secured--expanded');

    card.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.nukiExpanded).toBeTrue();
    expect(card.classList).toContain('lumina__secured--expanded');

    tick(6000);
    discardPeriodicTasks();
  }));

  it('klappt die ausgefahrene Kachel nach der Wartezeit von selbst wieder zu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleNukiCard();
    tick(5999);
    expect(fixture.componentInstance.nukiExpanded).toBeTrue();

    tick(1);
    expect(fixture.componentInstance.nukiExpanded).toBeFalse();

    discardPeriodicTasks();
  }));

  it('haelt die Kachel nach einer Schaltaktion weiter offen, statt mitten im Ergebnis zuzuklappen', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleNukiCard();
    tick(5000);
    fixture.componentInstance.onNukiAction(lock(), 'LOCK');
    tick(5000);

    expect(fixture.componentInstance.nukiExpanded).toBeTrue();

    tick(1000);
    expect(fixture.componentInstance.nukiExpanded).toBeFalse();

    discardPeriodicTasks();
  }));

  it('klick auf einen Schalt-Knopf klappt die Kachel nicht zu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleNukiCard();
    fixture.detectChanges();

    const lockButton: HTMLElement = fixture.nativeElement.querySelector('.lumina__lock-btn');
    lockButton.click();
    tick();
    fixture.detectChanges();

    expect(nukiServiceSpy.sendAction).toHaveBeenCalledWith(1, 'LOCK');
    expect(fixture.componentInstance.nukiExpanded).toBeTrue();

    tick(6000);
    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Verbraucher-Kachel)', () => {
  let consumerServiceSpy: jasmine.SpyObj<PowerConsumerService>;

  const consumer = (overrides: Partial<PowerConsumer> = {}): PowerConsumer => ({
    entityId: 'sensor.meross_wm_power',
    displayName: 'Waschmaschine',
    powerWatts: 1250,
    unavailable: false,
    ...overrides
  });

  beforeEach(async () => {
    consumerServiceSpy = jasmine.createSpyObj('PowerConsumerService', ['getConsumers', 'getHistory']);
    consumerServiceSpy.getConsumers.and.returnValue(of([consumer()]));
    consumerServiceSpy.getHistory.and.returnValue(of({
      entityId: 'sensor.meross_wm_power',
      displayName: 'Waschmaschine',
      points: [{ time: '2026-07-23T10:00:00', value: 1200 }]
    }));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: PowerConsumerService, useValue: consumerServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('laedt die groessten Verbraucher fuer die Kachel', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(consumerServiceSpy.getConsumers).toHaveBeenCalledWith(3);
    expect(fixture.componentInstance.topConsumers.length).toBe(1);
    fixture.componentInstance.consumersExpanded = true;
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Waschmaschine');

    discardPeriodicTasks();
  }));

  describe('in der Energiefluss-Kachel', () => {
    beforeEach(() => localStorage.removeItem('household-manager-view-mode'));
    afterEach(() => localStorage.removeItem('household-manager-view-mode'));

    const tabletFixture = () => {
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      return fixture;
    };

    const expandConsumers = (fixture: ComponentFixture<DashboardComponent>) => {
      const toggle: HTMLButtonElement =
        fixture.nativeElement.querySelector('.lumina__energy-consumers-toggle');
      toggle.click();
      fixture.detectChanges();
    };

    it('haelt die Verbraucherzeilen standardmaessig eingeklappt', fakeAsync(() => {
      const fixture = tabletFixture();
      const section: HTMLElement =
        fixture.nativeElement.querySelector('.lumina__energy .lumina__energy-consumers');
      const toggle: HTMLButtonElement = section.querySelector('.lumina__energy-consumers-toggle')!;

      expect(section.querySelectorAll('.lumina__consumer-row').length).toBe(0);
      expect(toggle.getAttribute('aria-expanded')).toBe('false');
      // Der Knopf zur Gesamtliste bleibt auch eingeklappt erreichbar.
      expect(section.querySelector('.lumina__switch-all')).not.toBeNull();

      discardPeriodicTasks();
    }));

    it('klappt die Verbraucherzeilen per Knopf auf und wieder zu, ohne den Energiefluss zu oeffnen', fakeAsync(() => {
      const fixture = tabletFixture();
      const rowCount = () =>
        fixture.nativeElement.querySelectorAll('.lumina__energy-consumers .lumina__consumer-row').length;

      expandConsumers(fixture);
      expect(rowCount()).toBe(1);
      expect(fixture.componentInstance.flowDialogOpen).toBeFalse();
      expect(fixture.nativeElement.querySelector('.lumina__energy-consumers-toggle')
        .getAttribute('aria-expanded')).toBe('true');

      expandConsumers(fixture);
      expect(rowCount()).toBe(0);

      discardPeriodicTasks();
    }));

    it('zeigt die groessten Verbraucher in der Energiefluss-Kachel', fakeAsync(() => {
      const fixture = tabletFixture();
      expandConsumers(fixture);
      const section: HTMLElement | null =
        fixture.nativeElement.querySelector('.lumina__energy .lumina__energy-consumers');

      expect(section).not.toBeNull();
      expect(section!.querySelectorAll('.lumina__consumer-row').length).toBe(1);
      expect(section!.textContent).toContain('Waschmaschine');
      expect(section!.textContent).toContain('1.250 W');

      discardPeriodicTasks();
    }));

    it('oeffnet ueber den Detailknopf die Gesamtliste, nicht den Energiefluss', fakeAsync(() => {
      const fixture = tabletFixture();
      const detail: HTMLButtonElement =
        fixture.nativeElement.querySelector('.lumina__energy-consumers .lumina__switch-all');

      detail.click();
      fixture.detectChanges();

      expect(fixture.componentInstance.consumerDialogOpen).toBeTrue();
      expect(fixture.componentInstance.flowDialogOpen).toBeFalse();

      discardPeriodicTasks();
    }));

    it('oeffnet per Zeilenklick den Verlauf, nicht den Energiefluss', fakeAsync(() => {
      const fixture = tabletFixture();
      expandConsumers(fixture);
      const row: HTMLButtonElement =
        fixture.nativeElement.querySelector('.lumina__energy-consumers .lumina__consumer-row');

      row.click();
      fixture.detectChanges();

      expect(fixture.componentInstance.historyConsumer?.entityId).toBe('sensor.meross_wm_power');
      expect(fixture.componentInstance.flowDialogOpen).toBeFalse();

      discardPeriodicTasks();
    }));

    it('oeffnet den Energiefluss weiterhin ueber den Gauge-Bereich', fakeAsync(() => {
      const fixture = tabletFixture();
      const flow: HTMLElement = fixture.nativeElement.querySelector('.lumina__energy-flow');

      flow.click();
      fixture.detectChanges();

      expect(fixture.componentInstance.flowDialogOpen).toBeTrue();

      discardPeriodicTasks();
    }));
  });

  it('zeigt die Verbraucher in Website- und Tablet-Ansicht gleich, ohne eigene Verbraucher-Kachel', fakeAsync(() => {
    localStorage.removeItem('household-manager-view-mode');
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.consumersExpanded = true;
    fixture.detectChanges();
    const rowCount = () =>
      fixture.nativeElement.querySelectorAll('.lumina__energy-consumers .lumina__consumer-row').length;

    expect(rowCount()).toBe(1);
    expect(fixture.nativeElement.querySelector('.lumina__consumer-tile')).toBeNull();

    fixture.componentInstance.viewMode.toggle();
    fixture.detectChanges();

    expect(rowCount()).toBe(1);

    localStorage.removeItem('household-manager-view-mode');
    discardPeriodicTasks();
  }));

  it('formatiert die Leistung deutsch und ganzzahlig', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.powerLabel(consumer({ powerWatts: 1250.4 })))
      .toBe('1.250 W');

    discardPeriodicTasks();
  }));

  it('zeigt fuer unavailable-Verbraucher einen Strich', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.powerLabel(
      consumer({ powerWatts: null, unavailable: true }))).toBe('–');

    discardPeriodicTasks();
  }));

  it('oeffnet den Dialog und laedt dafuer alle Verbraucher', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    consumerServiceSpy.getConsumers.calls.reset();

    fixture.componentInstance.openConsumerDialog();
    tick();

    expect(fixture.componentInstance.consumerDialogOpen).toBeTrue();
    expect(consumerServiceSpy.getConsumers).toHaveBeenCalledWith();

    discardPeriodicTasks();
  }));

  it('aktualisiert die Dialogliste im Poll-Takt mit', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openConsumerDialog();
    tick();
    consumerServiceSpy.getConsumers.calls.reset();

    tick(30000);

    expect(consumerServiceSpy.getConsumers).toHaveBeenCalledWith(3);
    expect(consumerServiceSpy.getConsumers).toHaveBeenCalledWith();

    discardPeriodicTasks();
  }));

  it('behaelt beim Ladefehler die zuletzt bekannte Liste', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.topConsumers.length).toBe(1);
    consumerServiceSpy.getConsumers.and.returnValue(throwError(() => new Error('kaputt')));

    tick(30000);

    expect(fixture.componentInstance.topConsumers.length).toBe(1);

    discardPeriodicTasks();
  }));

  it('schliessen leert die Dialogliste', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openConsumerDialog();
    tick();

    fixture.componentInstance.closeConsumerDialog();

    expect(fixture.componentInstance.consumerDialogOpen).toBeFalse();
    expect(fixture.componentInstance.allConsumers.length).toBe(0);

    discardPeriodicTasks();
  }));

  it('oeffnet den Graph-Dialog fuer den geklickten Verbraucher', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    expect(fixture.componentInstance.historyConsumer?.entityId).toBe('sensor.meross_wm_power');
    expect(consumerServiceSpy.getHistory).toHaveBeenCalledWith('sensor.meross_wm_power', 'DAY');

    discardPeriodicTasks();
  }));

  it('laedt beim Zeitraumwechsel neu', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openHistoryDialog(consumer());
    tick();
    consumerServiceSpy.getHistory.calls.reset();

    fixture.componentInstance.setHistoryRange('WEEK');
    tick();

    expect(consumerServiceSpy.getHistory).toHaveBeenCalledWith('sensor.meross_wm_power', 'WEEK');
    expect(fixture.componentInstance.historyRange).toBe('WEEK');

    discardPeriodicTasks();
  }));

  it('laedt bei erneuter Wahl desselben Zeitraums nicht noch einmal', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openHistoryDialog(consumer());
    tick();
    consumerServiceSpy.getHistory.calls.reset();

    fixture.componentInstance.setHistoryRange('DAY');
    tick();

    expect(consumerServiceSpy.getHistory).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('zeigt den Leerzustand, solange nichts aufgezeichnet wurde', fakeAsync(() => {
    consumerServiceSpy.getHistory.and.returnValue(of({
      entityId: 'sensor.meross_wm_power', displayName: 'Waschmaschine', points: []
    }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    expect(fixture.componentInstance.historyEmpty).toBeTrue();

    discardPeriodicTasks();
  }));

  it('meldet einen Ladefehler im Dialog', fakeAsync(() => {
    consumerServiceSpy.getHistory.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    expect(fixture.componentInstance.historyError).toBe('Verlauf konnte nicht geladen werden.');

    discardPeriodicTasks();
  }));

  it('schliessen setzt den Dialog zurueck', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    fixture.componentInstance.closeHistoryDialog();

    expect(fixture.componentInstance.historyConsumer).toBeNull();
    expect(fixture.componentInstance.historyRange).toBe('DAY');

    discardPeriodicTasks();
  }));

  it('laesst den Verbraucher-Dialog offen, wenn der Graph darueber schliesst', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openConsumerDialog();
    tick();
    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    fixture.componentInstance.closeHistoryDialog();

    expect(fixture.componentInstance.consumerDialogOpen).toBeTrue();

    discardPeriodicTasks();
  }));

  it('laesst die Linie bei einer Messluecke abreissen', fakeAsync(() => {
    consumerServiceSpy.getHistory.and.returnValue(of({
      entityId: 'sensor.meross_wm_power',
      displayName: 'Waschmaschine',
      points: [
        { time: '2026-07-23T10:00:00', value: 1200 },
        { time: '2026-07-23T10:01:00', value: null },
        { time: '2026-07-23T10:02:00', value: 900 }
      ]
    }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openHistoryDialog(consumer());
    tick();

    const series = (fixture.componentInstance.historyOptions as any)['series'][0];
    expect(series.connectNulls).toBeFalse();
    expect(series.data[1][1]).toBeNull();

    discardPeriodicTasks();
  }));

  it('laesst beim schnellen Zeitraumwechsel den zuletzt gewaehlten Zeitraum gewinnen, auch wenn die aeltere Antwort spaeter eintrifft', fakeAsync(() => {
    consumerServiceSpy.getHistory.and.callFake((entityId: string, range: string) => {
      // DAY (die zuerst angefragte, dann verlassene Range) antwortet bewusst langsamer
      // als WEEK, damit die veraltete Antwort nach der aktuellen eintrifft.
      const delayMs = range === 'DAY' ? 100 : 10;
      return of({
        entityId,
        displayName: 'Waschmaschine',
        points: [{ time: '2026-07-23T10:00:00', value: range === 'DAY' ? 111 : 222 }]
      }).pipe(delay(delayMs));
    });
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openHistoryDialog(consumer());
    fixture.componentInstance.setHistoryRange('WEEK');
    tick(10);
    tick(100);

    expect(fixture.componentInstance.historyRange).toBe('WEEK');
    const series = (fixture.componentInstance.historyOptions as any)['series'][0];
    expect(series.data[0][1]).toBe(222);

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Sensor-Detaildialog)', () => {
  let temperatureServiceSpy: jasmine.SpyObj<TemperatureService>;

  const wohnzimmer: CurrentTemperatureReading = {
    sensorId: 'zigbee:1',
    entityId: 'sensor.zigbee_wohnzimmer_temperature',
    name: 'Wohnzimmer',
    source: 'ZIGBEE',
    temperature: 21.4,
    humidity: 48.2,
    measuredAt: new Date().toISOString()
  };

  beforeEach(async () => {
    temperatureServiceSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureServiceSpy.getCurrent.and.returnValue(of([wohnzimmer]));
    temperatureServiceSpy.getSensorSeries.and.returnValue(of({
      sensorId: 'zigbee:1',
      name: 'Wohnzimmer',
      source: 'ZIGBEE' as const,
      temperature: [],
      humidity: []
    }));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureServiceSpy }
      ]
    }).compileComponents();
  });

  it('zeigt im Dialog Temperatur und Feuchte des gewaehlten Sensors', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openSensorDialog('zigbee:1');
    fixture.detectChanges();

    const detail = fixture.componentInstance.sensorDetail;
    expect(detail?.name).toBe('Wohnzimmer');
    expect(detail?.temperatureLabel).toBe('21,4 °C');
    expect(detail?.humidityLabel).toBe('48 %');

    const dialog: HTMLElement = fixture.nativeElement.querySelector('.lumina__dialog--sensor');
    expect(dialog.textContent).toContain('21,4 °C');
    expect(dialog.textContent).toContain('48 %');

    discardPeriodicTasks();
  }));

  it('schliesst den Dialog wieder', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.openSensorDialog('zigbee:1');
    fixture.componentInstance.closeSensorDialog();
    fixture.detectChanges();

    expect(fixture.componentInstance.sensorDetail).toBeNull();
    expect(fixture.nativeElement.querySelector('.lumina__dialog--sensor')).toBeNull();

    discardPeriodicTasks();
  }));

  it('zieht den offenen Dialog auf frische Messwerte nach', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openSensorDialog('zigbee:1');

    temperatureServiceSpy.getCurrent.and.returnValue(of([
      { ...wohnzimmer, temperature: 24.0, humidity: 51.0 }
    ]));
    tick(60000);

    expect(fixture.componentInstance.sensorDetail?.temperatureLabel).toBe('24,0 °C');
    expect(fixture.componentInstance.sensorDetail?.humidityLabel).toBe('51 %');

    discardPeriodicTasks();
  }));

  it('behaelt die zuletzt gezeigten Werte, wenn der Abruf fehlschlaegt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.openSensorDialog('zigbee:1');

    temperatureServiceSpy.getCurrent.and.returnValue(throwError(() => new Error('API down')));
    tick(60000);

    expect(fixture.componentInstance.sensorDetail?.temperatureLabel).toBe('21,4 °C');

    discardPeriodicTasks();
  }));

  it('verwirft eine verspaetete Antwort nach Zeitraumwechsel', fakeAsync(() => {
    const series = (range: string) => ({
      sensorId: 'zigbee:1',
      name: 'Wohnzimmer',
      source: 'ZIGBEE' as const,
      temperature: [{ time: '2026-07-31T10:00:00', value: range === 'DAY' ? 20 : 30 }],
      humidity: []
    });
    temperatureServiceSpy.getSensorSeries.and.callFake((_id: string, range: string) =>
      // Die 24-Stunden-Antwort trifft absichtlich SPAETER ein als die 7-Tage-Antwort.
      range === 'DAY' ? of(series('DAY')).pipe(delay(100)) : of(series('WEEK'))
    );
    temperatureServiceSpy.getCurrent.and.returnValue(of([{
      sensorId: 'zigbee:1',
      entityId: 'sensor.zigbee_wohnzimmer_temperature',
      name: 'Wohnzimmer',
      source: 'ZIGBEE',
      temperature: 21,
      measuredAt: new Date().toISOString()
    } as CurrentTemperatureReading]));

    const fixture = TestBed.createComponent(DashboardComponent);
    const component = fixture.componentInstance;
    fixture.detectChanges();
    component.openSensorDialog('zigbee:1');
    component.setSensorHistoryRange('WEEK');
    tick(200);

    expect(component.sensorHistoryRange).toBe('WEEK');
    const seriesOption = (component.sensorHistoryOptions as any).series[0];
    expect(seriesOption.data[0][1]).toBe(30);

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Kachel-Layout)', () => {
  const wohnzimmer: CurrentTemperatureReading = {
    sensorId: 'zigbee:1',
    entityId: 'sensor.zigbee_wohnzimmer_temperature',
    name: 'Wohnzimmer',
    source: 'ZIGBEE',
    temperature: 21.4,
    humidity: 48.2,
    measuredAt: new Date().toISOString()
  };

  beforeEach(async () => {
    localStorage.removeItem('household-manager-view-mode');

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([wohnzimmer]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  afterAll(() => {
    localStorage.removeItem('household-manager-view-mode');
  });

  /** Die Umschaltung blendet nur den Header aus - der Inhalt bleibt derselbe. */
  function layoutSignature(fixture: ComponentFixture<DashboardComponent>): string {
    const root = fixture.nativeElement as HTMLElement;
    return [
      root.querySelectorAll('.lumina__room').length,
      root.querySelectorAll('.lumina__room--static').length,
      root.querySelectorAll('.lumina__energy-consumers').length,
      root.querySelectorAll('.lumina__viewbar-btn').length
    ].join('|');
  }

  it('zeigt in Website- und Tablet-Ansicht denselben Inhalt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const website = layoutSignature(fixture);

    fixture.componentInstance.viewMode.toggle();
    fixture.detectChanges();

    expect(fixture.componentInstance.viewMode.isTabletView()).toBeTrue();
    expect(layoutSignature(fixture)).toBe(website);

    discardPeriodicTasks();
  }));

  it('zeigt die Schalter dauerhaft offen als einzige Kachel, ohne Aufklapp-Kopf', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelectorAll('.lumina__room').length).toBe(1);
    expect(fixture.nativeElement.querySelector('.lumina__switch-tile.lumina__room--static')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.lumina__room-toggle')).toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt die Leiste mit den Tablet-Ansichten auch in der Website-Ansicht', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.viewMode.isTabletView()).toBeFalse();
    const links: HTMLAnchorElement[] =
      Array.from(fixture.nativeElement.querySelectorAll('.lumina__viewbar-btn'));
    expect(links.length).toBe(fixture.componentInstance.tabletViews.length + 1);
    expect(links[0].getAttribute('href')).toBe('/');
    expect(links[0].classList).toContain('lumina__viewbar-btn--active');
    expect(links[1].getAttribute('href')).toBe('/tablet/house');
    expect(links[1].getAttribute('aria-label')).toBe('Haus');

    discardPeriodicTasks();
  }));

  it('puts the view bar into the left rail, outside the tile grid', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.componentInstance.viewMode.toggle();
    fixture.detectChanges();

    const viewbar: HTMLElement = fixture.nativeElement.querySelector('.lumina__viewbar');
    expect(viewbar.closest('.lumina__rail')).not.toBeNull();
    expect(viewbar.closest('.lumina__grid')).toBeNull();
    expect(fixture.nativeElement.querySelector('.lumina__rail .lumina__view-toggle')).not.toBeNull();

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Aktivierungs-Checks)', () => {
  let modeServiceSpy: jasmine.SpyObj<ModeService>;
  let entityStateServiceSpy: jasmine.SpyObj<EntityStateService>;
  let powerConsumerServiceSpy: jasmine.SpyObj<PowerConsumerService>;

  const toniAllein = (overrides: Partial<ModeEntity> = {}): ModeEntity => ({
    entityId: 'input_boolean.manual_toni_allein',
    displayName: 'Toni allein',
    icon: 'pets',
    state: 'off',
    ...overrides
  });

  const nachtmodus = (overrides: Partial<ModeEntity> = {}): ModeEntity => ({
    entityId: 'input_boolean.manual_nachtmodus',
    displayName: 'Nachtmodus',
    icon: 'nights_stay',
    state: 'off',
    ...overrides
  });

  const doorContact = (entityId: string, state: string, displayName: string): EntityState => ({
    entityId,
    domain: 'BINARY_SENSOR',
    source: 'ZIGBEE',
    sourceRef: entityId,
    friendlyName: displayName,
    displayName,
    state,
    attributes: { deviceClass: 'door' },
    lastChanged: '2026-08-20T10:00:00Z',
    lastUpdated: '2026-08-20T10:00:00Z'
  });

  const consumer = (displayName: string, powerWatts: number | null): PowerConsumer => ({
    entityId: `sensor.meross_${displayName.toLowerCase()}_power`,
    displayName,
    powerWatts,
    unavailable: powerWatts == null
  });

  beforeEach(async () => {
    modeServiceSpy = jasmine.createSpyObj('ModeService', ['getModes', 'toggle']);
    modeServiceSpy.getModes.and.returnValue(of([toniAllein(), nachtmodus()]));
    modeServiceSpy.toggle.and.returnValue(of(toniAllein({ state: 'on' })));

    entityStateServiceSpy = jasmine.createSpyObj('EntityStateService', ['getEntities']);
    entityStateServiceSpy.getEntities.and.returnValue(of([]));

    powerConsumerServiceSpy = jasmine.createSpyObj('PowerConsumerService', ['getConsumers', 'getHistory']);
    powerConsumerServiceSpy.getConsumers.and.returnValue(of([]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ModeService, useValue: modeServiceSpy },
        { provide: EntityStateService, useValue: entityStateServiceSpy },
        { provide: PowerConsumerService, useValue: powerConsumerServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('oeffnet beim Einschalten eines bewachten Modus den Dialog statt zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modeCheckMode?.entityId).toBe('input_boolean.manual_toni_allein');
    expect(modeServiceSpy.toggle).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('schaltet einen bewachten Modus beim Ausschalten direkt, ohne Dialog', fakeAsync(() => {
    modeServiceSpy.getModes.and.returnValue(of([toniAllein({ state: 'on' })]));
    modeServiceSpy.toggle.and.returnValue(of(toniAllein({ state: 'off' })));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modeCheckMode).toBeNull();
    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_toni_allein');

    discardPeriodicTasks();
  }));

  it('schaltet einen unbewachten Modus direkt in beide Richtungen', fakeAsync(() => {
    modeServiceSpy.toggle.and.returnValue(of(nachtmodus({ state: 'on' })));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[1]);
    tick();

    expect(fixture.componentInstance.modeCheckMode).toBeNull();
    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_nachtmodus');

    discardPeriodicTasks();
  }));

  it('baut die Checks aus den API-Antworten (offene Tuer + Grossverbraucher)', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    entityStateServiceSpy.getEntities.and.callFake(contactsBySource([
      doorContact('binary_sensor.zigbee_kueche_contact', 'on', 'Küche Kontakt')
    ]));
    powerConsumerServiceSpy.getConsumers.and.returnValue(of([consumer('Waschmaschine', 800)]));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modeCheckContacts.status).toBe('warning');
    expect(fixture.componentInstance.modeCheckContacts.lines).toEqual(['Küche Kontakt ist offen.']);
    expect(fixture.componentInstance.modeCheckConsumers.status).toBe('warning');
    expect(fixture.componentInstance.modeCheckConsumers.lines).toEqual(['Waschmaschine: 800 W']);

    discardPeriodicTasks();
  }));

  it('zaehlt Dirigera-Kontakte im Fenster-Check mit', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    entityStateServiceSpy.getEntities.and.callFake(contactsBySource(
      [doorContact('binary_sensor.zigbee_kueche_contact', 'off', 'Küche Kontakt')],
      [{ ...doorContact('binary_sensor.dirigera_abc123_contact', 'on', 'Badfenster Kontakt'), source: 'DIRIGERA' }]
    ));
    powerConsumerServiceSpy.getConsumers.and.returnValue(of([]));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modeCheckContacts.lines).toEqual(['Badfenster Kontakt ist offen.']);

    discardPeriodicTasks();
  }));

  it('zeigt bei einem fehlgeschlagenen Check-Request eine Warnung, der andere Check bleibt unberuehrt', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    entityStateServiceSpy.getEntities.and.returnValue(throwError(() => new Error('kaputt')));
    powerConsumerServiceSpy.getConsumers.and.returnValue(of([]));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    expect(fixture.componentInstance.modeCheckContacts.lines).toEqual(['Prüfung fehlgeschlagen.']);
    expect(fixture.componentInstance.modeCheckConsumers.status).toBe('ok');

    discardPeriodicTasks();
  }));

  it('schaltet beim Bestaetigen und schliesst den Dialog', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    fixture.componentInstance.confirmModeActivation();
    tick();

    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_toni_allein');
    expect(fixture.componentInstance.modeCheckMode).toBeNull();
    expect(fixture.componentInstance.modes[0].state).toBe('on');

    discardPeriodicTasks();
  }));

  it('schaltet beim Bestaetigen NICHT, wenn der Modus inzwischen an ist', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    // Hintergrund-Refresh hat den Modus inzwischen eingeschaltet (z. B. via Telegram)
    fixture.componentInstance.modes[0].state = 'on';
    fixture.componentInstance.confirmModeActivation();
    tick();

    expect(modeServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.modeCheckMode).toBeNull();

    discardPeriodicTasks();
  }));

  it('schaltet beim Abbrechen nicht', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    fixture.componentInstance.closeModeCheckDialog();
    tick();

    expect(modeServiceSpy.toggle).not.toHaveBeenCalled();
    expect(fixture.componentInstance.modeCheckMode).toBeNull();

    discardPeriodicTasks();
  }));

  it('rendert den Dialog mit beiden Checks und Warnzeilen', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    entityStateServiceSpy.getEntities.and.callFake(contactsBySource([
      doorContact('binary_sensor.zigbee_kueche_contact', 'on', 'Küche Kontakt')
    ]));
    powerConsumerServiceSpy.getConsumers.and.returnValue(of([consumer('Waschmaschine', 800)]));

    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();
    fixture.detectChanges();

    const host = fixture.nativeElement as HTMLElement;
    const dialog = host.querySelector('.lumina__dialog--modecheck');
    expect(dialog?.textContent).toContain('Toni allein aktivieren?');
    expect(dialog?.textContent).toContain('Küche Kontakt ist offen.');
    expect(dialog?.textContent).toContain('Waschmaschine: 800 W');
    const sections = host.querySelectorAll('.lumina__check[data-status="warning"]');
    expect(sections.length).toBe(2);

    discardPeriodicTasks();
  }));

  it('aktiviert ueber den Dialog-Button', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();
    fixture.detectChanges();

    const button = (fixture.nativeElement as HTMLElement)
      .querySelector('.lumina__confirm-go--mode') as HTMLButtonElement;
    button.click();
    tick();

    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_toni_allein');

    discardPeriodicTasks();
  }));

  it('schliesst den Dialog per Escape, ohne zu schalten', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    fixture.componentInstance.toggleMode(fixture.componentInstance.modes[0]);
    tick();

    fixture.componentInstance.onEscape();
    tick();

    expect(fixture.componentInstance.modeCheckMode).toBeNull();
    expect(modeServiceSpy.toggle).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Anwesenheit in der Kopfzeile)', () => {
  let presenceServiceSpy: jasmine.SpyObj<PresenceService>;

  const person = (overrides: Partial<PresencePersonStatus> = {}): PresencePersonStatus => ({
    userId: 1,
    displayName: 'Benedikt',
    state: 'on',
    lastSeenAt: '2026-08-26T07:15:00',
    devices: [],
    ...overrides
  });

  const status = (...persons: PresencePersonStatus[]): PresenceStatusResponse => ({
    householdState: persons.some(p => p.state === 'on') ? 'on' : 'off',
    persons
  });

  beforeEach(async () => {
    presenceServiceSpy = jasmine.createSpyObj('PresenceService', ['getStatus']);
    presenceServiceSpy.getStatus.and.returnValue(of(status(person())));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: PresenceService, useValue: presenceServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('rendert die Personen als Kreise mit sichtbarem Namen in der Kopfzeile', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(presenceServiceSpy.getStatus).toHaveBeenCalled();
    expect(fixture.componentInstance.presencePersons.length).toBe(1);

    const header = (fixture.nativeElement as HTMLElement).querySelector('header.lumina__clock');
    const circle = header?.querySelector<HTMLElement>('.lumina__presence-circle');
    expect(circle).withContext('Kreis fehlt im Header').not.toBeNull();
    // Statt einer Initiale steht seit der Icon-Umstellung ein Material-Symbol
    // im Kreis, das den Zustand zeigt ("on" -> "home"); dekorativ (aria-hidden),
    // die zugaengliche Beschriftung traegt weiterhin role="img"/aria-label.
    const icon = circle?.querySelector<HTMLElement>('.lumina__presence-icon');
    expect(icon?.textContent?.trim()).toBe('home');
    expect(icon?.getAttribute('aria-hidden')).toBe('true');
    expect(circle?.getAttribute('title')).toBe('Benedikt • Zu Hause');
    expect(circle?.getAttribute('aria-label')).toBe('Benedikt • Zu Hause');
    // role="img" macht das aria-label ueberhaupt erst wirksam - ein rollenloses
    // <div> (role="generic") darf laut ARIA nicht benannt werden, Screenreader
    // wuerden sonst nur die (dekorative) Ligatur vorlesen.
    expect(circle?.getAttribute('role')).toBe('img');
    expect(circle?.classList).toContain('lumina__presence-circle--on');

    // `title`/`aria-label` sind auf dem zeiger- und screenreaderlosen
    // KIOSK-Wandtablet unerreichbar - der Name muss deshalb als sichtbarer
    // Text neben dem Kreis stehen, nicht nur im Tooltip.
    const name = header?.querySelector<HTMLElement>('.lumina__presence-name');
    expect(name?.textContent?.trim()).toBe('Benedikt');

    discardPeriodicTasks();
  }));

  it('bildet alle vier Zustaende auf eigene Ring-Farben und Texte ab', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const dashboard = fixture.componentInstance;

    expect(dashboard.presenceRingClass(person({ state: 'on' }))).toBe('lumina__presence-circle--on');
    expect(dashboard.presenceLabel(person({ state: 'on' }))).toBe('Zu Hause');

    expect(dashboard.presenceRingClass(person({ state: 'off', lastSeenAt: null }))).toBe('lumina__presence-circle--off');
    expect(dashboard.presenceLabel(person({ state: 'off', lastSeenAt: null }))).toBe('Abwesend');

    expect(dashboard.presenceRingClass(person({ state: 'unavailable' }))).toBe('lumina__presence-circle--neutral');
    expect(dashboard.presenceLabel(person({ state: 'unavailable' }))).toBe('Keine aktiven Geräte');

    expect(dashboard.presenceRingClass(person({ state: 'unknown' }))).toBe('lumina__presence-circle--neutral');
    expect(dashboard.presenceLabel(person({ state: 'unknown' }))).toBe('Unbekannt');

    discardPeriodicTasks();
  }));

  it('rendert `unknown` NICHT wie `off` (kein roter Ring)', fakeAsync(() => {
    // Nach jedem Backend-Neustart steht jede Person bis zum Ablauf der
    // Karenzzeit auf `unknown` (die Messwerte leben nur im Speicher). Faerbte
    // man das rot wie „abwesend", zeigte das Wandtablet nach jedem Deploy
    // minutenlang einen komplett abwesenden Haushalt.
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    const dashboard = fixture.componentInstance;
    const unbekannt = person({ state: 'unknown' });

    expect(dashboard.presenceRingClass(unbekannt))
      .not.toBe(dashboard.presenceRingClass(person({ state: 'off' })));
    expect(dashboard.presenceRingClass(unbekannt)).toBe('lumina__presence-circle--neutral');
    expect(dashboard.presenceLabel(unbekannt).toLowerCase()).not.toContain('abwesend');

    discardPeriodicTasks();
  }));

  it('gibt `unavailable` und `unknown` unterschiedliche Icons trotz gleichem Ring', () => {
    // Der eigentliche Zweck dieser Aenderung: beide teilen sich weiterhin den
    // neutralen Ring (presenceRingClass - keiner darf wie "off" aussehen),
    // waren bisher aber nur ueber den fuer das KIOSK-Wandtablet unerreichbaren
    // Tooltip unterscheidbar. Das Icon macht sie jetzt auch ohne Zeiger/
    // Screenreader auseinanderhaltbar.
    const fixture = TestBed.createComponent(DashboardComponent);
    const dashboard = fixture.componentInstance;
    const unavailable = person({ state: 'unavailable' });
    const unknown = person({ state: 'unknown' });

    expect(dashboard.presenceRingClass(unavailable)).toBe(dashboard.presenceRingClass(unknown));
    expect(dashboard.presenceIcon(unavailable)).not.toBe(dashboard.presenceIcon(unknown));
    expect(dashboard.presenceIcon(unavailable)).toBe('signal_disconnected');
    expect(dashboard.presenceIcon(unknown)).toBe('help');
  });

  it('nennt bei `off` mit `lastSeenAt` die Uhrzeit auf Deutsch', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.presenceLabel(
      person({ state: 'off', lastSeenAt: '2026-08-26T07:15:00' })))
      .toBe('Abwesend seit 07:15');

    discardPeriodicTasks();
  }));

  it('behaelt bei einem fehlgeschlagenen Refresh den letzten Stand', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.presencePersons[0].state).toBe('on');

    presenceServiceSpy.getStatus.and.returnValue(throwError(() => new Error('kaputt')));
    tick(30000);
    fixture.detectChanges();

    expect(fixture.componentInstance.presencePersons.length).toBe(1);
    expect(fixture.componentInstance.presencePersons[0].state).toBe('on');
    const circle = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.lumina__presence-circle');
    expect(circle?.getAttribute('title')).toBe('Benedikt • Zu Hause');

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Fertige Maschinen im Intelligence Hub)', () => {
  let entityStateServiceSpy: jasmine.SpyObj<EntityStateService>;
  let switchServiceSpy: jasmine.SpyObj<SwitchService>;

  const helper = (entityId: string, state: string): EntityState => ({
    entityId,
    domain: 'INPUT_BOOLEAN',
    source: 'MANUAL',
    sourceRef: entityId,
    friendlyName: entityId,
    displayName: entityId,
    state,
    attributes: {},
    lastChanged: '2026-08-14T17:46:32',
    lastUpdated: '2026-08-14T17:46:32'
  });

  /**
   * Die Helfer-Karten und die Tuer-Karten holen ihre Daten aus demselben Endpunkt
   * mit verschiedenen Filtern — der Stub muss deshalb nach Argumenten antworten,
   * sonst reicht er Tuerkontakte an die Maschinen-Util (und umgekehrt).
   */
  function entitiesReturning(helpers: EntityState[]): void {
    entityStateServiceSpy.getEntities.and.callFake((domain?: string) =>
      of(domain === 'INPUT_BOOLEAN' ? helpers : []));
  }

  function insightCards(fixture: ComponentFixture<DashboardComponent>): HTMLElement[] {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight')
    );
  }

  beforeEach(async () => {
    entityStateServiceSpy = jasmine.createSpyObj('EntityStateService', ['getEntities']);
    entityStateServiceSpy.getEntities.and.returnValue(of([]));

    switchServiceSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchServiceSpy.getSwitches.and.returnValue(of([]));
    switchServiceSpy.toggle.and.returnValue(of({
      entityId: 'input_boolean.manual_waschmaschine_fertig',
      domain: 'INPUT_BOOLEAN',
      source: 'MANUAL',
      displayName: 'Waschmaschine fertig',
      state: 'off',
      available: true,
      icon: 'local_laundry_service',
      confirmRequired: false,
      toggleCount: 1,
      lastToggledAt: null
    } as SwitchEntity));

    const wasteSpy = jasmine.createSpyObj('WasteCollectionService', ['getUpcoming']);
    wasteSpy.getUpcoming.and.returnValue(of([]));

    const calendarSpy = jasmine.createSpyObj('CalendarService', ['getUpcoming']);
    calendarSpy.getUpcoming.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: EntityStateService, useValue: entityStateServiceSpy },
        { provide: SwitchService, useValue: switchServiceSpy },
        { provide: WasteCollectionService, useValue: wasteSpy },
        { provide: CalendarService, useValue: calendarSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigt die fertige Waschmaschine als Karte im Hub', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(entityStateServiceSpy.getEntities).toHaveBeenCalledWith('INPUT_BOOLEAN', 'MANUAL');
    const text = (insightCards(fixture)[0].textContent ?? '').replace(/\s+/g, ' ');
    expect(text).toContain('Waschmaschine fertig');

    discardPeriodicTasks();
  }));

  it('zeigt keine Karte, solange der Helfer aus ist', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'off')]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).not.toContain('Waschmaschine');
    // Positiv pruefen, dass der Hub ueberhaupt gerendert hat — sonst waere der
    // obige "not.toContain" auch bei einem gar nicht dargestellten Hub gruen.
    const cards = insightCards(fixture);
    expect(cards.length).toBe(1);
    expect(cards[0].textContent ?? '').toContain('Alles ruhig');

    discardPeriodicTasks();
  }));

  it('ueberlebt einen fehlgeschlagenen Abruf und zeigt beim naechsten 30s-Zyklus die Karte', fakeAsync(() => {
    // Erster Abruf wirft, der zweite (30s spaeter) liefert den Helfer als "on".
    // Belegt, dass der catchError INNEN im switchMap sitzt und der Stream damit
    // einen Fehlschlag ueberlebt statt fuer immer zu sterben.
    let callCount = 0;
    entityStateServiceSpy.getEntities.and.callFake((domain?: string) => {
      if (domain !== 'INPUT_BOOLEAN') {
        return of([]);
      }
      callCount++;
      return callCount === 1
        ? throwError(() => new Error('kaputt'))
        : of([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    });
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    let texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).not.toContain('Waschmaschine');

    tick(30000);
    fixture.detectChanges();

    texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).toContain('Waschmaschine fertig');

    discardPeriodicTasks();
  }));

  it('schaltet den Helfer aus, wenn die Karte angetippt wird', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    insightCards(fixture)[0].click();
    fixture.detectChanges();

    expect(switchServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_waschmaschine_fertig');
    const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).not.toContain('Waschmaschine fertig');

    discardPeriodicTasks();
  }));

  it('schaltet nicht, wenn der Helfer inzwischen nicht mehr auf on steht', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    // Der Helfer wurde woanders abgeraeumt (Helfer-Seite oder Flow) — der lokal
    // gehaltene Stand ist noch "on". dismissInsight muss deshalb selbst frisch
    // nachladen: die frische Antwort meldet "off", also darf nicht geschaltet werden.
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'off')]);
    fixture.componentInstance.dismissInsight('input_boolean.manual_waschmaschine_fertig');

    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));

  it('schaltet nicht, wenn der frische Abruf beim Wegtippen fehlschlaegt', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    // Der frische Nachlade-Abruf innerhalb von dismissInsight scheitert: es darf
    // weder geschaltet werden noch die Karte verschwinden.
    entityStateServiceSpy.getEntities.and.returnValue(throwError(() => new Error('kaputt')));
    fixture.componentInstance.dismissInsight('input_boolean.manual_waschmaschine_fertig');
    fixture.detectChanges();

    expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
    const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).toContain('Waschmaschine fertig');

    discardPeriodicTasks();
  }));

  it('laesst die Karte stehen, wenn das Schalten fehlschlaegt', fakeAsync(() => {
    entitiesReturning([helper('input_boolean.manual_waschmaschine_fertig', 'on')]);
    switchServiceSpy.toggle.and.returnValue(throwError(() => new Error('kaputt')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    insightCards(fixture)[0].click();
    fixture.detectChanges();

    const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
    expect(texts).toContain('Waschmaschine fertig');

    discardPeriodicTasks();
  }));

  it('macht Karten ohne dismissEntityId nicht antippbar', fakeAsync(() => {
    entitiesReturning([]);
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    // Ohne Hinweise steht im Hub die Ruhemeldung "Alles ruhig" — sie darf kein Button sein.
    expect(insightCards(fixture)[0].getAttribute('role')).toBeNull();

    discardPeriodicTasks();
  }));

  describe('running card', () => {
    const RUNNING = 'input_boolean.manual_waschmaschine_laeuft';

    function plug(watts: string): EntityState {
      const stamp = new Date().toISOString();
      return {
        ...helper('sensor.meross_2112156531504590863548e1e9817420_power', watts),
        domain: 'SENSOR', source: 'MEROSS', attributes: { reachable: true }, lastChanged: stamp, lastUpdated: stamp
      };
    }

    function stub(helpers: EntityState[], sensors: EntityState[]): void {
      entityStateServiceSpy.getEntities.and.callFake((domain?: string, source?: string) => {
        if (domain === 'INPUT_BOOLEAN') {
          return of(helpers);
        }
        return of(domain === 'SENSOR' && source === 'MEROSS' ? sensors : []);
      });
    }

    it('switches the running helper off when the plug reads below 5 W', fakeAsync(() => {
      stub([helper(RUNNING, 'on')], [plug('0')]);
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();

      insightCards(fixture).find(card => card.textContent?.includes('Waschmaschine läuft'))!.click();
      fixture.detectChanges();

      expect(switchServiceSpy.toggle).toHaveBeenCalledWith(RUNNING);
      const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
      expect(texts).not.toContain('Waschmaschine läuft');

      discardPeriodicTasks();
    }));

    it('keeps the card while the machine still draws power', fakeAsync(() => {
      stub([helper(RUNNING, 'on')], [plug('5')]);
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      stub([helper(RUNNING, 'on')], [plug('480')]);

      fixture.componentInstance.checkRunningAppliance(RUNNING);
      fixture.detectChanges();

      expect(switchServiceSpy.toggle).not.toHaveBeenCalled();
      const texts = insightCards(fixture).map(card => card.textContent ?? '').join(' ');
      expect(texts).toContain('Aktuell 480 W');

      discardPeriodicTasks();
    }));

    it('does not switch when the plug reading is missing', fakeAsync(() => {
      stub([helper(RUNNING, 'on')], []);
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();

      fixture.componentInstance.checkRunningAppliance(RUNNING);

      expect(switchServiceSpy.toggle).not.toHaveBeenCalled();

      discardPeriodicTasks();
    }));

    it('does not switch a helper that is already off', fakeAsync(() => {
      stub([helper(RUNNING, 'on')], [plug('0')]);
      const fixture = TestBed.createComponent(DashboardComponent);
      fixture.detectChanges();
      stub([helper(RUNNING, 'off')], [plug('0')]);

      fixture.componentInstance.checkRunningAppliance(RUNNING);

      expect(switchServiceSpy.toggle).not.toHaveBeenCalled();

      discardPeriodicTasks();
    }));
  });
});

/**
 * Der Schnellzugriff zeigt einen faelligen Modus direkt neben der eingeklappten
 * Modus-Leiste. `viewMode` wird hier nicht gemockt: der echte ViewModeService liest
 * localStorage beim Erzeugen, deshalb wird der Schluessel vor jedem Test entfernt und
 * die Tablet-Ansicht ueber `componentInstance.viewMode.toggle()` eingeschaltet — genau
 * wie in der bestehenden Ansichtsmodus-Suite.
 */
describe('DashboardComponent (Modus-Schnellzugriff)', () => {
  let modeServiceSpy: jasmine.SpyObj<ModeService>;
  let quickAccessSpy: jasmine.SpyObj<ModeQuickAccessService>;

  const nachtmodus = (overrides: Partial<ModeEntity> = {}): ModeEntity => ({
    entityId: 'input_boolean.manual_nachtmodus',
    displayName: 'Nachtmodus',
    icon: 'nights_stay',
    state: 'off',
    ...overrides
  });

  /** Ein gewoehnlicher Helfer ohne Modus-Marker — steht nie in der Modus-Leiste. */
  const kamin = (overrides: Partial<ModeEntity> = {}): ModeEntity => ({
    entityId: 'input_boolean.manual_kamin',
    displayName: 'Kamin',
    icon: 'fireplace',
    state: 'off',
    ...overrides
  });

  beforeEach(async () => {
    localStorage.removeItem('household-manager-view-mode');

    modeServiceSpy = jasmine.createSpyObj('ModeService', ['getModes', 'toggle']);
    modeServiceSpy.getModes.and.returnValue(of([nachtmodus()]));
    modeServiceSpy.toggle.and.returnValue(of(nachtmodus({ state: 'on' })));

    // Die faelligen Helfer kommen fertig vom Backend, nicht aus der Modus-Liste.
    quickAccessSpy = jasmine.createSpyObj('ModeQuickAccessService', ['due']);
    quickAccessSpy.due.and.returnValue(of([nachtmodus()]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ModeService, useValue: modeServiceSpy },
        { provide: ModeQuickAccessService, useValue: quickAccessSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  afterAll(() => localStorage.removeItem('household-manager-view-mode'));

  /** Startet das Dashboard in der Tablet-Ansicht. */
  function tabletFixture(): ComponentFixture<DashboardComponent> {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.componentInstance.viewMode.toggle();
    fixture.detectChanges();
    return fixture;
  }

  function quickButtons(fixture: ComponentFixture<DashboardComponent>): HTMLElement[] {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__modes-quick .lumina__mode'));
  }

  it('zeigt einen faelligen, ausgeschalteten Modus als Schnellzugriff', fakeAsync(() => {
    const fixture = tabletFixture();

    const buttons = quickButtons(fixture);
    expect(buttons.length).toBe(1);
    expect(buttons[0].textContent).toContain('Nachtmodus');

    discardPeriodicTasks();
  }));

  /**
   * Eingeschaltet bleibt der Knopf stehen und ist hervorgehoben — nur so laesst sich der
   * Modus ueber denselben Weg wieder ausschalten (Nutzerentscheidung 2026-09-15).
   */
  it('zeigt einen eingeschalteten Modus weiterhin, als aktiv hervorgehoben', fakeAsync(() => {
    quickAccessSpy.due.and.returnValue(of([nachtmodus({ state: 'on' })]));
    const fixture = tabletFixture();

    const buttons = quickButtons(fixture);
    expect(buttons.length).toBe(1);
    expect(buttons[0].classList).toContain('lumina__mode--active');

    discardPeriodicTasks();
  }));

  it('hebt einen ausgeschalteten Modus im Schnellzugriff nicht hervor', fakeAsync(() => {
    const fixture = tabletFixture();

    expect(quickButtons(fixture)[0].classList).not.toContain('lumina__mode--active');

    discardPeriodicTasks();
  }));

  it('zeigt keinen Schnellzugriff, wenn kein Fenster offen ist', fakeAsync(() => {
    quickAccessSpy.due.and.returnValue(of([]));
    const fixture = tabletFixture();

    expect(quickButtons(fixture).length).toBe(0);

    discardPeriodicTasks();
  }));

  /**
   * Seit 2026-09-15 darf jeder Helfer ein Fenster bekommen. Ein gewoehnlicher Helfer steht
   * nicht in der Modus-Leiste — der Schnellzugriff darf ihn deshalb nicht aus `modes`
   * ableiten, sondern muss die Backend-Liste unveraendert zeigen.
   */
  it('zeigt einen gewoehnlichen Helfer, der nicht in der Modus-Leiste steht', fakeAsync(() => {
    quickAccessSpy.due.and.returnValue(of([kamin()]));
    const fixture = tabletFixture();

    const buttons = quickButtons(fixture);
    expect(buttons.length).toBe(1);
    expect(buttons[0].textContent).toContain('Kamin');

    discardPeriodicTasks();
  }));

  /** Ein Ladefehler bei /due behaelt den letzten Stand statt die Knoepfe zu leeren. */
  it('behaelt die Schnellzugriffe bei einem Ladefehler', fakeAsync(() => {
    const fixture = tabletFixture();
    expect(quickButtons(fixture).length).toBe(1);

    quickAccessSpy.due.and.returnValue(throwError(() => new Error('weg')));
    tick(30_000);
    fixture.detectChanges();

    expect(quickButtons(fixture).length).toBe(1);

    discardPeriodicTasks();
  }));

  /**
   * Nach dem Schalten muss der Schnellzugriff-Knopf sofort umspringen, nicht erst mit dem
   * naechsten 30-s-Refresh — die Antwort des Toggles wird in beide Listen geschrieben.
   */
  it('hebt den Knopf nach dem Einschalten sofort hervor', fakeAsync(() => {
    const fixture = tabletFixture();

    quickButtons(fixture)[0].click();
    tick();
    fixture.detectChanges();

    expect(quickButtons(fixture)[0].classList).toContain('lumina__mode--active');

    discardPeriodicTasks();
  }));

  /** Seit 2026-09-27 unterscheiden sich die Ansichten nur im Header. */
  it('zeigt den Schnellzugriff auch in der Website-Ansicht', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(fixture.componentInstance.viewMode.isTabletView()).toBeFalse();
    expect(quickButtons(fixture).length).toBe(1);

    discardPeriodicTasks();
  }));

  /** Ausgeklappt steht der Modus ohnehin in der Leiste — doppelt braucht ihn niemand. */
  it('zeigt keinen Schnellzugriff bei ausgeklappter Modus-Leiste', fakeAsync(() => {
    const fixture = tabletFixture();
    fixture.componentInstance.toggleModesBar();
    fixture.detectChanges();

    expect(fixture.componentInstance.modesExpanded).toBeTrue();
    expect(quickButtons(fixture).length).toBe(0);

    discardPeriodicTasks();
  }));

  /**
   * Der Knopf liegt NEBEN der Karte, nicht in ihr: ein Klick darf den Modus schalten,
   * ohne die Leiste aufzuklappen.
   */
  it('schaltet per Klick, ohne die Leiste aufzuklappen', fakeAsync(() => {
    const fixture = tabletFixture();

    quickButtons(fixture)[0].click();
    tick();
    fixture.detectChanges();

    expect(modeServiceSpy.toggle).toHaveBeenCalledWith('input_boolean.manual_nachtmodus');
    expect(fixture.componentInstance.modesExpanded).toBeFalse();

    discardPeriodicTasks();
  }));

  /**
   * Strukturelle statt reiner Verhaltensprüfung: ein Kind-Knopf mit eigenem
   * `$event.stopPropagation()` würde den obigen Klick-Test genauso bestehen, verletzte aber
   * die Konstruktionsregel aus dashboard.component.html ("bewusst ein GESCHWISTER der Karte,
   * kein Kind") — läge der Schnellzugriff innerhalb von `.lumina__modes-card`, klappte jeder
   * Tipp darauf zusätzlich die Leiste auf. Deshalb hier direkt die DOM-Struktur prüfen.
   */
  it('haengt den Schnellzugriff als Geschwister der Modus-Karte, nicht als Kind', fakeAsync(() => {
    const fixture = tabletFixture();
    const root = fixture.nativeElement as HTMLElement;

    const card = root.querySelector('.lumina__modes-card') as HTMLElement;
    expect(card).withContext('Modus-Karte fehlt').not.toBeNull();
    expect(card.querySelector('.lumina__modes-quick'))
      .withContext('Schnellzugriff darf nicht innerhalb der Karte liegen').toBeNull();
    // Ohne diese zweite Prüfung waere die erste trivial erfuellt (fehlender Schnellzugriff
    // ist auch "nicht in der Karte").
    expect(root.querySelector('.lumina__modes-quick'))
      .withContext('Schnellzugriff muss im Dokument existieren').not.toBeNull();

    discardPeriodicTasks();
  }));
});

/**
 * Erfassungs-Dialog der Vorrats-Kachel. `viewMode` wird nicht gemockt (Muster
 * Modus-Schnellzugriff): der echte ViewModeService liest localStorage, deshalb
 * wird der Schluessel vor jedem Test entfernt und die Tablet-Ansicht ueber
 * `viewMode.toggle()` eingeschaltet.
 */
describe('DashboardComponent (Vorrats-Dialog)', () => {
  let petSupplySpy: jasmine.SpyObj<PetSupplyService>;

  const futter = (overrides: Partial<PetSupply> = {}): PetSupply => ({
    key: 'toni_cans',
    name: 'Futter',
    unit: 'Dosen',
    amountRemaining: 5,
    targetAmount: 48,
    step: 0.5,
    perDay: 1,
    percent: 10,
    daysRemaining: 5,
    ...overrides
  });

  beforeEach(async () => {
    localStorage.removeItem('household-manager-view-mode');

    petSupplySpy = jasmine.createSpyObj('PetSupplyService', ['getSupplies', 'recordPurchase', 'correctStock']);
    petSupplySpy.getSupplies.and.returnValue(of([futter()]));
    petSupplySpy.recordPurchase.and.returnValue(of(futter({ amountRemaining: 17, percent: 35, daysRemaining: 17 })));
    petSupplySpy.correctStock.and.returnValue(of(futter({ amountRemaining: 4.5, percent: 9, daysRemaining: 4 })));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: PetSupplyService, useValue: petSupplySpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  afterAll(() => localStorage.removeItem('household-manager-view-mode'));

  /** Dashboard mit geoeffnetem Futter-Dialog; optional in der Tablet-Ansicht. */
  function openedFixture(tablet = false): ComponentFixture<DashboardComponent> {
    const fixture = TestBed.createComponent(DashboardComponent);
    if (tablet) {
      fixture.componentInstance.viewMode.toggle();
    }
    fixture.detectChanges();
    fixture.componentInstance.openPetSupplyDialog(fixture.componentInstance.petSupplies[0]);
    fixture.detectChanges();
    return fixture;
  }

  function dialog(fixture: ComponentFixture<DashboardComponent>): HTMLElement {
    return (fixture.nativeElement as HTMLElement).querySelector('.lumina__dialog--supply') as HTMLElement;
  }

  it('steppt den Einkauf im Raster des Vorrats und nicht unter einen Schritt', fakeAsync(() => {
    const fixture = openedFixture();
    const component = fixture.componentInstance;

    component.stepPetSupplyPurchase(1);
    expect(component.petSupplyPurchaseAmount).toBe(0.5);
    component.stepPetSupplyPurchase(1);
    expect(component.petSupplyPurchaseAmount).toBe(1);
    component.stepPetSupplyPurchase(-1);
    component.stepPetSupplyPurchase(-1);
    expect(component.petSupplyPurchaseAmount).toBe(0.5);

    discardPeriodicTasks();
  }));

  it('bietet Schnellwahl-Chips aus Ziel und Bestand an und uebernimmt sie', fakeAsync(() => {
    const fixture = openedFixture();
    const chips = Array.from(dialog(fixture).querySelectorAll('.lumina__supply-preset')) as HTMLButtonElement[];

    expect(chips.map(chip => chip.textContent?.replace(/\s+/g, ' ').trim()))
      .toEqual(['+12', '+24', 'Auffüllen · +43']);

    chips[0].click();
    fixture.detectChanges();
    expect(fixture.componentInstance.petSupplyPurchaseAmount).toBe(12);
    expect(chips[0].classList).toContain('lumina__supply-preset--active');

    discardPeriodicTasks();
  }));

  it('bucht den Einkauf mit Betrag und Notiz und meldet den Erfolg', fakeAsync(() => {
    const fixture = openedFixture();
    const component = fixture.componentInstance;
    component.petSupplyPurchaseAmount = 12;
    component.petSupplyPurchaseNote = 'Fressnapf';

    component.submitPetSupplyPurchase();
    tick();
    fixture.detectChanges();

    expect(petSupplySpy.recordPurchase).toHaveBeenCalledWith('toni_cans', 12, 'Fressnapf');
    expect(component.petSupplies[0].amountRemaining).toBe(17);
    expect(component.petSupplyPurchaseAmount).toBeNull();
    expect(component.petSupplyCorrectionAmount).toBe(17);
    expect(dialog(fixture).querySelector('.lumina__supply-feedback--success')?.textContent).toContain('+12 Dosen gebucht');

    discardPeriodicTasks();
  }));

  it('zeigt die Korrektur als Differenz zum aktuellen Bestand', fakeAsync(() => {
    const fixture = openedFixture();
    const component = fixture.componentInstance;

    expect(component.petSupplyCorrectionAmount).toBe(5);
    expect(component.petSupplyCorrectionPreview(component.petSupplies[0])).toBe('Unverändert gegenüber jetzt');

    component.stepPetSupplyCorrection(-1);
    expect(component.petSupplyCorrectionAmount).toBe(4.5);
    expect(component.petSupplyCorrectionPreview(component.petSupplies[0])).toBe('−0,5 Dosen gegenüber jetzt');

    component.petSupplyCorrectionAmount = 40;
    expect(component.petSupplyCorrectionPreview(component.petSupplies[0])).toBe('+35 Dosen gegenüber jetzt');

    discardPeriodicTasks();
  }));

  it('korrigiert den Bestand und meldet den neuen Stand', fakeAsync(() => {
    const fixture = openedFixture();
    const component = fixture.componentInstance;
    component.stepPetSupplyCorrection(-1);

    component.submitPetSupplyCorrection();
    tick();
    fixture.detectChanges();

    expect(petSupplySpy.correctStock).toHaveBeenCalledWith('toni_cans', 4.5, '');
    expect(dialog(fixture).querySelector('.lumina__supply-feedback--success')?.textContent).toContain('Bestand auf 4,5 Dosen gesetzt');

    discardPeriodicTasks();
  }));

  it('zeigt einen Buchungsfehler im Dialog an', fakeAsync(() => {
    petSupplySpy.recordPurchase.and.returnValue(throwError(() => new Error('Menge passt nicht ins Raster.')));
    const fixture = openedFixture();
    fixture.componentInstance.petSupplyPurchaseAmount = 12;

    fixture.componentInstance.submitPetSupplyPurchase();
    tick();
    fixture.detectChanges();

    expect(dialog(fixture).querySelector('.lumina__supply-feedback--error')?.textContent).toContain('Menge passt nicht ins Raster.');
    expect(dialog(fixture).querySelector('.lumina__supply-feedback--success')).toBeNull();

    discardPeriodicTasks();
  }));

  it('verlinkt in der Website-Ansicht auf die Vorrats-Seite', fakeAsync(() => {
    const fixture = openedFixture();

    expect(dialog(fixture).querySelector('.lumina__supply-page-link')).not.toBeNull();

    discardPeriodicTasks();
  }));

  /** /pet-food hat keinen Zurueck-Knopf - das Tablet waere dort gefangen. */
  it('zeigt den Link zur Vorrats-Seite in der Tablet-Ansicht nicht', fakeAsync(() => {
    const fixture = openedFixture(true);

    expect(fixture.componentInstance.viewMode.isTabletView()).toBeTrue();
    expect(dialog(fixture).querySelector('.lumina__supply-page-link')).toBeNull();

    discardPeriodicTasks();
  }));

  it('sperrt Zubuchen ohne Betrag, bei 0 und bei negativem Betrag', fakeAsync(() => {
    const fixture = openedFixture();
    const component = fixture.componentInstance;
    const button = () => dialog(fixture).querySelector('.lumina__supply-submit--purchase') as HTMLButtonElement;

    expect(button().disabled).toBeTrue();

    component.petSupplyPurchaseAmount = 0;
    fixture.detectChanges();
    expect(button().disabled).toBeTrue();

    component.petSupplyPurchaseAmount = -5;
    fixture.detectChanges();
    expect(button().disabled).toBeTrue();

    component.petSupplyPurchaseAmount = 12;
    fixture.detectChanges();
    expect(button().disabled).toBeFalse();

    discardPeriodicTasks();
  }));

  it('steppt ueber die Plus-Taste der Einkaufskarte', fakeAsync(() => {
    const fixture = openedFixture();
    const plus = dialog(fixture).querySelector('.lumina__supply-card .lumina__supply-step[aria-label="Mehr"]') as HTMLButtonElement;

    plus.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.petSupplyPurchaseAmount).toBe(0.5);

    discardPeriodicTasks();
  }));

  it('schliesst den Dialog per Escape', fakeAsync(() => {
    const fixture = openedFixture();

    fixture.componentInstance.onEscape();
    fixture.detectChanges();

    expect(fixture.componentInstance.petSupplyDialogKey).toBeNull();
    expect(dialog(fixture)).toBeNull();

    discardPeriodicTasks();
  }));
});

/**
 * Die drei Footer-Kacheln (Tuerschloss, Toni, Modi) stehen aufgeklappt
 * nebeneinander und muessen gleich hoch sein; ihr Inhalt darf waehrend der
 * Klapp-Animation nicht neu umbrechen. Beides sind reine Stylefragen, deshalb
 * misst die Suite gerenderte Geometrie statt Komponentenzustand. Die
 * Uebergaenge werden fuer die Messung abgeschaltet - sonst laese der Test den
 * Startwert der gerade begonnenen Animation.
 */
describe('DashboardComponent (Footer-Kacheln: Hoehe und Klappen)', () => {
  let noTransitions: HTMLStyleElement;

  const lock = (): NukiLock => ({
    smartlockId: 1,
    name: 'Haustür',
    state: 'locked',
    doorState: 'off',
    batteryCharge: 90,
    batteryCritical: false
  });

  const mode = (name: string): ModeEntity => ({
    entityId: `input_boolean.manual_${name.toLowerCase()}`,
    displayName: name,
    icon: 'tune',
    state: 'off'
  });

  const supply = (key: string, name: string): PetSupply => ({
    key,
    name,
    unit: 'Dosen',
    amountRemaining: 5,
    targetAmount: 48,
    step: 0.5,
    perDay: 1,
    percent: 10,
    daysRemaining: 5
  });

  beforeEach(async () => {
    localStorage.removeItem('household-manager-view-mode');
    noTransitions = document.createElement('style');
    noTransitions.textContent = '* { transition: none !important; }';
    document.head.appendChild(noTransitions);

    const nukiSpy = jasmine.createSpyObj('NukiService', ['getLocks', 'sendAction']);
    nukiSpy.getLocks.and.returnValue(of([lock()]));

    const modeSpy = jasmine.createSpyObj('ModeService', ['getModes', 'toggle']);
    modeSpy.getModes.and.returnValue(of([mode('Abwesend'), mode('Toni allein'), mode('Nachtmodus'), mode('Bewegungssensoren')]));

    const petSupplySpy = jasmine.createSpyObj('PetSupplyService', ['getSupplies', 'recordPurchase', 'correctStock']);
    petSupplySpy.getSupplies.and.returnValue(of([supply('toni_cans', 'Futtervorrat'), supply('toni_vomisan', 'VomiSan-Tabletten')]));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: NukiService, useValue: nukiSpy },
        { provide: ModeService, useValue: modeSpy },
        { provide: PetSupplyService, useValue: petSupplySpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  afterEach(() => noTransitions.remove());
  afterAll(() => localStorage.removeItem('household-manager-view-mode'));

  const CARDS = ['.lumina__lock-card', '.lumina__toni-card', '.lumina__modes-card'];

  /**
   * Dashboard mit allen drei Footer-Kacheln aufgeklappt. Karmas Fenster ist
   * 749 px breit, also im Handy-Umbruch; der Host wird deshalb breiter gezogen
   * als das Fenster, damit der Footer (ein Container, siehe SCSS) die
   * Tablet-Regeln bekommt, in denen der Klapp-Inhalt nicht schrumpfen darf.
   */
  function expandedFixture(): ComponentFixture<DashboardComponent> {
    const fixture = TestBed.createComponent(DashboardComponent);
    (fixture.nativeElement as HTMLElement).style.width = '1400px';
    fixture.detectChanges();
    fixture.componentInstance.toggleNukiCard();
    fixture.componentInstance.toggleToniCard();
    fixture.componentInstance.toggleModesBar();
    fixture.detectChanges();
    return fixture;
  }

  function cards(fixture: ComponentFixture<DashboardComponent>): HTMLElement[] {
    return CARDS.map(selector => (fixture.nativeElement as HTMLElement).querySelector(selector) as HTMLElement);
  }

  it('are as high as a standard button when collapsed', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    (fixture.nativeElement as HTMLElement).style.width = '1400px';
    fixture.detectChanges();

    const root = (fixture.nativeElement as HTMLElement).querySelector('.lumina') as HTMLElement;
    // --btn-height plus the 1 px border on top and bottom.
    const buttonHeight = parseInt(getComputedStyle(root).getPropertyValue('--btn-height'), 10) + 2;
    cards(fixture).forEach(card =>
      expect(Math.round(card.getBoundingClientRect().height)).withContext(card.className).toBe(buttonHeight));

    discardPeriodicTasks();
  }));

  it('tragen eingeklappt eine Beschriftung, die aufgeklappt verschwindet', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    (fixture.nativeElement as HTMLElement).style.width = '1400px';
    fixture.detectChanges();
    const labels = () => cards(fixture).map(card => card.querySelector('.lumina__card-label') as HTMLElement);

    expect(labels().map(label => label.textContent?.trim())).toEqual(['Tür', 'Toni', 'Modi']);
    labels().forEach(label => expect(getComputedStyle(label).display).not.toBe('none'));

    fixture.componentInstance.toggleNukiCard();
    fixture.componentInstance.toggleToniCard();
    fixture.componentInstance.toggleModesBar();
    fixture.detectChanges();

    labels().forEach(label => expect(getComputedStyle(label).display).toBe('none'));

    discardPeriodicTasks();
  }));

  it('stehen aufgeklappt alle drei gleich hoch', fakeAsync(() => {
    const fixture = expandedFixture();

    const heights = cards(fixture).map(card => Math.round(card.getBoundingClientRect().height));
    expect(new Set(heights).size).withContext(`Hoehen: ${heights.join(', ')}`).toBe(1);

    discardPeriodicTasks();
  }));

  it('halten ihren Inhalt bei jeder Zwischenbreite der Klapp-Animation in einer Zeile', fakeAsync(() => {
    const fixture = expandedFixture();

    for (const card of cards(fixture)) {
      const collapsible = card.querySelector('.lumina__lock-collapsible') as HTMLElement;
      const children = Array.from(card.querySelectorAll('.lumina__mode, .lumina__toni-item, .lumina__lock-btn'));
      expect(children.length).withContext(card.className).toBeGreaterThan(1);

      // Eine Zwischenbreite der Animation einfrieren und pruefen, dass nichts
      // umbricht: jeder Knopf bzw. jedes Item sitzt auf derselben Oberkante.
      for (const fraction of [0.2, 0.5, 0.8]) {
        collapsible.style.gridTemplateColumns = `${fraction}fr`;
        collapsible.style.gridTemplateRows = `${fraction}fr`;
        const tops = new Set(children.map(child => Math.round(child.getBoundingClientRect().top)));
        expect(tops.size).withContext(`${card.className} bei ${fraction}fr`).toBe(1);
      }
    }

    discardPeriodicTasks();
  }));
});

/**
 * Dog-Mode-Screen: nur Wandtablet-Konto UND Tablet-Ansicht UND „Toni allein" an. `viewMode` wird wie in der
 * Schnellzugriff-Suite nicht gemockt — der Schluessel im localStorage wird vor jedem
 * Test entfernt und die Tablet-Ansicht per toggle() eingeschaltet.
 */
describe('DashboardComponent (Dog-Mode-Screen)', () => {
  let modeServiceSpy: jasmine.SpyObj<ModeService>;
  let temperatureSpy: jasmine.SpyObj<TemperatureService>;

  const toniAllein = (state: string): ModeEntity => ({
    entityId: 'input_boolean.manual_toni_allein',
    displayName: 'Toni allein',
    icon: 'pets',
    state
  });

  beforeEach(async () => {
    localStorage.removeItem('household-manager-view-mode');

    modeServiceSpy = jasmine.createSpyObj('ModeService', ['getModes', 'toggle']);
    modeServiceSpy.getModes.and.returnValue(of([toniAllein('on')]));
    modeServiceSpy.toggle.and.returnValue(of(toniAllein('off')));

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));

    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));

    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));

    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));

    temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ModeService, useValue: modeServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  afterAll(() => localStorage.removeItem('household-manager-view-mode'));

  function createFixture(tablet: boolean, wallTablet = true): ComponentFixture<DashboardComponent> {
    const fixture = TestBed.createComponent(DashboardComponent);
    if (tablet) {
      fixture.componentInstance.viewMode.toggle();
    }
    fixture.componentInstance.viewMode.setWallTabletAccount(wallTablet);
    fixture.detectChanges();
    return fixture;
  }

  const screen = (fixture: ComponentFixture<DashboardComponent>): HTMLElement | null =>
    (fixture.nativeElement as HTMLElement).querySelector('app-dog-mode-screen');

  it('zeigt den Screen in der Tablet-Ansicht, wenn Toni allein an ist', fakeAsync(() => {
    const fixture = createFixture(true);

    expect(screen(fixture)).not.toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt den Screen nicht ohne Wandtablet-Konto, auch in der Tablet-Ansicht', fakeAsync(() => {
    const fixture = createFixture(true, false);

    expect(screen(fixture)).toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt den Screen nicht in der Website-Ansicht', fakeAsync(() => {
    // Bewusst gewählte Website-Ansicht: sonst startet das Wandtablet-Konto in der Tablet-Ansicht
    localStorage.setItem('household-manager-view-mode', 'website');
    const fixture = createFixture(false);

    expect(screen(fixture)).toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt den Screen nicht, wenn Toni allein aus ist', fakeAsync(() => {
    modeServiceSpy.getModes.and.returnValue(of([toniAllein('off')]));
    const fixture = createFixture(true);

    expect(screen(fixture)).toBeNull();

    discardPeriodicTasks();
  }));

  it('zeigt die Wohnzimmer-Temperatur aus den Messwerten', fakeAsync(() => {
    const reading: CurrentTemperatureReading = {
      sensorId: 'alexa:GAJ2300425330047',
      entityId: 'sensor.alexa_gaj2300425330047_temperature',
      name: 'Wohnzimmer',
      source: 'ALEXA',
      temperature: 22.4,
      measuredAt: new Date().toISOString()
    };
    temperatureSpy.getCurrent.and.returnValue(of([reading]));
    const fixture = createFixture(true);

    expect(screen(fixture)?.querySelector('.dog-mode__indoor-value')?.textContent?.trim()).toBe('22°');

    discardPeriodicTasks();
  }));

  it('behaelt bei einem fehlgeschlagenen Refresh den letzten Stand', fakeAsync(() => {
    const reading: CurrentTemperatureReading = {
      sensorId: 'alexa:GAJ2300425330047',
      entityId: 'sensor.alexa_gaj2300425330047_temperature',
      name: 'Wohnzimmer',
      source: 'ALEXA',
      temperature: 22.4,
      measuredAt: new Date().toISOString()
    };
    // Erster Abruf liefert den Messwert, jeder weitere schlaegt fehl — der Dog-Screen
    // muss den letzten guten Stand behalten, egal wie oft der Refresh danach scheitert.
    let firstCall = true;
    temperatureSpy.getCurrent.and.callFake(() => {
      const result = firstCall ? of([reading]) : throwError(() => new Error('down'));
      firstCall = false;
      return result;
    });
    const fixture = createFixture(true);

    tick(60000);
    fixture.detectChanges();

    expect(screen(fixture)?.querySelector('.dog-mode__indoor-value')?.textContent?.trim()).toBe('22°');

    discardPeriodicTasks();
  }));

  it('schaltet Toni allein ueber den Knopf aus', fakeAsync(() => {
    const fixture = createFixture(true);

    (screen(fixture)!.querySelector('.dog-mode__end') as HTMLButtonElement).click();
    tick();
    fixture.detectChanges();

    expect(modeServiceSpy.toggle).toHaveBeenCalledOnceWith('input_boolean.manual_toni_allein');
    expect(screen(fixture)).toBeNull();

    discardPeriodicTasks();
  }));

  it('schaltet nicht, wenn Toni allein in der aktuellen Liste schon aus ist', fakeAsync(() => {
    const fixture = createFixture(true);
    // Ein Refresh hat den Modus inzwischen als "off" geliefert: ein Toggle schaltete ihn wieder EIN.
    fixture.componentInstance.modes = [toniAllein('off')];

    fixture.componentInstance.endDogMode();

    expect(modeServiceSpy.toggle).not.toHaveBeenCalled();

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Hausverstand im Intelligence Hub)', () => {
  let agentServiceSpy: jasmine.SpyObj<AgentService>;

  const summary = (pendingProposals: number): AgentSummary =>
    ({ pendingProposals, active: true, telegramConfigured: true });

  const titles = (fixture: ComponentFixture<DashboardComponent>): string[] =>
    Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight-title'))
      .map(el => el.textContent?.trim() ?? '');

  beforeEach(async () => {
    agentServiceSpy = jasmine.createSpyObj('AgentService', ['getSummary']);

    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));
    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));
    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));
    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));
    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AgentService, useValue: agentServiceSpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigt bei offenen Vorschlaegen die Karte "Hausverstand"', fakeAsync(() => {
    agentServiceSpy.getSummary.and.returnValue(of(summary(2)));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(titles(fixture)).toContain('Hausverstand');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('2 Vorschläge offen');

    discardPeriodicTasks();
  }));

  it('zeigt ohne offene Vorschlaege keine Karte', fakeAsync(() => {
    agentServiceSpy.getSummary.and.returnValue(of(summary(0)));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(titles(fixture)).not.toContain('Hausverstand');

    discardPeriodicTasks();
  }));

  it('behaelt die letzte Karte, wenn ein spaeterer Abruf fehlschlaegt', fakeAsync(() => {
    agentServiceSpy.getSummary.and.returnValue(of(summary(1)));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    expect(fixture.componentInstance.agentInsight?.text).toBe('1 Vorschlag offen');

    agentServiceSpy.getSummary.and.returnValue(throwError(() => new Error('kaputt')));
    tick(60_000);
    fixture.detectChanges();

    expect(titles(fixture)).toContain('Hausverstand');

    discardPeriodicTasks();
  }));
});


describe('DashboardComponent (Waesche im Intelligence Hub)', () => {
  let laundrySpy: jasmine.SpyObj<LaundryService>;

  const laundryState = (status: LaundryState['status']): LaundryState => ({
    status,
    prompt: 'NONE',
    startedAt: '2026-11-12T08:00:00',
    predictedDryAt: null,
    estimatePaused: false,
    requiredLoad: 1
  });

  function insightTexts(fixture: ComponentFixture<DashboardComponent>): string {
    return Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('.lumina__insight'))
      .map(card => (card.textContent ?? '').replace(/\s+/g, ' '))
      .join(' | ');
  }

  function laundryCard(fixture: ComponentFixture<DashboardComponent>): HTMLElement | undefined {
    return Array.from((fixture.nativeElement as HTMLElement).querySelectorAll<HTMLElement>('.lumina__insight'))
      .find(card => (card.textContent ?? '').includes('Wäsche'));
  }

  afterEach(() => localStorage.removeItem('laundry.hiddenDryingSession'));

  beforeEach(async () => {
    localStorage.removeItem('laundry.hiddenDryingSession');
    laundrySpy = jasmine.createSpyObj('LaundryService', ['getState', 'answerHung', 'answerDry', 'markRemoved']);
    laundrySpy.getState.and.returnValue(of(laundryState('drying')));
    laundrySpy.markRemoved.and.returnValue(of(laundryState('idle')));

    const entitySpy = jasmine.createSpyObj('EntityStateService', ['getEntities']);
    entitySpy.getEntities.and.returnValue(of([]));
    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));
    const wasteSpy = jasmine.createSpyObj('WasteCollectionService', ['getUpcoming']);
    wasteSpy.getUpcoming.and.returnValue(of([]));
    const calendarSpy = jasmine.createSpyObj('CalendarService', ['getUpcoming']);
    calendarSpy.getUpcoming.and.returnValue(of([]));
    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));
    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));
    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));
    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: LaundryService, useValue: laundrySpy },
        { provide: EntityStateService, useValue: entitySpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WasteCollectionService, useValue: wasteSpy },
        { provide: CalendarService, useValue: calendarSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  it('zeigtWaeschekarteImHub', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    expect(insightTexts(fixture)).toContain('Wäsche trocknet');
    const card = laundryCard(fixture)!;
    expect(card.getAttribute('role')).toBe('button');
    expect(card.getAttribute('aria-label')).toBe('Wäsche trocknet ausblenden');

    discardPeriodicTasks();
  }));

  it('antippenDerTrocknungBlendetNurAus', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    laundryCard(fixture)!.click();
    fixture.detectChanges();

    expect(laundrySpy.markRemoved).not.toHaveBeenCalled();
    expect(insightTexts(fixture)).not.toContain('Wäsche');

    tick(30000);
    fixture.detectChanges();
    expect(insightTexts(fixture)).not.toContain('Wäsche');

    laundrySpy.getState.and.returnValue(of(laundryState('maybe_dry')));
    tick(30000);
    fixture.detectChanges();
    expect(insightTexts(fixture)).toContain('Wäsche könnte trocken sein');

    discardPeriodicTasks();
  }));

  it('antippenLaedtFrischUndMeldetAbgenommen', fakeAsync(() => {
    laundrySpy.getState.and.returnValue(of(laundryState('maybe_dry')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    laundrySpy.getState.calls.reset();

    laundryCard(fixture)!.click();
    fixture.detectChanges();

    expect(laundrySpy.getState).toHaveBeenCalledTimes(1);
    expect(laundrySpy.markRemoved).toHaveBeenCalledTimes(1);
    expect(insightTexts(fixture)).not.toContain('Wäsche');

    discardPeriodicTasks();
  }));

  it('antippenNachAnderweitigemEndeTutNichts', fakeAsync(() => {
    laundrySpy.getState.and.returnValue(of(laundryState('maybe_dry')));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    laundrySpy.getState.and.returnValue(of(laundryState('idle')));

    laundryCard(fixture)!.click();
    fixture.detectChanges();

    expect(laundrySpy.markRemoved).not.toHaveBeenCalled();
    expect(insightTexts(fixture)).not.toContain('Wäsche');

    discardPeriodicTasks();
  }));

  it('behaeltBeiFehlerDenLetztenStand', fakeAsync(() => {
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    laundrySpy.getState.and.returnValue(throwError(() => new Error('kaputt')));

    tick(30000);
    fixture.detectChanges();

    expect(insightTexts(fixture)).toContain('Wäsche trocknet');

    discardPeriodicTasks();
  }));
});

describe('DashboardComponent (Schnaeppchen-Dialog)', () => {
  let grocerySpy: jasmine.SpyObj<GroceryService>;

  afterEach(() => localStorage.removeItem('grocery.hiddenDeals'));

  const deal = (over: Partial<GroceryDeal> = {}): GroceryDeal => ({
    productId: 1, productName: 'Kaffee', ownerUserId: null, chain: 'LIDL', chainName: 'Lidl',
    marketName: 'Lidl Bad Vilbel', title: 'Barissimo Crema 1 kg', packaging: '1 kg', price: 12.99, basePrice: 12.99,
    baseUnit: 'KILOGRAM', reference: 19.5, referenceKind: 'ESTIMATED_NORMAL_PRICE', savingPercent: 33,
    appPrice: null, appBasePrice: null, appOnly: false, verdict: 'MATCH', reasonKind: null, reason: null,
    userDecided: false, warmingUp: false, deal: true, validFrom: null, validTo: null, imageUrl: null,
    fingerprint: 'fp-kaffee', ...over
  });

  const item = (over: Partial<GrocerySummaryItem> = {}): GrocerySummaryItem => ({
    productName: 'Kaffee', ownerUserId: null, ownerName: 'Haushalt', chain: 'LIDL', chainName: 'Lidl',
    basePrice: 12.99, baseUnit: 'KILOGRAM', savingPercent: 33, appOnly: false, warmingUp: false, deal: deal(), ...over
  });

  beforeEach(async () => {
    grocerySpy = jasmine.createSpyObj('GroceryService', ['getSummary']);
    const switchSpy = jasmine.createSpyObj('SwitchService', ['getSwitches', 'toggle']);
    switchSpy.getSwitches.and.returnValue(of([]));
    const weatherSpy = jasmine.createSpyObj('WeatherService', ['getOverview']);
    weatherSpy.getOverview.and.returnValue(of(null));
    const energySpy = jasmine.createSpyObj('EnergyLiveService', ['getLiveStream', 'getStatusStream', 'disconnect']);
    energySpy.getLiveStream.and.returnValue(of(null));
    energySpy.getStatusStream.and.returnValue(of('connected'));
    const ankerSpy = jasmine.createSpyObj('AnkerSolixService', ['getLiveStream', 'disconnectLive']);
    ankerSpy.getLiveStream.and.returnValue(of(null));
    const temperatureSpy = jasmine.createSpyObj('TemperatureService', ['getCurrent', 'getSensorSeries']);
    temperatureSpy.getCurrent.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [DashboardComponent],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: GroceryService, useValue: grocerySpy },
        { provide: SwitchService, useValue: switchSpy },
        { provide: WeatherService, useValue: weatherSpy },
        { provide: EnergyLiveService, useValue: energySpy },
        { provide: AnkerSolixService, useValue: ankerSpy },
        { provide: TemperatureService, useValue: temperatureSpy }
      ]
    }).compileComponents();
  });

  const card = (fixture: ComponentFixture<DashboardComponent>): HTMLElement =>
    Array.from((fixture.nativeElement as HTMLElement).querySelectorAll<HTMLElement>('.lumina__insight'))
      .find(el => el.textContent?.includes('Schnäppchen'))!;

  it('oeffnet beim Antippen der Karte den Dialog mit den Angebotsdetails', fakeAsync(() => {
    grocerySpy.getSummary.and.returnValue(of({ items: [item(), item({ productName: 'Butter', deal: null })] }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();

    card(fixture).click();
    fixture.detectChanges();

    const dialog = (fixture.nativeElement as HTMLElement).querySelector('[data-test="grocery-dialog"]')!;
    expect(dialog).toBeTruthy();
    expect(dialog.querySelectorAll('[data-test="grocery-dialog-item"]').length).toBe(2);
    const text = dialog.textContent ?? '';
    expect(text).toContain('Barissimo Crema 1 kg');
    expect(text).toContain('Lidl Bad Vilbel');
    expect(text).toContain('12,99 €');
    expect(text).toContain('normal ca. 19,50 €/kg');
    expect(text).toContain('Butter');

    discardPeriodicTasks();
  }));

  it('blendet einzelne Angebote aus, merkt sich das und holt sie zurueck', fakeAsync(() => {
    grocerySpy.getSummary.and.returnValue(of({ items: [item(), item({ productName: 'Butter', deal: null })] }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    card(fixture).click();
    fixture.detectChanges();
    const host = fixture.nativeElement as HTMLElement;
    const click = (test: string) => {
      host.querySelector<HTMLElement>(`[data-test="${test}"]`)!.click();
      fixture.detectChanges();
    };

    click('grocery-hide');
    expect(host.querySelectorAll('[data-test="grocery-dialog-item"]').length).toBe(1);
    expect(card(fixture).textContent).toContain('1 Schnäppchen');
    expect(card(fixture).textContent).not.toContain('Kaffee');

    click('grocery-hide');
    expect(card(fixture)).toBeUndefined();
    expect(host.querySelector('[data-test="grocery-dialog"]')).not.toBeNull();

    const reloaded = TestBed.createComponent(DashboardComponent);
    reloaded.detectChanges();
    expect(card(reloaded)).toBeUndefined();

    click('grocery-restore');
    expect(host.querySelectorAll('[data-test="grocery-dialog-item"]').length).toBe(2);
    expect(card(fixture).textContent).toContain('2 Schnäppchen');
    expect(host.querySelector('[data-test="grocery-restore"]')).toBeNull();

    discardPeriodicTasks();
  }));

  it('schliesst den Dialog per Escape', fakeAsync(() => {
    grocerySpy.getSummary.and.returnValue(of({ items: [item()] }));
    const fixture = TestBed.createComponent(DashboardComponent);
    fixture.detectChanges();
    card(fixture).click();
    fixture.detectChanges();

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }));
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('[data-test="grocery-dialog"]')).toBeNull();

    discardPeriodicTasks();
  }));
});
