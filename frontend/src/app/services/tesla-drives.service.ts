import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaDrives } from '../models/tesla-drives.model';

/** Recorded drives of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaDrivesService {
  private readonly http = inject(HttpClient);

  getDrives(days: number): Observable<TeslaDrives> {
    return this.http.get<TeslaDrives>('/api/v1/tesla/drives', { params: { days } }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Fahrten konnten nicht geladen werden.';
  return throwError(() => new Error(message));
}
