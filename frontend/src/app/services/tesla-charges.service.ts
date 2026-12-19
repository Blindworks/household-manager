import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { CURRENT_CHARGE_ID, TeslaChargeDetail, TeslaChargeStation, TeslaCharges } from '../models/tesla-charges.model';

/** Recorded charging sessions of the Tesla. Reads only the backend's own history, never Tesla. */
@Injectable({ providedIn: 'root' })
export class TeslaChargesService {
  private readonly http = inject(HttpClient);

  getCharges(days: number): Observable<TeslaCharges> {
    return this.http.get<TeslaCharges>('/api/v1/tesla/charges', { params: { days } }).pipe(catchError(e => toError(e)));
  }

  /** Charging curve and derived values of one session ({@link CURRENT_CHARGE_ID} = the running one). */
  getDetail(chargeId: number): Observable<TeslaChargeDetail> {
    const path = chargeId === CURRENT_CHARGE_ID ? 'current' : String(chargeId);
    return this.http.get<TeslaChargeDetail>(`/api/v1/tesla/charges/${path}`)
      .pipe(catchError(e => toError(e, 'Details konnten nicht geladen werden.')));
  }

  /** Station near the session: its charging favorite, else the nearest station of the charging source. */
  getStation(chargeId: number): Observable<TeslaChargeStation> {
    return this.http.get<TeslaChargeStation>(`/api/v1/tesla/charges/${chargeId}/station`)
      .pipe(catchError(e => toError(e, 'Ladesäule konnte nicht ermittelt werden.')));
  }

  /**
   * Stores price and operator at the station of the session (favorites it if needed); a null price removes it,
   * a null operator keeps the stored one.
   */
  setPrice(chargeId: number, pricePerKwh: number | null, note: string | null,
           operator: string | null): Observable<TeslaChargeStation> {
    return this.http.put<TeslaChargeStation>(`/api/v1/tesla/charges/${chargeId}/price`,
      { pricePerKwh, note, operator })
      .pipe(catchError(e => toError(e, 'Preis konnte nicht gespeichert werden.')));
  }
}

function toError(error: HttpErrorResponse, fallback = 'Ladevorgänge konnten nicht geladen werden.'): Observable<never> {
  const message = typeof error.error?.message === 'string' && error.error.message
    ? error.error.message
    : fallback;
  return throwError(() => new Error(message));
}
