import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Observable } from 'rxjs';
import { TeslaService } from '../../services/tesla.service';
import {
  TeslaFleetRegion,
  TeslaFleetStatus,
  TeslaFleetUsage,
  TeslaSettings,
  TeslaSource,
  TeslaStatus,
  TessieVehicle
} from '../../models/tesla.model';
import { teslaRangeLabel } from '../../shared/tesla-view.util';
import { TeslaAlertSettingsComponent } from '../../components/tesla-alert-settings/tesla-alert-settings.component';
import { TeslaTireSettingsComponent } from '../../components/tesla-tire-settings/tesla-tire-settings.component';
import { TeslaCommandLogSettingsComponent } from '../../components/tesla-command-log-settings/tesla-command-log-settings.component';
import { TeslaWeatherSettingsComponent } from '../../components/tesla-weather-settings/tesla-weather-settings.component';
import { TeslaBatterySettingsComponent } from '../../components/tesla-battery-settings/tesla-battery-settings.component';
import { TeslaCostSettingsComponent } from '../../components/tesla-cost-settings/tesla-cost-settings.component';
import { TeslaFuelSettingsComponent } from '../../components/tesla-fuel-settings/tesla-fuel-settings.component';
import { TeslaPlaceSettingsComponent } from '../../components/tesla-place-settings/tesla-place-settings.component';

/**
 * Admin-Seite „Tesla“: Quelle (Tessie oder Tesla direkt), Tessie-Token, Fleet-API-Zugang,
 * Fahrzeug und Abrufintervall. Token und Client-Secret werden nie angezeigt; ein leeres Feld
 * lässt sie unverändert, „Token entfernen“ löscht das Tessie-Token.
 */
@Component({
  selector: 'app-admin-tesla',
  standalone: true,
  imports: [FormsModule, TeslaAlertSettingsComponent, TeslaTireSettingsComponent, TeslaCommandLogSettingsComponent, TeslaWeatherSettingsComponent, TeslaBatterySettingsComponent, TeslaCostSettingsComponent,
    TeslaFuelSettingsComponent, TeslaPlaceSettingsComponent],
  templateUrl: './admin-tesla.component.html',
  styleUrl: './admin-tesla.component.scss'
})
export class AdminTeslaComponent implements OnInit {
  private readonly api = inject(TeslaService);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(true);
  readonly loadFailed = signal(false);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly messageType = signal<'success' | 'error' | null>(null);

  settings: TeslaSettings | null = null;
  tokenInput = '';
  vin = '';
  pollIntervalMinutes = 5;
  drivingPollIntervalMinutes = 2;
  chargingPollIntervalMinutes = 5;
  /** leer = Bild aus Teslas Konfigurator */
  imageUrl = '';
  vehicles: TessieVehicle[] = [];
  testResult: TeslaStatus | null = null;
  source: TeslaSource = 'TESSIE';

  fleet: TeslaFleetStatus | null = null;
  fleetClientId = '';
  fleetSecretInput = '';
  fleetRegion: TeslaFleetRegion = 'EU';
  fleetAppDomain = '';
  fleetTelemetryHost = '';
  fleetTelemetryPort = 443;
  /** Cost of the direct connection this month; null when not loadable. */
  usage: TeslaFleetUsage | null = null;

  ngOnInit(): void {
    const result = this.route.snapshot.queryParamMap.get('fleet');
    if (result === 'connected') {
      this.notify('Mit Tesla verbunden.', 'success');
    } else if (result === 'error') {
      this.notify('Die Anmeldung bei Tesla ist fehlgeschlagen. Bitte erneut verbinden.', 'error');
    }
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.loadFailed.set(false);
    this.api.getSettings().subscribe({
      next: settings => {
        this.adopt(settings);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.loadFailed.set(true);
      }
    });
    // the Fleet section stays empty when this fails; the Tessie part keeps working
    this.api.getFleetStatus().subscribe({
      next: status => this.adoptFleet(status),
      error: () => this.fleet = null
    });
    this.loadUsage();
  }

  loadUsage(): void {
    this.api.getFleetUsage().subscribe({
      next: usage => this.usage = usage,
      error: () => this.usage = null
    });
  }

  /** US dollars with two decimals, prices per request with up to three. */
  usd(value: number | null | undefined, digits = 2): string {
    if (value === null || value === undefined) {
      return '–';
    }
    return value.toLocaleString('de-DE', { minimumFractionDigits: digits, maximumFractionDigits: 3 }) + ' $';
  }

  /** Whether "Jetzt abrufen" can do anything with the chosen source. */
  canPoll(): boolean {
    if (!this.settings) {
      return false;
    }
    return this.source === 'FLEET' ? this.fleet?.connected === true : this.settings.tokenConfigured;
  }

