import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaWeather, TeslaWeatherSettings } from '../models/tesla-weather.model';

/** Weather at the car. Reads only the backend's memory, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaWeatherService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla';

  getWeather(): Observable<TeslaWeather> {
    return this.http.get<TeslaWeather>(`${this.baseUrl}/weather`).pipe(catchError(toError));
  }

  getSettings(): Observable<TeslaWeatherSettings> {
    return this.http.get<TeslaWeatherSettings>(`${this.baseUrl}/settings/weather`).pipe(catchError(toError));
  }

  saveSettings(enabled: boolean, frostThresholdC: number): Observable<TeslaWeatherSettings> {
    return this.http.put<TeslaWeatherSettings>(`${this.baseUrl}/settings/weather`, { enabled, frostThresholdC })
      .pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : error.status === 403 ? 'Dafür fehlt die Berechtigung.' : 'Wetter am Auto konnte nicht geladen werden.';
  return throwError(() => new Error(message));
}
