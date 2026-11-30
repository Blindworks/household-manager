import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaSentryHistory } from '../models/tesla-sentry.model';

/** Recorded sentry mode periods of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaSentryService {
  private readonly http = inject(HttpClient);

  getSentry(days: number): Observable<TeslaSentryHistory> {
    return this.http.get<TeslaSentryHistory>('/api/v1/tesla/sentry', { params: { days } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Wächter-Verlauf konnte nicht geladen werden.';
  return throwError(() => new Error(message));
}
