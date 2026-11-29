import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaTireHistory, TeslaTireSettings, TeslaTires } from '../models/tesla-tires.model';

/** Tire pressures of the Tesla. All reads come from the backend's memory and history, never from Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaTiresService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla';

  getTires(): Observable<TeslaTires> {
    return this.http.get<TeslaTires>(`${this.baseUrl}/vehicle/tires`).pipe(catchError(toError));
  }

  getHistory(days: number): Observable<TeslaTireHistory> {
    return this.http.get<TeslaTireHistory>(`${this.baseUrl}/vehicle/tires/history`, { params: { days } })
      .pipe(catchError(toError));
  }

  getSettings(): Observable<TeslaTireSettings> {
    return this.http.get<TeslaTireSettings>(`${this.baseUrl}/settings/tires`).pipe(catchError(toError));
  }

  saveSettings(lowPressureBar: number): Observable<TeslaTireSettings> {
    return this.http.put<TeslaTireSettings>(`${this.baseUrl}/settings/tires`, { lowPressureBar })
      .pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : error.status === 403 ? 'Dafür fehlt die Berechtigung.' : 'Reifendruck-Anfrage fehlgeschlagen.';
  return throwError(() => new Error(message));
}
