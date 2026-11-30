import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaPlace, TeslaPlaceRequest, TeslaPlaces } from '../models/tesla-place.model';

/** Saved places of the Tesla (ADMIN). */
@Injectable({ providedIn: 'root' })
export class TeslaPlaceService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/tesla/settings/places';

  list(): Observable<TeslaPlaces> {
    return this.http.get<TeslaPlaces>(this.baseUrl).pipe(catchError(toError));
  }

  create(request: TeslaPlaceRequest): Observable<TeslaPlace> {
    return this.http.post<TeslaPlace>(this.baseUrl, request).pipe(catchError(toError));
  }

  update(id: number, request: TeslaPlaceRequest): Observable<TeslaPlace> {
    return this.http.put<TeslaPlace>(`${this.baseUrl}/${id}`, request).pipe(catchError(toError));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : error.status === 403 ? 'Dafür fehlt die Berechtigung.' : 'Anfrage zu den Orten fehlgeschlagen.';
  return throwError(() => new Error(message));
}
