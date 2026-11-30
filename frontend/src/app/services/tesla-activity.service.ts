import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaActivity } from '../models/tesla-activity.model';

/** Activity timeline of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaActivityService {
  private readonly http = inject(HttpClient);

  getActivity(hours: number): Observable<TeslaActivity> {
    return this.http.get<TeslaActivity>('/api/v1/tesla/activity', { params: { hours } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Aktivität konnte nicht geladen werden.';
  return throwError(() => new Error(message));
}
