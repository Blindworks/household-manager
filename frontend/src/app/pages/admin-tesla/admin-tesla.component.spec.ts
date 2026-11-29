import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of, throwError } from 'rxjs';
import { AdminTeslaComponent } from './admin-tesla.component';
import { TeslaService } from '../../services/tesla.service';
import { TeslaFleetStatus, TeslaSettings } from '../../models/tesla.model';

describe('AdminTeslaComponent', () => {
  let fixture: ComponentFixture<AdminTeslaComponent>;
  let component: AdminTeslaComponent;
  let service: jasmine.SpyObj<TeslaService>;
  const settings: TeslaSettings = {
    source: 'TESSIE', tokenConfigured: true, vin: null, pollIntervalMinutes: 5,
    minPollIntervalMinutes: 1, maxPollIntervalMinutes: 60, imageUrl: null
  };
  const fleet: TeslaFleetStatus = {
    clientId: 'client', clientSecretConfigured: true, region: 'EU', appDomain: 'home.example.org',
    telemetryHostname: null, telemetryPort: 443,
    redirectUri: 'https://home.example.org/api/v1/tesla/settings/fleet/oauth/callback',
    publicKeyUrl: 'https://home.example.org/.well-known/appspecific/com.tesla.3p.public-key.pem',
    pairingUrl: 'https://tesla.com/_ak/home.example.org', keyMaterialReady: true, keyMaterialError: null,
    registeredDomain: 'home.example.org', registeredAt: '2026-11-29T10:00:00', connected: false,
    telemetryCertHost: null, telemetryVin: null, telemetryTarget: null, telemetryExpiresAt: null,
    telemetryRestartHint: false, lastTelemetryAt: null
  };

  function create(query: Record<string, string> = {}): void {
    TestBed.configureTestingModule({
      imports: [AdminTeslaComponent],
      providers: [
        { provide: TeslaService, useValue: service },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(query) } } }
      ]
    });
    fixture = TestBed.createComponent(AdminTeslaComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    service = jasmine.createSpyObj<TeslaService>('TeslaService',
      ['getSettings', 'saveSettings', 'listVehicles', 'refresh', 'getFleetStatus', 'saveFleetSettings',
        'registerFleet', 'startFleetOauth', 'disconnectFleet', 'configureTelemetry']);
    service.getSettings.and.returnValue(of(settings));
    service.getFleetStatus.and.returnValue(of(fleet));
  });

  it('zeigt, dass ein Token hinterlegt ist', () => {
    create();
    expect(fixture.nativeElement.textContent).toContain('Token hinterlegt');
  });

  it('lässt das Token beim Speichern ohne Eingabe unverändert und schickt die Quelle mit', () => {
    create();
    service.saveSettings.and.returnValue(of(settings));
    component.pollIntervalMinutes = 10;
    component.save();
    expect(service.saveSettings).toHaveBeenCalledWith(
      { apiToken: null, source: 'TESSIE', vin: null, pollIntervalMinutes: 10, imageUrl: null });
  });

  it('entfernt das Token mit leerem Text', () => {
    create();
    service.saveSettings.and.returnValue(of({ ...settings, tokenConfigured: false }));
    component.removeToken();
    expect(service.saveSettings.calls.mostRecent().args[0].apiToken).toBe('');
  });

  it('lädt Fahrzeuge mit dem eingegebenen Token', () => {
    create();
    service.listVehicles.and.returnValue(of([{ vin: '5YJ3E7EB0KF000001', displayName: 'Blitz' }]));
    component.tokenInput = ' neu ';
    component.loadVehicles();
    expect(service.listVehicles).toHaveBeenCalledWith('neu');
    expect(component.vehicles.length).toBe(1);
  });

  it('schickt bei Tesla direkt kein Tessie-Token beim Laden der Fahrzeuge', () => {
    create();
    service.listVehicles.and.returnValue(of([]));
    component.source = 'FLEET';
    component.tokenInput = 'tessie';
    component.loadVehicles();
    expect(service.listVehicles).toHaveBeenCalledWith(undefined);
  });

  it('zeigt den Fehler des Backends', () => {
    create();
    service.refresh.and.returnValue(throwError(() => new Error('Tessie lehnt den Token ab')));
    component.testNow();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Tessie lehnt den Token ab');
  });

  it('lässt das Client-Secret ohne Eingabe unverändert', () => {
    create();
    service.saveFleetSettings.and.returnValue(of(fleet));
    component.fleetTelemetryHost = ' tesla.example.org ';
    component.saveFleet();
    expect(service.saveFleetSettings).toHaveBeenCalledWith({
      clientId: 'client', clientSecret: null, region: 'EU', appDomain: 'home.example.org',
      telemetryHostname: 'tesla.example.org', telemetryPort: 443
    });
  });

  it('leitet zum Tesla-Login weiter', () => {
    create();
    service.startFleetOauth.and.returnValue(of({ url: 'https://auth.tesla.com/oauth2/v3/authorize?x=1' }));
    const navigate = spyOn(component, 'navigateTo');
    component.connectFleet();
    expect(navigate).toHaveBeenCalledWith('https://auth.tesla.com/oauth2/v3/authorize?x=1');
  });

  it('meldet die erfolgreiche Rückkehr vom Tesla-Login', () => {
    create({ fleet: 'connected' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Mit Tesla verbunden.');
  });

  it('erlaubt den Abruf bei Tesla direkt erst nach dem Verbinden', () => {
    create();
    component.source = 'FLEET';
    expect(component.canPoll()).toBeFalse();
    component.fleet = { ...fleet, connected: true };
    expect(component.canPoll()).toBeTrue();
  });

  it('zeigt den Neustart-Hinweis für den Telemetrie-Container', () => {
    service.getFleetStatus.and.returnValue(of({ ...fleet, telemetryRestartHint: true }));
    create();
    expect(fixture.nativeElement.textContent).toContain('fleet-telemetry');
  });
});
