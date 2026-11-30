import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaCharges } from '../models/tesla-charges.model';

/** Recorded charging sessions of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaChargesService {
  private readonly http = inject(HttpClient);

  getCharges(days: number): Observable<TeslaCharges> {
    return this.http.get<TeslaCharges>('/api/v1/tesla/charges', { params: { days } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Ladevorgänge konnten nicht geladen werden.';
  return throwError(() => new Error(message));
}
