import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaSoftwareHistory } from '../models/tesla-software.model';

/** Software version history of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaSoftwareService {
  private readonly http = inject(HttpClient);

  getSoftware(): Observable<TeslaSoftwareHistory> {
    return this.http.get<TeslaSoftwareHistory>('/api/v1/tesla/software').pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Software-Verlauf konnte nicht geladen werden.';
  return throwError(() => new Error(message));
}
