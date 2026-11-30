import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { TeslaRealRange } from '../models/tesla-real-range.model';

/** Real-world range of the Tesla, derived by the backend from recorded drives (never a Tesla request). */
@Injectable({ providedIn: 'root' })
export class TeslaRealRangeService {
  private readonly http = inject(HttpClient);

  /** @param basisKm newest drives up to this distance; null = all recorded drives */
  getRealRange(basisKm: number | null): Observable<TeslaRealRange> {
    const params = basisKm === null ? new HttpParams() : new HttpParams().set('basisKm', basisKm);
    return this.http.get<TeslaRealRange>('/api/v1/tesla/real-range', { params }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Reichweiten-Anfrage fehlgeschlagen.';
  return throwError(() => new Error(message));
}
