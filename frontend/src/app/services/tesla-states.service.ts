import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaStates } from '../models/tesla-states.model';

/** State history of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaStatesService {
  private readonly http = inject(HttpClient);

  getStates(hours: number): Observable<TeslaStates> {
    return this.http.get<TeslaStates>('/api/v1/tesla/states', { params: { hours } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Zustandsverlauf konnte nicht geladen werden.';
  return throwError(() => new Error(message));
}