  saveFleet(): void {
    this.run(() => this.api.saveFleetSettings({
      clientId: this.fleetClientId.trim() || null,
      clientSecret: this.fleetSecretInput.trim() || null,
      region: this.fleetRegion,
      appDomain: this.fleetAppDomain.trim() || null,
      telemetryHostname: this.fleetTelemetryHost.trim() || null,
      telemetryPort: this.fleetTelemetryPort || null
    }), status => {
      this.adoptFleet(status);
      this.notify('Tesla-Zugang gespeichert.', 'success');
    });
  }

  registerFleet(): void {
    this.run(() => this.api.registerFleet(), status => {
      this.adoptFleet(status);
      this.notify('Domain bei Tesla registriert.', 'success');
    });
  }

  /** Leaves the page for Tesla's login; Tesla sends the browser back to the callback. */
  connectFleet(): void {
    this.run(() => this.api.startFleetOauth(), response => this.navigateTo(response.url));
  }

  disconnectFleet(): void {
    this.run(() => this.api.disconnectFleet(), status => {
      this.adoptFleet(status);
      this.notify('Verbindung zu Tesla getrennt.', 'success');
    });
  }

  configureTelemetry(): void {
    this.run(() => this.api.configureTelemetry(), status => {
      this.adoptFleet(status);
      this.notify('Telemetrie am Auto eingerichtet.', 'success');
    });
  }

  dateTimeLabel(value: string | null): string {
    if (!value) {
      return '–';
    }
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? value : date.toLocaleString('de-DE', {
      day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit'
    });
  }

  /** Separate method so tests can replace the page navigation. */
  navigateTo(url: string): void {
    window.location.href = url;
  }

  /** Fahrzeuge des Kontos: bei Tessie mit dem eingegebenen Token, sonst dem gespeicherten. */
  loadVehicles(): void {
    const token = this.source === 'TESSIE' ? this.tokenInput.trim() || undefined : undefined;
    this.run(() => this.api.listVehicles(token), vehicles => {
      this.vehicles = vehicles;
      this.notify(vehicles.length ? `${vehicles.length} Fahrzeug(e) gefunden.` : 'Keine Fahrzeuge im Konto.', 'success');
    });
  }

  save(): void {
    const token = this.tokenInput.trim();
    this.run(() => this.api.saveSettings({
      apiToken: token || null,
      source: this.source,
      vin: this.vin || null,
      pollIntervalMinutes: this.pollIntervalMinutes,
      drivingPollIntervalMinutes: this.drivingPollIntervalMinutes,
      chargingPollIntervalMinutes: this.chargingPollIntervalMinutes,
      imageUrl: this.imageUrl.trim() || null
    }), settings => {
      this.adopt(settings);
      this.notify('Gespeichert.', 'success');
    });
  }

  removeToken(): void {
    this.run(() => this.api.saveSettings({
      apiToken: '',
      source: this.source,
      vin: this.vin || null,
      pollIntervalMinutes: this.pollIntervalMinutes,
      imageUrl: this.imageUrl.trim() || null
    }), settings => {
      this.adopt(settings);
      this.testResult = null;
      this.notify('Token entfernt.', 'success');
    });
  }

  testNow(): void {
    this.run(() => this.api.refresh(), status => {
      this.testResult = status;
      this.loadUsage();
      this.notify(status.vehicle ? 'Abruf erfolgreich.' : (status.error ?? 'Keine Daten.'),
        status.vehicle ? 'success' : 'error');
    });
  }

  vehicleLabel(vehicle: TessieVehicle): string {
    return vehicle.displayName ? `${vehicle.displayName} (${vehicle.vin})` : vehicle.vin;
  }

  rangeLabel(rangeKm: number | undefined): string {
    return teslaRangeLabel(rangeKm);
  }

  private adopt(settings: TeslaSettings): void {
    this.settings = settings;
    this.source = settings.source ?? 'TESSIE';
    this.tokenInput = '';
    this.vin = settings.vin ?? '';
    this.pollIntervalMinutes = settings.pollIntervalMinutes;
    this.drivingPollIntervalMinutes = settings.drivingPollIntervalMinutes ?? 2;
    this.chargingPollIntervalMinutes = settings.chargingPollIntervalMinutes ?? 5;
    this.imageUrl = settings.imageUrl ?? '';
  }

  private adoptFleet(status: TeslaFleetStatus): void {
    this.fleet = status;
    this.fleetClientId = status.clientId ?? '';
    this.fleetSecretInput = '';
    this.fleetRegion = status.region ?? 'EU';
    this.fleetAppDomain = status.appDomain ?? '';
    this.fleetTelemetryHost = status.telemetryHostname ?? '';
    this.fleetTelemetryPort = status.telemetryPort || 443;
  }

  private run<T>(request: () => Observable<T>, onSuccess: (value: T) => void): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    request().subscribe({
      next: value => {
        this.busy.set(false);
        onSuccess(value);
      },
      error: (error: Error) => {
        this.busy.set(false);
        this.notify(error.message, 'error');
      }
    });
  }

  private notify(text: string, type: 'success' | 'error'): void {
    this.message.set(text);
    this.messageType.set(type);
  }
}
