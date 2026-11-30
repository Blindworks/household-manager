import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaIdles } from '../models/tesla-idles.model';

/** Recorded parking periods of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaIdlesService {
  private readonly http = inject(HttpClient);

  getIdles(days: number): Observable<TeslaIdles> {
    return this.http.get<TeslaIdles>('/api/v1/tesla/idles', { params: { days } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Parkvorgänge konnten nicht geladen werden.';
  return throwError(() => new Error(message));
}
