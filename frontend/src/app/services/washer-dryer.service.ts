import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { WashCount, WashCountUpdate, WasherDryerSettings, WasherDryerStatus } from '../models/washer-dryer.model';

/** REST service of the washer/dryer detection (ADMIN only) and the wash counter. */
@Injectable({ providedIn: 'root' })
export class WasherDryerService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/v1/admin/washer-dryer';
  private readonly washerUrl = '/api/v1/washer';

  getSettings(): Observable<WasherDryerSettings> {
    return this.http.get<WasherDryerSettings>(`${this.baseUrl}/settings`);
  }

  saveSettings(settings: WasherDryerSettings): Observable<WasherDryerSettings> {
    return this.http.put<WasherDryerSettings>(`${this.baseUrl}/settings`, settings);
  }

  getStatus(): Observable<WasherDryerStatus> {
    return this.http.get<WasherDryerStatus>(`${this.baseUrl}/status`);
  }

  getWashCount(): Observable<WashCount> {
    return this.http.get<WashCount>(`${this.washerUrl}/wash-count`);
  }

  /** The drum cleaning program was run: the count starts again from zero. */
  markDrumCleaned(): Observable<WashCount> {
    return this.http.post<WashCount>(`${this.washerUrl}/drum-cleaned`, null);
  }

  /** ADMIN only. */
  saveWashCount(update: WashCountUpdate): Observable<WashCount> {
    return this.http.put<WashCount>(`${this.baseUrl}/wash-count`, update);
  }
}
