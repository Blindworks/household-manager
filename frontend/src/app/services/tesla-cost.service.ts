import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import {
  TeslaChargingCostGroup, TeslaChargingCosts, TeslaCostForecast, TeslaCostSettings, TeslaCostSettingsRequest,
  TeslaFuelSettings, TeslaFuelSettingsRequest
} from '../models/tesla-cost.model';

/** Charging cost forecast of the Tesla, derived by the backend from recorded charges (never a Tesla request). */
@Injectable({ providedIn: 'root' })
export class TeslaCostService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla';

  getForecast(days: number): Observable<TeslaCostForecast> {
    const params = new HttpParams().set('days', days);
    return this.http.get<TeslaCostForecast>(`${this.baseUrl}/cost-forecast`, { params }).pipe(catchError(toError));
  }

  getChargingCosts(group: TeslaChargingCostGroup): Observable<TeslaChargingCosts> {
    const params = new HttpParams().set('group', group);
    return this.http.get<TeslaChargingCosts>(`${this.baseUrl}/charging-costs`, { params }).pipe(catchError(toError));
  }

  getSettings(): Observable<TeslaCostSettings> {
    return this.http.get<TeslaCostSettings>(`${this.baseUrl}/settings/cost`).pipe(catchError(toError));
  }

  saveSettings(request: TeslaCostSettingsRequest): Observable<TeslaCostSettings> {
    return this.http.put<TeslaCostSettings>(`${this.baseUrl}/settings/cost`, request).pipe(catchError(toError));
  }

  getFuelSettings(): Observable<TeslaFuelSettings> {
    return this.http.get<TeslaFuelSettings>(`${this.baseUrl}/settings/fuel`).pipe(catchError(toError));
  }

  saveFuelSettings(request: TeslaFuelSettingsRequest): Observable<TeslaFuelSettings> {
    return this.http.put<TeslaFuelSettings>(`${this.baseUrl}/settings/fuel`, request).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : error.status === 403 ? 'Dafür fehlt die Berechtigung.' : 'Kostenprognose-Anfrage fehlgeschlagen.';
  return throwError(() => new Error(message));
}
