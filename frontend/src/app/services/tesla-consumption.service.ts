import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { ConsumptionGroup, TeslaConsumption } from '../models/tesla-consumption.model';

/** Consumption of the Tesla, derived by the backend from recorded drives (never a Tesla request). */
@Injectable({ providedIn: 'root' })
export class TeslaConsumptionService {
  private readonly http = inject(HttpClient);

  getConsumption(days: number, group: ConsumptionGroup): Observable<TeslaConsumption> {
    const params = new HttpParams().set('days', days).set('group', group);
    return this.http.get<TeslaConsumption>('/api/v1/tesla/consumption', { params }).pipe(catchError(toError));
  }
}

function toError(error: HttpErrorResponse): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : 'Verbrauchs-Anfrage fehlgeschlagen.';
  return throwError(() => new Error(message));
}
