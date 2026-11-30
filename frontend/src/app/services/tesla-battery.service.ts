import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaBattery, TeslaBatterySettings } from '../models/tesla-battery.model';

/** Battery health of the Tesla, derived by the backend from recorded charges (never a Tesla request). */
@Injectable({ providedIn: 'root' })
export class TeslaBatteryService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla';

  getBattery(): Observable<TeslaBattery> {
    return this.http.get<TeslaBattery>(`${this.baseUrl}/battery`).pipe(catchError(toError));
  }

  getSettings(): Observable<TeslaBatterySettings> {
    return this.http.get<TeslaBatterySettings>(`${this.baseUrl}/settings/battery`).pipe(catchError(toError));
  }

  saveSettings(originalCapacityKwh: number | null, originalMaxRangeKm: number | null): Observable<TeslaBatterySettings> {
    return this.http.put<TeslaBatterySettings>(`${this.baseUrl}/settings/battery`, { originalCapacityKwh, originalMaxRangeKm })
      .pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : error.status === 403 ? 'Dafür fehlt die Berechtigung.' : 'Batteriezustand-Anfrage fehlgeschlagen.';
  return throwError(() => new Error(message));
}
