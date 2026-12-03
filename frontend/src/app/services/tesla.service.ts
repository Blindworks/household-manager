import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, ReplaySubject, throwError } from 'rxjs';
import { catchError, tap } from 'rxjs/operators';
import {
  TeslaClimateCommand,
  TeslaCommand,
  TeslaAddressSuggestion,
  TeslaDestinationPlace,
  TeslaFleetSettingsUpdate,
  TeslaFleetStatus,
  TeslaFleetUsage,
  TeslaNavigationRequest,
  TeslaNearbyCharging,
  TeslaSettings,
  TeslaSettingsUpdate,
  TeslaStatus,
  TessieVehicle
} from '../models/tesla.model';

/** REST-Service für das Tesla-Fahrzeug (Tessie) und seine Admin-Einstellungen. */
@Injectable({ providedIn: 'root' })
export class TeslaService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla';
  private readonly fleetUrl = '/api/v1/tesla/settings/fleet';
  private readonly statusUpdates = new ReplaySubject<TeslaStatus>(1);

  /**
   * Every status this service received (reads and command answers), so the parts of the
   * Tesla view stay in step after a command sent by another part.
   */
  readonly statusUpdates$: Observable<TeslaStatus> = this.statusUpdates.asObservable();

  getStatus(): Observable<TeslaStatus> {
    return this.http.get<TeslaStatus>(`${this.baseUrl}/vehicle`)
      .pipe(tap(status => this.statusUpdates.next(status)), catchError(toError));
  }

  /** {@code value}: charge limit %, amps or schedule minutes after midnight for commands that take one. */
  sendCommand(command: TeslaCommand, value?: number): Observable<TeslaStatus> {
    const body = value === undefined ? { command } : { command, value };
    return this.http.post<TeslaStatus>(`${this.baseUrl}/vehicle/commands`, body)
      .pipe(tap(status => this.statusUpdates.next(status)), catchError(toError));
  }

  /** Wakes the sleeping car (one billed wake with the Fleet API) and returns the fresh state. */
  wake(): Observable<TeslaStatus> {
    return this.http.post<TeslaStatus>(`${this.baseUrl}/vehicle/wake`, {})
      .pipe(tap(status => this.statusUpdates.next(status)), catchError(toError));
  }

  /** Changes one climate setting (Fleet API only) and returns the reloaded state. */
  sendClimate(command: TeslaClimateCommand): Observable<TeslaStatus> {
    return this.http.post<TeslaStatus>(`${this.baseUrl}/vehicle/climate`, command)
      .pipe(catchError(toError));
  }

  /** Saved places (names only) to send as navigation destination. */
  getDestinationPlaces(): Observable<TeslaDestinationPlace[]> {
    return this.http.get<TeslaDestinationPlace[]>(`${this.baseUrl}/navigation/places`).pipe(catchError(toError));
  }

  /** Address suggestions while typing a destination (no Tesla request). */
  searchAddresses(query: string): Observable<TeslaAddressSuggestion[]> {
    return this.http.get<TeslaAddressSuggestion[]>(`${this.baseUrl}/navigation/search`, { params: { q: query } })
      .pipe(catchError(toError));
  }

  /** Sends a destination to the car's navigation (one command, wakes the car). */
  sendDestination(request: TeslaNavigationRequest): Observable<TeslaStatus> {
    return this.http.post<TeslaStatus>(`${this.baseUrl}/vehicle/navigation`, request)
      .pipe(tap(status => this.statusUpdates.next(status)), catchError(toError));
  }

  /** Asks Tesla for charging sites near the car (billed, may wake the car; only on a user action). */
  findNearbyCharging(): Observable<TeslaNearbyCharging> {
    return this.http.post<TeslaNearbyCharging>(`${this.baseUrl}/vehicle/nearby-charging`, {})
      .pipe(catchError(toError));
  }

  getSettings(): Observable<TeslaSettings> {
    return this.http.get<TeslaSettings>(`${this.baseUrl}/settings`).pipe(catchError(toError));
  }

  saveSettings(update: TeslaSettingsUpdate): Observable<TeslaSettings> {
    return this.http.put<TeslaSettings>(`${this.baseUrl}/settings`, update).pipe(catchError(toError));
  }

  listVehicles(apiToken?: string): Observable<TessieVehicle[]> {
    return this.http.post<TessieVehicle[]>(`${this.baseUrl}/settings/vehicles`,
      apiToken ? { apiToken } : {}).pipe(catchError(toError));
  }

  refresh(): Observable<TeslaStatus> {
    return this.http.post<TeslaStatus>(`${this.baseUrl}/settings/refresh`, {}).pipe(catchError(toError));
  }

  getFleetStatus(): Observable<TeslaFleetStatus> {
    return this.http.get<TeslaFleetStatus>(`${this.fleetUrl}`).pipe(catchError(toError));
  }

  saveFleetSettings(update: TeslaFleetSettingsUpdate): Observable<TeslaFleetStatus> {
    return this.http.put<TeslaFleetStatus>(`${this.fleetUrl}`, update).pipe(catchError(toError));
  }

  /** Registers the domain (and with it the public key) with Tesla. */
  registerFleet(): Observable<TeslaFleetStatus> {
    return this.http.post<TeslaFleetStatus>(`${this.fleetUrl}/register`, {}).pipe(catchError(toError));
  }

  /** Returns Tesla's login address; the browser goes there and comes back via the callback. */
  startFleetOauth(): Observable<{ url: string }> {
    return this.http.post<{ url: string }>(`${this.fleetUrl}/oauth/start`, {}).pipe(catchError(toError));
  }

  disconnectFleet(): Observable<TeslaFleetStatus> {
    return this.http.post<TeslaFleetStatus>(`${this.fleetUrl}/disconnect`, {}).pipe(catchError(toError));
  }

  /** Billed Fleet API requests of this month and their cost. */
  getFleetUsage(): Observable<TeslaFleetUsage> {
    return this.http.get<TeslaFleetUsage>(`${this.fleetUrl}/usage`).pipe(catchError(toError));
  }

  /** Tells the car to stream telemetry to our own server. */
  configureTelemetry(): Observable<TeslaFleetStatus> {
    return this.http.post<TeslaFleetStatus>(`${this.fleetUrl}/telemetry`, {}).pipe(catchError(toError));
  }

  /** Fahrzeugbild über das Backend (zwischengespeichert); die Version erzwingt bei neuer Adresse ein Neuladen. */
  imageUrl(version: string): string {
    return `${this.baseUrl}/vehicle/image?v=${encodeURIComponent(version)}`;
  }

  /** Side view of the car (always from Tesla's configurator) for the doors-and-windows panel. */
  sideImageUrl(version: string): string {
    return `${this.baseUrl}/vehicle/image?view=side&v=${encodeURIComponent(version)}`;
  }
}

/** Fehlertext des Backends (400/502) weiterreichen, sonst ein allgemeiner mit HTTP-Status. */
function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : fallbackMessage(error.status);
  return throwError(() => new Error(message));
}

function fallbackMessage(status: number): string {
  if (status === 403) {
    return 'Dafür fehlt die Berechtigung.';
  }
  if (status === 504) {
    return 'Das Auto hat nicht rechtzeitig geantwortet (Zeitüberschreitung).';
  }
  return status > 0 ? `Tesla-Anfrage fehlgeschlagen (HTTP ${status}).` : 'Tesla-Anfrage fehlgeschlagen.';
}
