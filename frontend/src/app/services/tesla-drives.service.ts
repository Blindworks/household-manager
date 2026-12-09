import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaDriveAddresses, TeslaDriveDetail, TeslaDrives } from '../models/tesla-drives.model';

/** Recorded drives of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaDrivesService {
  private readonly http = inject(HttpClient);

  getDrives(days: number): Observable<TeslaDrives> {
    return this.http.get<TeslaDrives>('/api/v1/tesla/drives', { params: { days } })
      .pipe(catchError(error => toError(error)));
  }

  getDrive(id: number): Observable<TeslaDriveDetail> {
    return this.http.get<TeslaDriveDetail>(`/api/v1/tesla/drives/${id}`)
      .pipe(catchError(error => toError(error, 'Details der Fahrt konnten nicht geladen werden.')));
  }

  /** Street addresses at start and end; asked after the details so they never wait for the geocoder. */
  getDriveAddresses(id: number): Observable<TeslaDriveAddresses> {
    return this.http.get<TeslaDriveAddresses>(`/api/v1/tesla/drives/${id}/addresses`)
      .pipe(catchError(error => toError(error, 'Adressen konnten nicht geladen werden.')));
  }
}

function toError(error: HttpErrorResponse, fallback = 'Fahrten konnten nicht geladen werden.'): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : fallback;
  return throwError(() => new Error(message));
}
