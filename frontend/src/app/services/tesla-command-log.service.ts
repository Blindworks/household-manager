import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaCommandLog, TeslaCommandLogSettings } from '../models/tesla-command-log.model';

/** Tesla command log. Reads only the backend's own log, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaCommandLogService {
  private readonly http = inject(HttpClient);

  getLog(days: number, onlyFailed: boolean): Observable<TeslaCommandLog> {
    const params = new HttpParams().set('days', days).set('onlyFailed', onlyFailed);
    return this.http.get<TeslaCommandLog>('/api/v1/tesla/commands', { params })
      .pipe(catchError(error => toError(error, 'Befehlsprotokoll konnte nicht geladen werden.')));
  }

  getSettings(): Observable<TeslaCommandLogSettings> {
    return this.http.get<TeslaCommandLogSettings>('/api/v1/tesla/settings/command-log')
      .pipe(catchError(error => toError(error, 'Einstellung konnte nicht geladen werden.')));
  }

  saveSettings(retentionDays: number): Observable<TeslaCommandLogSettings> {
    return this.http.put<TeslaCommandLogSettings>('/api/v1/tesla/settings/command-log', { retentionDays })
      .pipe(catchError(error => toError(error, 'Einstellung konnte nicht gespeichert werden.')));
  }
}

function toError(error: HttpErrorResponse, fallback: string): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message ? error.error.message : fallback;
  return throwError(() => new Error(message));
}
